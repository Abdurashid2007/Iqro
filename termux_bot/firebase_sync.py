#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Iqro | Yengil Firebase Firestore REST sinxronizatsiya moduli (Termux uchun).

`firebase-admin` / `grpcio` kabi og'ir C++ kutubxonalarni o'rnatishni TALAB QILMAYDI!
Faqat `requests` va Termux'dagi tayyor `openssl` (yoki `cryptography`) orqali
to'g'ridan-to'g'ri Firestore REST API bilan ishlaydi (~2 MB RAM, telefon qotmaydi).
"""

from __future__ import annotations

import base64
import html
import io
import json
import logging
import os
import re
import sqlite3
import subprocess
import tempfile
import threading
import time
from datetime import datetime, timezone
from typing import Any, Callable, Dict, Iterable, List, Optional

from urllib import error as _url_error, parse as _url_parse, request as _url_request

try:
    import requests  # type: ignore
except ImportError:
    requests = None

try:
    from telebot import types  # type: ignore
except ImportError:
    types = None

logger = logging.getLogger("iqro.firebase_sync")

FIREBASE_DATABASE_ID = os.environ.get(
    "IQRO_FIRESTORE_DB",
    "ai-studio-android-iqro-27724aee-f6c8-476c-aa18-40318baf1dc8",
)
DEFAULT_KEY_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "firebase_key.json"
)
DEFAULT_SQLITE_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "iqro.db"
)

_auth_lock = threading.RLock()
_service_account: Optional[Dict[str, Any]] = None
_cached_token: str = ""
_token_expiry: float = 0.0
_notified_orders: set[str] = set()
_books_poll_thread: Optional[threading.Thread] = None
_orders_poll_thread: Optional[threading.Thread] = None
_stop_event = threading.Event()


def _b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _sign_rs256(signing_input: bytes, private_key_pem: str) -> bytes:
    """RS256 imzo: avval cryptography (bo'lsa), aks holda tizimdagi openssl orqali."""
    try:
        from cryptography.hazmat.primitives import hashes, serialization
        from cryptography.hazmat.primitives.asymmetric import padding

        key = serialization.load_pem_private_key(
            private_key_pem.encode("utf-8"), password=None
        )
        return key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256())
    except ImportError:
        pass

    tmp_path = None
    try:
        with tempfile.NamedTemporaryFile("w", delete=False, encoding="utf-8") as tmp:
            tmp.write(private_key_pem)
            tmp_path = tmp.name
        proc = subprocess.run(
            ["openssl", "dgst", "-sha256", "-sign", tmp_path],
            input=signing_input,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            check=True,
        )
        return proc.stdout
    finally:
        if tmp_path and os.path.exists(tmp_path):
            try:
                os.remove(tmp_path)
            except OSError:
                pass


def init_firebase(
    key_path: str = DEFAULT_KEY_PATH,
    database_id: str = FIREBASE_DATABASE_ID,
) -> Dict[str, Any]:
    """Service Account kalitini yuklaydi va birinchi access_token ni tekshiradi."""
    global _service_account, FIREBASE_DATABASE_ID
    with _auth_lock:
        FIREBASE_DATABASE_ID = database_id
        if not os.path.exists(key_path):
            raise FileNotFoundError(
                f"Firebase Service Account kaliti topilmadi: {key_path}"
            )
        with open(key_path, "r", encoding="utf-8") as f:
            _service_account = json.load(f)
        _get_access_token()
        logger.info(
            "Firebase Firestore REST ulanishi tayyor (project=%s, db=%s)",
            _service_account.get("project_id"),
            FIREBASE_DATABASE_ID,
        )
        return _service_account


