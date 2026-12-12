# Iqro Termux Bot (`@iqroquvakitoblarbot`) — Firebase Sinxronizatsiya Qoʻllanmasi

Ushbu papkadagi `firebase_sync.py` moduli Termux'dagi `bot.py` (`@iqroquvakitoblarbot`) va Android **Iqro** ilovasini bitta Firebase Firestore hamda Storage bazasiga real vaqtda bogʻlaydi.

---

## 1. Service Account kalitini yuklab olish (`firebase_key.json`)

1. [Firebase Console](https://console.firebase.google.com/) ga kiring va **`gen-lang-client-0801244435`** loyihasini oching.
2. Chap menyudan **Project Settings** (tishli gʻildirak) → **Service Accounts** boʻlimiga oʻting.
3. **Generate new private key** tugmasini bosing va yuklangan `.json` faylni Termux'dagi bot papkasiga (`~/bot/firebase_key.json`) koʻchiring.
4. ⚠️ **Muhim:** `firebase_key.json` faylini hech qachon GitHub'ga yuklamang!

---

## 2. Termux'da paketlarni oʻrnatish

```bash
cd ~/bot
pkg update && pkg upgrade -y
pip install firebase-admin
```

Shuningdek `firebase_sync.py` faylini `~/bot/` papkasiga (`bot.py` yoniga) nusxalang.

---

## 3. Firebase Storage'ni faollashtirish (1 marta)

1. Firebase Console → **Build → Storage → Get started** tugmasini bosing.
2. Bucket nomi `gen-lang-client-0801244435.firebasestorage.app` boʻlgan Storage'ni yoqing.
3. **Rules** boʻlimiga loyiha ildizidagi `storage.rules` matnini joylashtiring va **Publish** bosing (`books/` hamma oʻqiy oladi, `receipts/` ga faqat kirgan mijoz yuklaydi).

---

## 4. `bot.py` ichiga ulash (3 qator kod)

`bot.py` boshida (masalan `bot = telebot.TeleBot(...)` dan keyin):

```python
import firebase_sync

firebase_sync.init_firebase()
firebase_sync.start_books_sync_listener()
firebase_sync.start_orders_snapshot_listener(bot, ADMIN_IDS)
firebase_sync.register_firebase_handlers(bot, ADMIN_IDS)
```

### Qoʻshimcha imkoniyatlar:

1. **Botdan yuklangan kitob rasmini ilovaga chiqarish:**
   Admin botda kitobga rasm biriktirganda:
   ```python
   image_url = firebase_sync.upload_book_cover_to_firebase(kitob_id, local_jpg_path)
   ```

2. **Ilovadagi «Telegram botda rasmiylashtirish» (`/start chk_<id>`) havolasi:**
   `/start` handlerida `message.text` da `chk_` boʻlsa:
   ```python
   if payload.startswith("chk_"):
       checkout = firebase_sync.consume_pending_checkout(payload, message.from_user.id)
       if checkout:
           # checkout["items"], checkout["recipientName"], checkout["phone"],
           # checkout["region"], checkout["district"], checkout["totalUzs"]
           ...
   ```

3. **Yagona profil (`users/{+998...}`):**
   Mijoz telefon raqamini kiritganda:
   ```python
   firebase_sync.upsert_user_by_phone(
       phone=telefon,
       full_name=ism,
       telegram_id=message.from_user.id,
       region=viloyat,
       district=tuman,
       address=manzil,
   )
   ```

4. **Toʻlov kartasini bulutga chiqarish (`settings/payment`):**
   ```python
   firebase_sync.update_payment_settings_in_firestore(TOLOV_KARTA, TOLOV_EGASI)
   ```
