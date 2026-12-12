# Iqro Termux Bot (`@iqroquvakitoblarbot`) — 100% Bepul Spark Rejimda Sinxronizatsiya

`firebase_sync.py` moduli **pullik Firebase Storage (Blaze)** talab qilmaydi — kitob muqovalari va toʻlov cheklari siqilgan rasm koʻrinishida bepul **Firestore** bazasida saqlanadi va ilova hamda Telegram bot oʻrtasida real vaqtda sinxronlanadi.

---

## 1. Service Account kalitini yuklab olish (`firebase_key.json`)

1. [Firebase Console](https://console.firebase.google.com/) ga kiring va **Default Gemini Project (`gen-lang-client-0801244435`)** ni oching.
2. Chap menyudan **⚙️ Settings → Project settings** → **Service accounts** boʻlimiga oʻting.
3. **Generate new private key** tugmasini bosing — telefonga `.json` fayl yuklanadi.
4. Termux'da uni bot papkasiga koʻchiring:
   ```bash
   cd ~/bot
   mv ~/storage/downloads/*firebase-adminsdk*.json ~/bot/firebase_key.json
   ```
   *(Hech qachon `firebase_key.json` ni GitHub'ga yuklamang!)*

---

## 2. Termux'da kutubxonani oʻrnatish

```bash
cd ~/bot
pkg install -y python-pillow
pip install firebase-admin
```

Soʻngra `termux_bot/firebase_sync.py` faylini `~/bot/firebase_sync.py` qilib joylashtiring.

---

## 3. `bot.py` ichiga ulash

`bot.py` ichida `bot = telebot.TeleBot(...)` dan keyin quyidagi 4 qatorni qoʻshing:

```python
import firebase_sync

firebase_sync.init_firebase()
firebase_sync.start_books_sync_listener()
firebase_sync.start_orders_snapshot_listener(bot, ADMIN_IDS)
firebase_sync.register_firebase_handlers(bot, ADMIN_IDS)
```

### Foydali funksiyalar:
- Botdan kitobga rasm biriktirganda ilovaga chiqarish:
  ```python
  firebase_sync.upload_book_cover_to_firebase(kitob_id, local_jpg_path)
  ```
- Ilovadagi «Telegram botda rasmiylashtirish» (`/start chk_<id>`) havolasini ochish:
  ```python
  checkout = firebase_sync.consume_pending_checkout(payload, message.from_user.id)
  ```
- Karta raqamini ilova bilan sinxronlash (`settings/payment`):
  ```python
  firebase_sync.update_payment_settings_in_firestore(TOLOV_KARTA, TOLOV_EGASI)
  ```