def _get_access_token() -> str:
    global _cached_token, _token_expiry
    with _auth_lock:
        now = time.time()
        if _cached_token and now < (_token_expiry - 120):
            return _cached_token
        if _service_account is None:
            init_firebase()

        assert _service_account is not None
        token_uri = _service_account.get(
            "token_uri", "https://oauth2.googleapis.com/token"
        )
        header = _b64url(
            json.dumps({"alg": "RS256", "typ": "JWT"}, separators=(",", ":")).encode()
        )
        iat = int(now)
        claim = _b64url(
            json.dumps(
                {
                    "iss": _service_account["client_email"],
                    "scope": "https://www.googleapis.com/auth/datastore",
                    "aud": token_uri,
                    "iat": iat,
                    "exp": iat + 3600,
                },
                separators=(",", ":"),
            ).encode()
        )
        signing_input = f"{header}.{claim}".encode("ascii")
        signature = _b64url(
            _sign_rs256(signing_input, _service_account["private_key"])
        )
        assertion = f"{header}.{claim}.{signature}"

        resp = requests.post(
            token_uri,
            data={
                "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
                "assertion": assertion,
            },
            timeout=20,
        )
        resp.raise_for_status()
        body = resp.json()
        _cached_token = body["access_token"]
        _token_expiry = now + int(body.get("expires_in", 3600))
        return _cached_token


def _base_docs_url() -> str:
    if _service_account is None:
        init_firebase()
    assert _service_account is not None
    project_id = _service_account["project_id"]
    return f"https://firestore.googleapis.com/v1/projects/{project_id}/databases/{FIREBASE_DATABASE_ID}/documents"


def _auth_headers() -> Dict[str, str]:
    return {
        "Authorization": f"Bearer {_get_access_token()}",
        "Content-Type": "application/json",
    }


def _now_rfc3339() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%fZ")


def _to_fs_value(val: Any) -> Dict[str, Any]:
    if val is None:
        return {"nullValue": None}
    if isinstance(val, bool):
        return {"booleanValue": val}
    if isinstance(val, int):
        return {"integerValue": str(val)}
    if isinstance(val, float):
        return {"doubleValue": val}
    if isinstance(val, str):
        return {"stringValue": val}
    if isinstance(val, (list, tuple)):
        return {"arrayValue": {"values": [_to_fs_value(x) for x in val]}}
    if isinstance(val, dict):
        return {"mapValue": {"fields": {str(k): _to_fs_value(v) for k, v in val.items()}}}
    return {"stringValue": str(val)}


def _from_fs_value(wrapped: Dict[str, Any]) -> Any:
    if "stringValue" in wrapped:
        return wrapped["stringValue"]
    if "integerValue" in wrapped:
        return int(wrapped["integerValue"])
    if "doubleValue" in wrapped:
        return float(wrapped["doubleValue"])
    if "booleanValue" in wrapped:
        return bool(wrapped["booleanValue"])
    if "timestampValue" in wrapped:
        return wrapped["timestampValue"]
    if "nullValue" in wrapped:
        return None
    if "arrayValue" in wrapped:
        return [_from_fs_value(x) for x in wrapped["arrayValue"].get("values", [])]
    if "mapValue" in wrapped:
        return {
            k: _from_fs_value(v)
            for k, v in wrapped["mapValue"].get("fields", {}).items()
        }
    return None


def _doc_to_dict(doc: Dict[str, Any]) -> Dict[str, Any]:
    fields = doc.get("fields", {})
    out = {k: _from_fs_value(v) for k, v in fields.items()}
    name = doc.get("name", "")
    if "/" in name:
        out["_id"] = name.rsplit("/", 1)[-1]
    return out


def _fs_get_doc(collection: str, doc_id: str) -> Optional[Dict[str, Any]]:
    url = f"{_base_docs_url()}/{collection}/{doc_id}"
    r = requests.get(url, headers=_auth_headers(), timeout=20)
    if r.status_code == 404:
        return None
    r.raise_for_status()
    return _doc_to_dict(r.json())


