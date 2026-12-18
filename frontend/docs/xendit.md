# Pembayaran Premium (Xendit)

Pembayaran premium memakai **Xendit Invoice**. Tidak ada tombol yang bisa mengaktifkan
paket dari aplikasi.

Alasan memakai Invoice (bukan XenPayments/QR saja): satu halaman invoice sudah memuat
semua kanal — VA bank, e-wallet (OVO/DANA/GoPay/ShopeePay), QRIS, dan gerai retail — jadi
aplikasi cukup membuka satu URL dan tidak perlu memilih kanal sendiri.

## Alur

```
Aplikasi            Server Laravel                     Xendit
   |  POST /plan/orders   |                                |
   |--------------------->|  buat PlanOrder (pending)      |
   |                      |  POST v2/invoices ------------>|
   |                      |<---- id + invoice_url ---------|
   |<-- payment{redirect} |                                |
   |  buka invoice_url di WebView (PaymentDialog)            |
   |                      |                                |
   |                      |<--- webhook status PAID -------|
   |                      |  cek header x-callback-token   |
   |                      |  Plans::activate(order)        |
   |  GET /plan (polling) |  (kalau webhook tak sampai:    |
   |--------------------->|   status dibaca dari Xendit)   |
   |                      |  is_premium = true             |
```

Paket **hanya** aktif dari tiga jalur, semuanya memakai `Plans::activate()`:

1. webhook Xendit dengan `x-callback-token` yang sah,
2. *sync* status invoice saat aplikasi memanggil `GET /api/plan` (jaring pengaman kalau
   webhook tidak bisa masuk ke PC lokal),
3. admin bisa **mencabut** premium dari panel (bukan menyetujui — persetujuan manual sudah dihapus).

## Konfigurasi

Isi di `.env` backend (jangan pernah menaruh kunci di aplikasi):

```dotenv
XENDIT_SECRET_KEY=xnd_development_xxxxxxxxxxxxxxxx
XENDIT_CALLBACK_TOKEN=token-pilihan-anda
XENDIT_INVOICE_DURATION=86400
```

- **Secret key**: dashboard Xendit → **Settings → API Keys**. Kunci sandbox berakhiran
  `_development_...`; kunci production berakhiran `_production_...`. Host API sama
  (`https://api.xendit.co`) — mode ditentukan oleh jenis kunci.
- **Callback token**: dashboard Xendit → **Settings → Webhooks → Verification Token**.
  Boleh diisi token apa pun; yang penting nilainya sama dengan `.env`.

Setelah mengubah `.env`:

```bash
cd "D:/uji kompetensi/backend(laravel)/nutridiet-admin"
php artisan config:clear
```

### URL webhook

Dashboard Xendit → **Settings → Webhooks** → isi **Invoice** callback:

```
https://<domain-publik-anda>/api/xendit/callback
```

Untuk demo lokal, webhook tidak bisa masuk dari internet. Tiga pilihan:

1. **Tanpa kunci Xendit**: `gateway_ready = false` dan tidak ada halaman pembayaran;
   pesanan tetap `pending` sampai `PAYMENT_DRIVER=dummy` atau kunci Xendit diisi.
2. **Dengan kunci sandbox, tanpa webhook**: halaman invoice tetap terbuka dan bisa
   dibayar lewat simulator Xendit. Setelah dialog ditutup, aplikasi memeriksa
   `GET /api/plan`; server menanyakan status invoice langsung ke Xendit, jadi paket
   tetap aktif otomatis tanpa webhook.
3. **Dengan kunci sandbox + tunnel** (ngrok/cloudflared): daftarkan URL tunnel sebagai
   webhook Invoice, lalu pembayaran sandbox langsung mengaktifkan paket.

Cek cepat kesiapan server:

```bash
curl -s http://127.0.0.1:8000/api/config
# {"google_client_id":null,"xendit_ready":true,"payment_webhook_ready":true,...}
```

`payment_webhook_ready` hanya `true` kalau secret key **dan** callback token terisi —
tanpa token, siapa pun yang tahu URL callback bisa mengirim "PAID" palsu.

## Keamanan

| Hal | Penanganan |
|---|---|
| Webhook palsu | header `x-callback-token` dibandingkan dengan `hash_equals`; salah → 403 dan tidak ada aktivasi |
| Nominal | `amount` wajib sama dengan `plan_orders.amount`; `paid_amount` juga diperiksa untuk status PAID |
| Nomor pesanan | `external_id` = `ND-<id>-<6 karakter acak>`, bukan id berurutan |
| Webhook ganda | Xendit mengirim PAID lalu SETTLED; `Plans::activate()` idempotent sehingga masa aktif tidak dobel |
| Server key | hanya di `.env`, tidak pernah dikirim ke aplikasi (aplikasi memakai `invoice_url`) |
| Endpoint lama `/plan/orders/{order}/pay` | tetap ditutup (403) — dulu bisa mengaktifkan premium gratis |
| Polling `/api/plan` | membaca status Xendit paling sering 5 detik sekali per pesanan (cache) |

