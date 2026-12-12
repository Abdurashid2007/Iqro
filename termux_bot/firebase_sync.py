#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Iqro | Firebase Firestore + Storage sinxronizatsiya moduli (Termux bot uchun).

Ushbu modul @iqroquvakitoblarbot (`bot.py`) bilan Android ilova o'rtasida
ikki tomonlama real-time sinxronizatsiyani ta'minlaydi:
  1. Kitob muqovalari: Firebase Storage (`books/{book_id}.jpg`) va `imageUrl` / `image_url`.
  2. Kitoblar bazasi (`books/{book_id}` <-> SQLite `kitoblar`).
  3. Yagona foydalanuvchi profili (`users/{+998...}`).
  4. Deep Link (`/start chk_<checkout_id>`): ilova savatini botda ochish.
  5. Buyurtmalar (`orders`): ilovadan tushgan chekli buyurtmalarni adminlarga
     avtomatik yuborish va Tasdiqlash / Rad etish tugmalari bilan boshqarish.
"""

from __future__ import annotations

import html
import json
import logging
import os
import re
import sqlite3
import threading
import time
from typing import Any, Callable, Dict, Iterable, List, Optional, Tuple

import firebase_admin
from firebase_admin import credentials, firestore, storage
from telebot import types

logger = logging.getLogger("iqro.firebase_sync")

FIREBASE_DATABASE_ID = os.environ.get(
    "IQRO_FIRESTORE_DB",
    "ai-studio-android-iqro-27724aee-f6c8-476c-aa18-40318baf1dc8",
)
FIREBASE_STORAGE_BUCKET = os.environ.get(
    "IQRO_STORAGE_BUCKET",
    "gen-lang-client-0801244435.firebasestorage.app",
)
DEFAULT_KEY_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "firebase_key.json"
)
DEFAULT_SQLITE_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "iqro.db"
)

_firebase_lock = threading.RLock()
_db_client = None
_bucket_client = None
_notified_orders: set[str] = set()
_pending_reject_prompts: Dict[int, str] = {}


def init_firebase(
    key_path: str = DEFAULT_KEY_PATH,
    database_id: str = FIREBASE_DATABASE_ID,
    bucket_name: str = FIREBASE_STORAGE_BUCKET,
):
    """Firebase Admin SDK ni ishga tushiradi va (firestore_client, storage_bucket) qaytaradi."""
    global _db_client, _bucket_client
    with _firebase_lock:
        if _db_client is not None and _bucket_client is not None:
            return _db_client, _bucket_client

        if not os.path.exists(key_path):
            raise FileNotFoundError(
                f"Firebase Service Account kaliti topilmadi: {key_path}. "
                "Firebase Console -> Project Settings -> Service Accounts dan yuklab oling."
            )

        if not firebase_admin._apps:
            cred = credentials.Certificate(key_path)
            firebase_admin.initialize_app(
                cred,
                {"storageBucket": bucket_name},
            )

        _db_client = firestore.client(database_id=database_id)
        _bucket_client = storage.bucket(bucket_name)
        logger.info("Firebase ulanishi tayyor (db=%s, bucket=%s)", database_id, bucket_name)
        return _db_client, _bucket_client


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


def upload_book_cover_to_firebase(
    book_id: str,
    image_source: bytes | str,
    content_type: str = "image/jpeg",
) -> str:
    """
    Kitob muqova rasmini Firebase Storage (`books/{book_id}.jpg`) ga yuklaydi,
    ommaviy o'qish uchun ochadi va Firestore `books/{book_id}` ga `imageUrl` / `image_url` yozadi.
    """
    db, bucket = init_firebase()
    clean_id = str(book_id).strip()
    if not clean_id:
        raise ValueError("book_id bo'sh bo'lishi mumkin emas")

    blob = bucket.blob(f"books/{clean_id}.jpg")
    if isinstance(image_source, (bytes, bytearray)):
        blob.upload_from_string(bytes(image_source), content_type=content_type)
    elif isinstance(image_source, str) and os.path.exists(image_source):
        blob.upload_from_filename(image_source, content_type=content_type)
    else:
        raise ValueError("image_source fayl yo'li yoki bytes bo'lishi kerak")

    blob.make_public()
    public_url = blob.public_url

    db.collection("books").document(clean_id).set(
        {
            "imageUrl": public_url,
            "image_url": public_url,
            "updatedAt": firestore.SERVER_TIMESTAMP,
            "updated_at": firestore.SERVER_TIMESTAMP,
        },
        merge=True,
    )
    logger.info("Muqova yuklandi: books/%s -> %s", clean_id, public_url)
    return public_url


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
    """Botdagi kitob o'zgarishini Firestore `books/{book_id}` hujjatiga yozadi."""
    db, _ = init_firebase()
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
        "updatedAt": firestore.SERVER_TIMESTAMP,
        "updated_at": firestore.SERVER_TIMESTAMP,
    }
    if image_url.strip():
        payload["imageUrl"] = image_url.strip()
        payload["image_url"] = image_url.strip()

    db.collection("books").document(clean_id).set(payload, merge=True)


