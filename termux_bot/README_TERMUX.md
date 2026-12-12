# Iqro Termux Bot (`@iqroquvakitoblarbot`) — Yengil va Bepul Firebase Sinxronizatsiya

`firebase_sync.py` moduli **ogʻir `firebase-admin` / `grpcio` kutubxonalarini talab qilmaydi** va **telefoningizni qotirmaydi**. Faqat botda allaqachon bor `requests` hamda Termux'dagi tayyor `openssl` orqali toʻgʻridan-toʻgʻri Firestore REST API bilan ishlaydi.

---

## 1. Kalitni joylash (`firebase_key.json`)

```bash
cd ~/bot
cp bot.py bot.py.bak
cp iqro.db iqro.db.bak 2>/dev/null || true
mv ~/storage/downloads/*firebase-adminsdk*.json ~/bot/firebase_key.json
```

---

## 2. Ogʻir `pip install` shart emas!

Faqat Termux'da `openssl` borligiga ishonch hosil qiling (2 soniyada oʻrnatiladi, hech narsa kompilyatsiya qilmaydi):

```bash
pkg install -y openssl-tool
```

Soʻngra `firebase_sync.py` ni tushiring:

```bash
curl -L https://raw.githubusercontent.com/Abdurashid2007/Iqro/main/termux_bot/firebase_sync.py -o firebase_sync.py
```

---

## 3. `bot.py` eng oxiriga xavfsiz ulash

`bot.py` eng pastidagi `if __name__ == "__main__":` ichida `_him_boshlash()` dan keyin quyidagini qoʻshing:

```python
    try:
        import firebase_sync
        firebase_sync.init_firebase()
        firebase_sync.start_books_sync_listener()
        firebase_sync.start_orders_snapshot_listener(bot, ADMIN_IDS)
        firebase_sync.register_firebase_handlers(bot, ADMIN_IDS)
    except Exception as _fb_err:
        log.warning("Firebase ulanishida xato (bot oddiy rejimda ishlayveradi): %s", _fb_err)
```