## Uji sandbox

1. `XENDIT_SECRET_KEY` diisi kunci sandbox, `php artisan config:clear`.
2. Buka aplikasi → **Premium** → pilih paket → **Bayar sekarang**.
3. Halaman invoice Xendit terbuka di aplikasi; pilih **QRIS** atau **VA** dan ikuti
   instruksi simulator (di mode sandbox, pembayaran disimulasikan, tidak ada uang nyata).
4. Selesai → kembali ke aplikasi → status berubah menjadi *Premium aktif* dalam beberapa
   detik (webhook atau sync status).

## Memeriksa tanpa membuka aplikasi

```bash
cd "D:/uji kompetensi/backend(laravel)/nutridiet-admin"

# 1. Route webhook & halaman penutup terdaftar
php artisan route:list --path=xendit
php artisan route:list --path=payment

# 2. Token verifikasi diuji (positif & negatif)
php artisan tinker --execute='
config(["services.xendit.secret_key" => "xnd", "services.xendit.callback_token" => "tok"]);
echo App\Support\Xendit::verifyCallbackToken("tok") ? "OK " : "GAGAL ";
echo App\Support\Xendit::verifyCallbackToken("salah") ? "BOCOR" : "DITOLAK";'

# 3. Callback lokal meniru Xendit (ganti external_id dengan yang ada di DB)
curl -s -X POST http://127.0.0.1:8000/api/xendit/callback \
  -H "Content-Type: application/json" -H "x-callback-token: <token>" \
  -d '{"id":"inv-uji","external_id":"ND-1-ABC123","status":"PAID","amount":29000,"paid_amount":29000}'

# 4. Seluruh test (termasuk tests/Feature/XenditCallbackTest.php)
php -d extension=pdo_sqlite vendor/bin/phpunit
```

## Kolom database

| Kolom | Isi |
|---|---|
| `gateway` | `xendit` |
| `gateway_ref` | `id` invoice Xendit |
| `gateway_order_id` | `external_id` (`ND-<id>-<acak>`) yang dicari saat webhook masuk |
| `gateway_url` | `invoice_url` yang dibuka aplikasi |
| `gateway_status` | status terakhir: `PENDING`, `PAID`, `SETTLED`, `EXPIRED` |

## Mode simulasi gaya checkout Xendit (`PAYMENT_DRIVER=dummy`)

Halaman pembayaran simulasi dibuat semirip invoice Xendit: banner merah *Test Mode*,
nominal biru `IDR 29.000`, daftar metode (Bank Transfer, Credit/Debit Card, Retail
Outlet, **E-Wallet → ShopeePay & GoPay**, QR Payments, Direct Debit), panel
*Order Summary*, dan pil *Powered by xendit*.

```dotenv
PAYMENT_DRIVER=dummy
PAYMENT_DUMMY_PIN=123456    # PIN yang wajib diketik
```

### Alur

| Langkah | Yang dilihat pengguna | Status pesanan |
|---|---|---|
| 1 | Checkout gaya Xendit, metode **E-Wallet** terbuka: **ShopeePay, GoPay, DANA, PayPal** (ikon merek masing-masing) | `pending` |
| 2 | Layar e-wallet (header warna merek + logo): akun `0812 •••• 8899`, saldo, merchant Nutridiet, nominal | `pending` |
| 3 | Field **PIN** (titik-titik, tanpa garis tebal bawaan browser) + tombol `Bayar IDR 29.000` | `pending` |
| 4 | **Pembayaran berhasil** (centang hijau) → halaman menutup sendiri ke `/api/payment/finish` | `approved` |

### Ikon merek

Logo digambar sebagai **SVG inline** di halaman, bukan diambil dari internet — demo harus
tetap tampil saat PC hanya terhubung ke HP lewat `adb reverse`:

| Kanal | Ikon |
|---|---|
| ShopeePay | jalur lambang Shopee (Simple Icons, CC0) putih di kotak oranye `#EE4D2D` |
| GoPay | wordmark `gopay` putih di kotak hijau `#00AA13` |
| DANA | wordmark `dana` putih di kotak biru `#118EEA` |
| PayPal | lambang P resmi (Simple Icons) biru di kotak putih |

### Dibuka di browser, kembali lewat deep link

Halaman pembayaran tidak lagi ditampilkan di dalam dialog WebView aplikasi: aplikasi
melempar URL-nya ke **browser bawaan** (`Intent.ACTION_VIEW`) supaya tampil penuh tanpa
bingkai. Setelah selesai, halaman penutup server mengembalikan pengguna ke aplikasi:

```
browser: /api/payment/finish   →   nutridiet://payment/done?order=35
                                    ↓ ditangkap PaymentReturnActivity
                                   PremiumActivity (extra check_payment=true)
                                    ↓ GET /api/plan
                                   status paket diperbarui
```