def _fs_patch_doc(
    collection: str,
    doc_id: str,
    fields_dict: Dict[str, Any],
    timestamp_fields: Iterable[str] = (),
) -> None:
    url = f"{_base_docs_url()}/{collection}/{doc_id}"
    ts_val = _now_rfc3339()
    all_fields = dict(fields_dict)
    for tf in timestamp_fields:
        all_fields[tf] = None  # handled below

    fs_fields = {k: _to_fs_value(v) for k, v in fields_dict.items()}
    for tf in timestamp_fields:
        fs_fields[tf] = {"timestampValue": ts_val}

    params = [("updateMask.fieldPaths", k) for k in fs_fields.keys()]
    r = requests.patch(
        url,
        headers=_auth_headers(),
        params=params,
        json={"fields": fs_fields},
        timeout=25,
    )
    r.raise_for_status()


def _fs_list_collection(collection: str, page_size: int = 200) -> List[Dict[str, Any]]:
    docs: List[Dict[str, Any]] = []
    page_token = ""
    url = f"{_base_docs_url()}/{collection}"
    while True:
        params: Dict[str, Any] = {"pageSize": page_size}
        if page_token:
            params["pageToken"] = page_token
        r = requests.get(url, headers=_auth_headers(), params=params, timeout=25)
        r.raise_for_status()
        body = r.json()
        for raw in body.get("documents", []):
            docs.append(_doc_to_dict(raw))
        page_token = body.get("nextPageToken", "")
        if not page_token:
            break
    return docs


def _fs_query_equals(
    collection: str, field_name: str, field_value: str
) -> List[Dict[str, Any]]:
    url = f"{_base_docs_url()}:runQuery"
    payload = {
        "structuredQuery": {
            "from": [{"collectionId": collection}],
            "where": {
                "fieldFilter": {
                    "field": {"fieldPath": field_name},
                    "op": "EQUAL",
                    "value": {"stringValue": field_value},
                }
            },
        }
    }
    r = requests.post(url, headers=_auth_headers(), json=payload, timeout=25)
    r.raise_for_status()
    out: List[Dict[str, Any]] = []
    for item in r.json():
        if "document" in item:
            out.append(_doc_to_dict(item["document"]))
    return out


def normalize_phone_key(raw_phone: str) -> str:
    """Telefon raqamini `+998XXXXXXXXX` ko'rinishiga keltiradi."""
    digits = re.sub(r"\D", "", raw_phone or "")
    if not digits:
        return ""
    if digits.startswith("998") and len(digits) == 12:
        return f"+{digits}"
    if len(digits) == 9:
        return f"+998{digits}"
    return f"+{digits}"


def _compress_image_to_data_uri(
    image_source: bytes | str, max_dim: int = 640, max_bytes: int = 95_000
) -> str:
    if isinstance(image_source, (bytes, bytearray)):
        raw_bytes = bytes(image_source)
    elif isinstance(image_source, str) and os.path.exists(image_source):
        with open(image_source, "rb") as f:
            raw_bytes = f.read()
    else:
        raise ValueError("image_source fayl yo'li yoki bytes bo'lishi kerak")

    try:
        from PIL import Image

        img = Image.open(io.BytesIO(raw_bytes)).convert("RGB")
        img.thumbnail((max_dim, max_dim))
        best = raw_bytes
        for q in (80, 68, 56, 44):
            buf = io.BytesIO()
            img.save(buf, format="JPEG", quality=q, optimize=True)
            best = buf.getvalue()
            if len(best) <= max_bytes:
                break
        raw_bytes = best
    except Exception:
        pass

    b64 = base64.b64encode(raw_bytes).decode("ascii")
    return f"data:image/jpeg;base64,{b64}"


def upload_book_cover_to_firebase(book_id: str, image_source: bytes | str) -> str:
    """Kitob muqova rasmini siqilgan Data URI sifatida Firestore `books/{book_id}` ga yozadi."""
    clean_id = str(book_id).strip()
    if not clean_id:
        raise ValueError("book_id bo'sh bo'lishi mumkin emas")
    data_uri = _compress_image_to_data_uri(image_source)
    _fs_patch_doc(
        "books",
        clean_id,
        {"imageUrl": data_uri, "image_url": data_uri},
        timestamp_fields=("updatedAt", "updated_at"),
    )
    logger.info("Muqova Firestore ga saqlandi: books/%s", clean_id)
    return data_uri