def upsert_user_by_phone(
    phone: str,
    full_name: str,
    telegram_id: int,
    region: str = "",
    district: str = "",
    address: str = "",
    role: str = "customer",
) -> str:
    """Telefon raqamini asosiy bog'lovchi kalit (`users/+998...`) sifatida saqlaydi."""
    phone_key = normalize_phone_key(phone)
    if not phone_key:
        raise ValueError("Yaroqli telefon raqami talab qilinadi")
    db, _ = init_firebase()
    db.collection("users").document(phone_key).set(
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
            "updatedAt": firestore.SERVER_TIMESTAMP,
        },
        merge=True,
    )
    return phone_key


def update_payment_settings_in_firestore(card_number: str, card_holder: str) -> None:
    """Bot .env yoki admin paneldan karta ma'lumotini `settings/payment` ga sinxronlaydi."""
    digits = re.sub(r"\D", "", card_number or "")
    if len(digits) < 16 or not card_holder.strip():
        return
    formatted = " ".join(digits[i : i + 4] for i in range(0, len(digits), 4))
    db, _ = init_firebase()
    db.collection("settings").document("payment").set(
        {
            "cardNumber": formatted,
            "card_number": formatted,
            "cardHolder": card_holder.strip(),
            "card_holder": card_holder.strip(),
            "updatedAt": firestore.SERVER_TIMESTAMP,
        },
        merge=True,
    )


def consume_pending_checkout(
    checkout_id: str, telegram_id: Optional[int] = None
) -> Optional[Dict[str, Any]]:
    """
    Ilovadagi «Telegram botda rasmiylashtirish» tugmasidan kelgan
    `/start chk_<checkout_id>` so'rovini o'qiydi va savat tarkibini qaytaradi.
    """
    clean_id = (checkout_id or "").strip().removeprefix("chk_")
    if not clean_id:
        return None
    db, _ = init_firebase()
    doc_ref = db.collection("pending_checkouts").document(clean_id)
    snap = doc_ref.get()
    if not snap.exists:
        return None
    data = snap.to_dict() or {}
    updates: Dict[str, Any] = {
        "status": "opened_in_bot",
        "openedAt": firestore.SERVER_TIMESTAMP,
    }
    if telegram_id is not None:
        updates["telegramId"] = int(telegram_id)
        updates["telegram_id"] = int(telegram_id)
    doc_ref.set(updates, merge=True)
    return data


def _sync_book_row_to_sqlite(sqlite_path: str, book_id: str, data: Dict[str, Any]) -> None:
    """Firestore `books` hujjatidagi rasm/narx/holatni mahalliy `iqro.db` ga aks ettiradi."""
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
):
    """Firestore `books` kolleksiyasini real vaqtda tinglab bot bazasini yangilaydi."""
    db, _ = init_firebase()

    def _on_snapshot(col_snapshot, changes, read_time):
        for change in changes:
            if change.type.name in ("ADDED", "MODIFIED"):
                doc = change.document
                data = doc.to_dict() or {}
                _sync_book_row_to_sqlite(sqlite_path, doc.id, data)
                if on_book_changed:
                    try:
                        on_book_changed(doc.id, data)
                    except Exception as cb_err:
                        logger.warning("Book callback error: %s", cb_err)

    watch = db.collection("books").on_snapshot(_on_snapshot)
    logger.info("Firestore books on_snapshot tinglovchisi ishga tushdi")
    return watch