| Bagian | Isi |
|---|---|
| `PaymentReturnActivity` | `exported=true`, `Theme.NoDisplay`, intent-filter `nutridiet://payment` — hanya meneruskan ke layar Premium lalu `finish()` |
| `PremiumActivity.openPayment()` | buka browser; kalau perangkat tidak punya browser, WebView `PaymentDialog` dipakai sebagai cadangan |
| `PremiumActivity.onResume()` | setelah kembali dari browser (walau tanpa deep link, mis. tombol Back), status paket diperiksa ulang |
| Halaman penutup | tombol **"Kembali ke aplikasi Nutridiet"** + pengalihan otomatis 0,9 detik |
| Struk (mode dummy) | tombol **"Buka aplikasi Nutridiet"** + pengalihan otomatis 2,2 detik |

### Terasa seperti pembayaran sungguhan

| Detail | Tempat |
|---|---|
| Hitung mundur masa bayar berjalan (`sisa 23:58:41`) | halaman checkout |
| Catatan "Koneksi aman · data pembayaran tidak disimpan di perangkat ini" | bawah daftar metode |
| Rincian dana: Nominal, Biaya layanan IDR 0, Total, **Sumber dana saldo**, saldo setelah bayar | layar e-wallet |
| Halaman **"Memproses pembayaran"** (spinner ~2 detik) sebelum struk muncul | setelah PIN benar |
| Struk: badge **LUNAS**, nomor referensi, metode, waktu WIB | halaman hasil |

### Aturan PIN

| Kejadian | Hasil |
|---|---|
| PIN benar (`123456`) | `Plans::activate()`, `gateway=dummy`, `gateway_status=PAID`, kanal tersimpan di `payment_channel` |
| PIN salah | **pembayaran ditolak** — "PIN salah — pembayaran ditolak. Sisa percobaan: N dari 3", status tetap `pending` |
| 3× salah | pesanan **dijeda 24 jam**: `payment_locked_until = now()+24 jam` (tersimpan di database, tahan restart), halaman menampilkan "Pembayaran dijeda 24 jam … s.d. <tanggal> WIB" |
| Masa jeda lewat | otomatis bisa dibayar lagi tanpa campur tangan admin |

Percobaan PIN (`payment_pin_fails`) dan masa jeda (`payment_locked_until`) tersimpan di
`plan_orders`, jadi panel admin ikut menampilkan "PIN ditahan s.d. …".

### Melihat satu layar langsung (untuk demo)

```
…/api/payment/dummy/{order}?sig=…                     → checkout gaya Xendit
…&channel=shopeepay                                   → layar ShopeePay (tanpa PIN)
…&channel=gopay&step=pin                              → layar PIN GoPay
```

Pratinjau lewat GET tidak menyimpan pilihan dan tidak mengaktifkan apa pun.

---

## Memakai e-wallet **asli** dari Xendit sandbox

Kalau yang diinginkan adalah halaman Xendit sungguhan (seperti tangkapan layar invoice
Xendit), pakai driver Xendit lalu batasi kanalnya ke e-wallet:

```dotenv
PAYMENT_DRIVER=xendit
XENDIT_PAYMENT_METHODS=SHOPEEPAY,OVO,DANA
```

Hasilnya invoice nyata di sandbox (contoh uji: `checkout-staging.xendit.co/web/6b0e1ca4…`)
dengan banner merah *You are in Test Mode…*, `IDR 29.000` biru, grup **E-Wallet**
(OVO · ShopeePay · DANA), dan pil *Powered by xendit* — persis seperti halaman checkout
Xendit pada umumnya. Pembayaran diselesaikan di simulator sandbox milik bank/e-wallet,
lalu status masuk lewat callback (`/api/xendit/callback`) atau dibaca ulang saat
aplikasi memanggil `GET /api/plan`.

Catatan kanal:

| Kanal | Invoice Xendit | XenPayments (ewallets/charges) |
|---|---|---|
| ShopeePay | ✅ `SHOPEEPAY` | ✅ (perlu akun terhubung) |
| OVO, DANA, LinkAja | ✅ | ✅ |
| **GoPay** | ❌ tidak tersedia di Invoice | ✅ `GOPAY` (butuh XenPayments + linked account) |

Karena itu **GoPay** tetap disediakan di halaman simulasi (mode `dummy`) supaya demo bisa
menampilkan ShopeePay **dan** GoPay sekaligus, sementara transaksi e-wallet sungguhan
memakai ShopeePay/OVO/DANA lewat Invoice sandbox.

Diuji oleh `tests/Feature/DummyPaymentTest.php` (15 kasus) dan manual dari HP lewat
wireless: checkout gaya Xendit → layar ShopeePay/GoPay → PIN salah (ditolak) → 3× salah
(dijeda 24 jam, `payment_locked_until` terisi) → PIN benar (`Pembayaran berhasil`,
`is_premium: true`).