def sync_book_to_firestore(
    book_id: str,
    title: str,
    author: str = "",
    publisher: str = "",
    category: str = "boshqa",
    price_uzs: int = 0,
    in_stock: bool = True,
    stock_count: int = 10,
    image_url: str = "",
) -> None:
    clean_id = str(book_id).strip()
    payload: Dict[str, Any] = {
        "title": title.strip(),
        "author": author.strip(),
        "publisher": publisher.strip(),
        "category": category.strip() or "boshqa",
        "priceUzs": int(price_uzs),
        "price": int(price_uzs),
        "inStock": bool(in_stock),
        "in_stock": bool(in_stock),
        "stockCount": int(stock_count if in_stock else 0),
        "active": True,
    }
    if image_url.strip():
        payload["imageUrl"] = image_url.strip()
        payload["image_url"] = image_url.strip()
    _fs_patch_doc(
        "books", clean_id, payload, timestamp_fields=("updatedAt", "updated_at")
    )


def upsert_user_by_phone(
    phone: str,
    full_name: str,
    telegram_id: int,
    region: str = "",
    district: str = "",
    address: str = "",
    role: str = "customer",
) -> str:
    phone_key = normalize_phone_key(phone)
    if not phone_key:
        raise ValueError("Yaroqli telefon raqami talab qilinadi")
    _fs_patch_doc(
        "users",
        phone_key,
        {
            "phone": phone_key,
            "fullName": full_name.strip(),
            "full_name": full_name.strip(),
            "telegramId": int(telegram_id),
            "telegram_id": int(telegram_id),
            "region": region.strip(),
            "district": district.strip(),
            "address": address.strip(),
            "role": role,
        },
        timestamp_fields=("updatedAt",),
    )
    return phone_key


def update_payment_settings_in_firestore(card_number: str, card_holder: str) -> None:
    digits = re.sub(r"\D", "", card_number or "")
    if len(digits) < 16 or not card_holder.strip():
        return
    formatted = " ".join(digits[i : i + 4] for i in range(0, len(digits), 4))
    _fs_patch_doc(
        "settings",
        "payment",
        {
            "cardNumber": formatted,
            "card_number": formatted,
            "cardHolder": card_holder.strip(),
            "card_holder": card_holder.strip(),
        },
        timestamp_fields=("updatedAt",),
    )


def consume_pending_checkout(
    checkout_id: str, telegram_id: Optional[int] = None
) -> Optional[Dict[str, Any]]:
    clean_id = (checkout_id or "").strip().removeprefix("chk_")
    if not clean_id:
        return None
    data = _fs_get_doc("pending_checkouts", clean_id)
    if data is None:
        return None
    updates: Dict[str, Any] = {"status": "opened_in_bot"}
    if telegram_id is not None:
        updates["telegramId"] = int(telegram_id)
        updates["telegram_id"] = int(telegram_id)
    try:
        _fs_patch_doc(
            "pending_checkouts", clean_id, updates, timestamp_fields=("openedAt",)
        )
    except Exception:
        pass
    return data