def _format_order_caption(order_id: str, order: Dict[str, Any]) -> str:
    code = html.escape(str(order.get("orderCode") or order.get("order_code") or order_id))
    name = html.escape(str(order.get("recipientName") or "Mijoz"))
    phone = html.escape(str(order.get("phone") or order.get("userPhone") or ""))
    region = html.escape(str(order.get("region") or ""))
    district = html.escape(str(order.get("district") or ""))
    address = html.escape(str(order.get("address") or order.get("deliveryAddress") or ""))
    delivery = html.escape(str(order.get("deliveryType") or ""))
    total = int(order.get("totalUzs") or order.get("total_price") or 0)
    items_summary = html.escape(str(order.get("itemsSummary") or ""))

    return (
        f"🆕 <b>Ilovadan yangi toʻlov cheki!</b>\n"
        f"Buyurtma: <code>{code}</code>\n"
        f"Mijoz: <b>{name}</b> ({phone})\n"
        f"Hudud: {region}, {district}\n"
        f"Manzil: {address}\n"
        f"Usul: <code>{delivery}</code>\n"
        f"Kitoblar: {items_summary}\n"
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


def confirm_order_in_firestore(order_id: str) -> str:
    """Chekni tasdiqlaydi va kitoblar zaxirasini tranzaksiya bilan kamaytiradi."""
    db, _ = init_firebase()
    order_ref = db.collection("orders").document(order_id)

    @firestore.transactional
    def _txn(transaction):
        snap = order_ref.get(transaction=transaction)
        if not snap.exists:
            raise ValueError("Buyurtma topilmadi")
        data = snap.to_dict() or {}
        if data.get("status") in ("confirmed", "preparing", "on_the_way", "delivered"):
            return str(data.get("orderCode") or order_id)

        raw_items = data.get("items") or []
        parsed_items: List[Dict[str, Any]] = []
        if isinstance(raw_items, str) and raw_items.strip().startswith("["):
            try:
                parsed_items = json.loads(raw_items)
            except Exception:
                parsed_items = []
        elif isinstance(raw_items, list):
            parsed_items = raw_items

        for item in parsed_items:
            book_id = str(item.get("bookId") or "").strip()
            qty = int(item.get("quantity") or 1)
            if not book_id or qty <= 0:
                continue
            book_ref = db.collection("books").document(book_id)
            book_snap = book_ref.get(transaction=transaction)
            if book_snap.exists:
                bdata = book_snap.to_dict() or {}
                cur_stock = int(bdata.get("stockCount") or 10)
                new_stock = max(0, cur_stock - qty)
                transaction.update(
                    book_ref,
                    {
                        "stockCount": new_stock,
                        "inStock": new_stock > 0,
                        "in_stock": new_stock > 0,
                        "updatedAt": firestore.SERVER_TIMESTAMP,
                    },
                )

        transaction.update(
            order_ref,
            {
                "status": "confirmed",
                "rejectReason": "",
                "reject_reason": "",
                "adminNote": "Telegram admin orqali tasdiqlandi",
                "updatedAt": firestore.SERVER_TIMESTAMP,
            },
        )
        return str(data.get("orderCode") or order_id)

    return _txn(db.transaction())


def reject_order_in_firestore(order_id: str, reason: str) -> None:
    """Yuklangan to'lov chekini sabab ko'rsatib rad etadi."""
    db, _ = init_firebase()
    clean_reason = reason.strip() or "Toʻlov cheki tasdiqlanmadi"
    db.collection("orders").document(order_id).update(
        {
            "status": "rejected",
            "rejectReason": clean_reason,
            "reject_reason": clean_reason,
            "adminNote": clean_reason,
            "updatedAt": firestore.SERVER_TIMESTAMP,
        }
    )


def start_orders_snapshot_listener(
    bot,
    admin_chat_ids: Iterable[int],
):
    """
    Ilovadan `source == "app"` va `status == "payment_review"` holatidagi buyurtma
    tushishi bilan adminlar guruhi/chatiga chek rasmini va tasdiqlash tugmalarini yuboradi.
    """
    db, _ = init_firebase()
    targets = [int(x) for x in admin_chat_ids if str(x).lstrip("-").isdigit()]

    def _on_orders_snapshot(col_snapshot, changes, read_time):
        for change in changes:
            if change.type.name not in ("ADDED", "MODIFIED"):
                continue
            doc = change.document
            data = doc.to_dict() or {}
            status = data.get("status")
            source = data.get("source", "app")
            receipt_url = (data.get("receiptUrl") or data.get("receipt_url") or "").strip()
            notify_key = f"{doc.id}:{status}:{receipt_url}"
            if source != "app" or status != "payment_review" or notify_key in _notified_orders:
                continue

            _notified_orders.add(notify_key)
            caption = _format_order_caption(doc.id, data)
            markup = _admin_order_keyboard(doc.id)
            for chat_id in targets:
                try:
                    if receipt_url:
                        bot.send_photo(
                            chat_id,
                            receipt_url,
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
                    logger.warning("Admin xabar yuborishda xato (%s): %s", chat_id, send_err)

    query = db.collection("orders").where("status", "==", "payment_review")
    watch = query.on_snapshot(_on_orders_snapshot)
    logger.info("Firestore orders on_snapshot tinglovchisi ishga tushdi")
    return watch


def register_firebase_handlers(bot, admin_ids: Iterable[int]) -> None:
    """
    `bot.py` ichida Firebase buyurtma callbacklari va chek rad etish sababi
    handlerlarini ro'yxatdan o'tkazadi.
    """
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
            _pending_reject_prompts[call.from_user.id] = order_id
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