def _sync_book_row_to_sqlite(sqlite_path: str, book_id: str, data: Dict[str, Any]) -> None:
    if not os.path.exists(sqlite_path):
        return
    image_url = (data.get("imageUrl") or data.get("image_url") or "").strip()
    publisher = (data.get("publisher") or "").strip()
    title = (data.get("title") or "").strip()
    author = (data.get("author") or "").strip()
    price = int(data.get("priceUzs") or data.get("price") or 0)
    in_stock = 1 if data.get("inStock", data.get("in_stock", True)) else 0

    try:
        conn = sqlite3.connect(sqlite_path, timeout=15)
        cur = conn.cursor()
        numeric_id = int(book_id) if str(book_id).isdigit() else None
        row = None
        if numeric_id is not None:
            row = cur.execute(
                "SELECT id, extra FROM kitoblar WHERE id = ?", (numeric_id,)
            ).fetchone()
        if row is None and title:
            row = cur.execute(
                "SELECT id, extra FROM kitoblar WHERE lower(nomi) = lower(?) LIMIT 1",
                (title,),
            ).fetchone()
        if row is not None:
            row_id, raw_extra = row
            extra_obj: Dict[str, Any] = {}
            if raw_extra:
                try:
                    extra_obj = json.loads(raw_extra)
                except Exception:
                    extra_obj = {}
            if image_url:
                extra_obj["image_url"] = image_url
            if publisher:
                extra_obj["publisher"] = publisher
            cur.execute(
                """
                UPDATE kitoblar
                   SET mavjud = ?,
                       narx = CASE WHEN ? > 0 THEN ? ELSE narx END,
                       extra = ?
                 WHERE id = ?
                """,
                (in_stock, price, str(price), json.dumps(extra_obj, ensure_ascii=False), row_id),
            )
            conn.commit()
        elif title and author:
            extra_obj = {}
            if image_url:
                extra_obj["image_url"] = image_url
            if publisher:
                extra_obj["publisher"] = publisher
            cur.execute(
                "INSERT INTO kitoblar(nomi, muallif, narx, mavjud, extra) VALUES(?, ?, ?, ?, ?)",
                (title, author, str(price), in_stock, json.dumps(extra_obj, ensure_ascii=False)),
            )
            conn.commit()
        conn.close()
    except Exception as exc:
        logger.warning("SQLite kitob sinxronizatsiyasida xato (%s): %s", book_id, exc)


def start_books_sync_listener(
    sqlite_path: str = DEFAULT_SQLITE_PATH,
    on_book_changed: Optional[Callable[[str, Dict[str, Any]], None]] = None,
    poll_interval_sec: int = 45,
):
    """Yengil fon oqimi orqali Firestore `books` kolleksiyasini bot SQLite bazasi bilan sinxronlaydi."""
    global _books_poll_thread
    if _books_poll_thread and _books_poll_thread.is_alive():
        return _books_poll_thread

    def _loop():
        seen_signatures: Dict[str, str] = {}
        while not _stop_event.is_set():
            try:
                docs = _fs_list_collection("books")
                for doc in docs:
                    book_id = str(doc.get("_id") or "")
                    if not book_id:
                        continue
                    sig = f"{doc.get('updatedAt','')}:{len(str(doc.get('imageUrl','')))}:{doc.get('stockCount','')}"
                    if seen_signatures.get(book_id) != sig:
                        seen_signatures[book_id] = sig
                        _sync_book_row_to_sqlite(sqlite_path, book_id, doc)
                        if on_book_changed:
                            on_book_changed(book_id, doc)
            except Exception as err:
                logger.warning("Books sinxronlash xatosi: %s", err)
            _stop_event.wait(poll_interval_sec)

    _books_poll_thread = threading.Thread(target=_loop, daemon=True, name="iqro-books-sync")
    _books_poll_thread.start()
    logger.info("Firestore books yengil sinxronizatsiyasi ishga tushdi")
    return _books_poll_thread


def _format_order_caption(order_id: str, order: Dict[str, Any]) -> str:
    code = html.escape(str(order.get("orderCode") or order.get("order_code") or order_id))
    name = html.escape(str(order.get("recipientName") or "Mijoz"))
    phone = html.escape(str(order.get("phone") or order.get("userPhone") or ""))
    region = html.escape(str(order.get("region") or ""))
    district = html.escape(str(order.get("district") or ""))
    address = html.escape(str(order.get("address") or order.get("deliveryAddress") or ""))
    delivery = html.escape(str(order.get("deliveryType") or ""))
    total = int(order.get("totalUzs") or order.get("total_price") or 0)
    raw_items = order.get("items") or []
    items_lines = []
    if isinstance(raw_items, list):
        for it in raw_items[:10]:
            parts = str(it).split("||")
            if len(parts) >= 4:
                items_lines.append(f"• {parts[1]} ({parts[3]} dona)")
    items_summary = html.escape("\n".join(items_lines)) if items_lines else "—"

    return (
        f"🆕 <b>Ilovadan yangi toʻlov cheki!</b>\n"
        f"Buyurtma: <code>{code}</code>\n"
        f"Mijoz: <b>{name}</b> ({phone})\n"
        f"Hudud: {region}, {district}\n"
        f"Manzil: {address}\n"
        f"Usul: <code>{delivery}</code>\n"
        f"Kitoblar:\n{items_summary}\n"
        f"Jami: <b>{total:,} soʻm</b>".replace(",", " ")
    )


def _admin_order_keyboard(order_id: str) -> types.InlineKeyboardMarkup:
    kb = types.InlineKeyboardMarkup(row_width=2)
    kb.add(
        types.InlineKeyboardButton(
            text="✅ Tasdiqlash",
            callback_data=f"app_ord_ok:{order_id}",
        ),
        types.InlineKeyboardButton(
            text="❌ Rad etish",
            callback_data=f"app_ord_rej:{order_id}",
        ),
    )
    return kb


def _decode_receipt_photo(receipt_url: str):
    raw = (receipt_url or "").strip()
    if not raw:
        return None
    if raw.lower().startswith("data:image") and "," in raw:
        try:
            payload = raw.split(",", 1)[1]
            img_bytes = base64.b64decode(payload)
            bio = io.BytesIO(img_bytes)
            bio.name = "chek.jpg"
            return bio
        except Exception as err:
            logger.warning("Chek base64 ochishda xato: %s", err)
            return None
    return raw


def confirm_order_in_firestore(order_id: str) -> str:
    """Chekni tasdiqlaydi va kitoblar zaxirasini kamaytiradi."""
    data = _fs_get_doc("orders", order_id)
    if data is None:
        raise ValueError("Buyurtma topilmadi")
    if data.get("status") in ("confirmed", "preparing", "on_the_way", "delivered"):
        return str(data.get("orderCode") or order_id)

    for entry in data.get("items") or []:
        if isinstance(entry, dict):
            book_id = str(entry.get("bookId") or "").strip()
            qty = int(entry.get("quantity") or 1)
        else:
            parts = str(entry).split("||")
            if len(parts) < 4:
                continue
            book_id = parts[0].strip()
            qty = int(parts[3])
        if not book_id or qty <= 0:
            continue
        bdata = _fs_get_doc("books", book_id)
        if bdata is not None:
            cur_stock = int(bdata.get("stockCount") or 10)
            new_stock = max(0, cur_stock - qty)
            _fs_patch_doc(
                "books",
                book_id,
                {
                    "stockCount": new_stock,
                    "inStock": new_stock > 0,
                    "in_stock": new_stock > 0,
                },
                timestamp_fields=("updatedAt",),
            )

    history = list(data.get("statusHistory") or [])
    history.append("confirmed||Telegram admin orqali toʻlov tasdiqlandi")
    _fs_patch_doc(
        "orders",
        order_id,
        {
            "status": "confirmed",
            "rejectReason": "",
            "statusHistory": history[-18:],
        },
        timestamp_fields=("updatedAt",),
    )
    return str(data.get("orderCode") or order_id)


def reject_order_in_firestore(order_id: str, reason: str) -> None:
    clean_reason = reason.strip() or "Toʻlov cheki tasdiqlanmadi"
    data = _fs_get_doc("orders", order_id) or {}
    history = list(data.get("statusHistory") or [])
    history.append(f"rejected||{clean_reason}")
    _fs_patch_doc(
        "orders",
        order_id,
        {
            "status": "rejected",
            "rejectReason": clean_reason,
            "statusHistory": history[-18:],
        },
        timestamp_fields=("updatedAt",),
    )


def start_orders_snapshot_listener(
    bot,
    admin_chat_ids: Iterable[int],
    poll_interval_sec: int = 10,
):
    """Ilovadan `payment_review` buyurtmalarini har 10 soniyada yengil tekshirib adminlarga yuboradi."""
    global _orders_poll_thread
    if _orders_poll_thread and _orders_poll_thread.is_alive():
        return _orders_poll_thread

    targets = [int(x) for x in admin_chat_ids if str(x).lstrip("-").isdigit()]

    def _loop():
        while not _stop_event.is_set():
            try:
                docs = _fs_query_equals("orders", "status", "payment_review")
                for data in docs:
                    order_id = str(data.get("_id") or "")
                    source = data.get("source", "app")
                    receipt_url = (
                        data.get("receiptUrl") or data.get("receipt_url") or ""
                    ).strip()
                    notify_key = f"{order_id}:{len(receipt_url)}"
                    if not order_id or source != "app" or notify_key in _notified_orders:
                        continue

                    _notified_orders.add(notify_key)
                    caption = _format_order_caption(order_id, data)
                    markup = _admin_order_keyboard(order_id)
                    photo_payload = _decode_receipt_photo(receipt_url)
                    for chat_id in targets:
                        try:
                            if photo_payload is not None:
                                if hasattr(photo_payload, "seek"):
                                    photo_payload.seek(0)
                                bot.send_photo(
                                    chat_id,
                                    photo_payload,
                                    caption=caption,
                                    parse_mode="HTML",
                                    reply_markup=markup,
                                )
                            else:
                                bot.send_message(
                                    chat_id,
                                    caption,
                                    parse_mode="HTML",
                                    reply_markup=markup,
                                )
                        except Exception as send_err:
                            logger.warning(
                                "Admin xabar yuborishda xato (%s): %s",
                                chat_id,
                                send_err,
                            )
            except Exception as err:
                logger.warning("Orders tekshiruvida xato: %s", err)
            _stop_event.wait(poll_interval_sec)

    _orders_poll_thread = threading.Thread(
        target=_loop, daemon=True, name="iqro-orders-sync"
    )
    _orders_poll_thread.start()
    logger.info("Firestore orders yengil kuzatuvchisi ishga tushdi")
    return _orders_poll_thread


def register_firebase_handlers(bot, admin_ids: Iterable[int]) -> None:
    """`bot.py` ichida Firebase buyurtma tugmalari va rad etish sababi handlerlarini ulaydi."""
    allowed_admins = {int(x) for x in admin_ids}

    @bot.callback_query_handler(func=lambda c: (c.data or "").startswith("app_ord_"))
    def _on_app_order_callback(call):
        if call.from_user.id not in allowed_admins:
            bot.answer_callback_query(call.id, "Ruxsat yoʻq", show_alert=True)
            return
        data = call.data or ""
        if data.startswith("app_ord_ok:"):
            order_id = data.split(":", 1)[1]
            try:
                code = confirm_order_in_firestore(order_id)
                bot.answer_callback_query(call.id, f"{code} tasdiqlandi ✅")
                try:
                    bot.edit_message_reply_markup(
                        call.message.chat.id, call.message.message_id, reply_markup=None
                    )
                except Exception:
                    pass
                bot.send_message(
                    call.message.chat.id,
                    f"✅ Buyurtma <code>{html.escape(code)}</code> tasdiqlandi (zaxira kamaytirildi).",
                    parse_mode="HTML",
                )
            except Exception as err:
                bot.answer_callback_query(call.id, f"Xato: {err}", show_alert=True)
        elif data.startswith("app_ord_rej:"):
            order_id = data.split(":", 1)[1]
            bot.answer_callback_query(call.id, "Rad etish sababini yozing")
            msg = bot.send_message(
                call.message.chat.id,
                "✏️ Chekni rad etish sababini yozing (masalan: summa mos kelmadi yoki rasm xira):",
            )
            bot.register_next_step_handler(msg, _on_reject_reason_text, order_id)

    def _on_reject_reason_text(message, order_id: str):
        if message.from_user.id not in allowed_admins:
            return
        reason = (message.text or "").strip() or "Toʻlov cheki tasdiqlanmadi"
        try:
            reject_order_in_firestore(order_id, reason)
            bot.reply_to(
                message,
                f"❌ Buyurtma rad etildi.\nSabab: <i>{html.escape(reason)}</i>",
                parse_mode="HTML",
            )
        except Exception as err:
            bot.reply_to(message, f"Xatolik: {err}")
