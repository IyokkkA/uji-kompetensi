# Catatan Keamanan Backend

Dokumen ini mencatat keputusan keamanan pada API Nutridiet, termasuk **risiko yang
sengaja diterima** untuk keperluan demo seminar. Setiap poin di bawah bisa ditunjuk
langsung di kode atau test.

## 1. Token Bearer sekarang punya masa berlaku

- Sebelumnya `config/sanctum.php` → `'expiration' => null`, artinya token berlaku
  **selamanya** dan satu token yang bocor memberi akses permanen.
- Sekarang `'expiration' => env('SANCTUM_EXPIRATION', 43200)` (30 hari).
- Variabel bisa diubah lewat `.env` tanpa menyentuh kode.

## 2. "Keluar dari semua perangkat"

- Endpoint baru `POST /api/logout-all` mencabut **semua** token akun.
- Dipakai tombol baru di layar Profil aplikasi (Android).
- Berguna saat HP hilang: sesi lama langsung mati di server, tidak menunggu 30 hari.
- Bukti uji: `tests/Feature/ApiSecurityTest.php` → `test_logout_all_mencabut_semua_token`.

## 3. Pengguna tidak bisa mengaktifkan Premium sendiri

- Dulu `POST /api/plan/orders/{id}/pay` menandai pesanan lunas dan **langsung**
  mengaktifkan Premium tanpa uang berpindah — akun gratis bisa menjadi Premium
  hanya dengan satu request.
- Sekarang endpoint itu membalas **403** dengan pesan "menunggu pembayaran";
  pengaktifan hanya lewat `Admin\AdminPlanOrderController::approve`.
- Bukti uji: `test_pengguna_tidak_bisa_mengaktifkan_premium_sendiri`.
- Catatan untuk pengembangan lanjut: kalau memakai gateway (Xendit, lihat docs/xendit.md), endpoint ini
  diganti menjadi **webhook** yang memverifikasi tanda tangan gateway, bukan dipanggil
  dari aplikasi.

## 4. Kode OTP tidak lagi ditulis ke log

- Sebelumnya `OtpController` dan `ProfileController` menulis kode 6 angka ke
  `storage/logs/laravel.log` selama `APP_ENV=local`. `APP_ENV` pada `.env` proyek ini
  memang `local`, jadi seluruh OTP tercatat sebagai teks biasa.
- Sekarang default-nya **mati**, dan hanya menyala kalau diminta eksplisit:
  `OTP_LOG_CODE=true` di `.env` (khusus demo tanpa SMTP).
- Mekanisme OTP sendiri tetap kuat: hash bcrypt, TTL 5 menit, maksimal 5 percobaan,
  sekali pakai, token lanjutan 48 karakter acak yang disimpan sebagai SHA-256.

## 5. Request tanpa token menjawab 401 JSON

- Sebelumnya memicu `Route [login] not defined` → HTTP 500 dengan pesan yang benar
  tetapi status salah, sehingga aplikasi dan monitoring salah tafsir.
- Sekarang `bootstrap/app.php` menangkap `AuthenticationException` untuk `api/*` dan
  membalas `401 {"message":"Sesi berakhir..."}`.

## 5b. CAPTCHA diperiksa SEBELUM kode OTP dikirim

Urutan pemeriksaan di `POST /api/otp/request` (purpose=register):

1. Validasi isian.
2. **CAPTCHA** (`Captcha::verify` atau `Recaptcha::verify`).
3. Baru kemudian: cek "email sudah terdaftar", buat kode OTP, dan kirim email.

Akibatnya:

- Tanpa captcha yang benar → `422 {"captcha_required": true}`, **tidak ada email terkirim**
  dan tidak ada baris OTP dibuat. Bot tidak bisa membanjiri kotak masuk orang lain.
- Email terdaftar pun tidak bisa ditebak tanpa captcha, karena pemeriksaan captcha
  berada di atas pemeriksaan email.
- Kirim ulang kode (layar OTP) tidak perlu captcha baru, tetapi dibatasi: hanya dalam
  5 menit setelah captcha lolos, maksimal 3 pengiriman per 10 menit per email.
- `POST /api/register` tetap memeriksa captcha **kalau** tokennya masih menunggu jawaban
  (lapis kedua). Pada alur normal token sudah terpakai di langkah OTP, jadi pendaftaran
  tidak gagal karenanya.

Diuji di `tests/Feature/CaptchaTest.php` (14 tes): tanpa captcha tidak ada email, posisi
salah ditolak, posisi benar mengirim email, kirim ulang diizinkan, dan batas 3× per 10 menit.

### Pendaftaran lewat Google juga dijaga CAPTCHA

`POST /api/auth/google` memeriksa CAPTCHA **hanya saat akunnya benar-benar baru** (belum ada
user dengan `google_id`/email itu). Pengguna lama yang masuk lagi lewat Google tidak dimintai
CAPTCHA, jadi login sehari-hari tetap satu ketuk. Kalau CAPTCHA gagal, server menjawab
`422 {"captcha_required": true}` **sebelum** baris `users` dibuat, jadi tidak ada akun yatim.

Diuji di `tests/Feature/GoogleCaptchaTest.php` (4 tes): pendaftaran Google baru tanpa captcha
ditolak dan tidak membuat akun, dengan captcha benar akun dibuat, dengan captcha salah ditolak,
dan akun lama tetap masuk tanpa captcha.

## 5c. Google reCAPTCHA (opsional, tidak dipakai saat demo)

Kunci reCAPTCHA sudah bisa dipakai server, tetapi **tidak diaktifkan**:

| Variabel `.env` | Arti |
|---|---|
| `CAPTCHA_MODE=puzzle` | **Bawaan.** CAPTCHA puzzle buatan sendiri, jalan tanpa internet. |
| `CAPTCHA_MODE=recaptcha` | Verifikasi token ke `https://www.google.com/recaptcha/api/siteverify` (`App\Support\Recaptcha`). |

Kenapa tidak dipakai: kunci yang tersedia bertipe **v3** (tanpa kotak centang) dan Google
menolak halaman yang dimuat dari `localhost`/`127.0.0.1`. Hasil uji nyata dari perangkat:
token berhasil dibuat (549 karakter) tetapi `siteverify` membalas
`{"success":false,"error-codes":["browser-error"]}` — artinya domain halaman belum diizinkan
untuk kunci tersebut. Jadi reCAPTCHA baru berguna kalau backend punya domain publik HTTPS
yang didaftarkan di konsol Google, dan halaman widget dimuat dari domain itu.

Catatan keamanan: `RECAPTCHA_SECRET_KEY` hanya ada di `.env` server, tidak pernah dikirim ke
aplikasi. Kalau kunci pernah tertempel di chat/log, regenerasi lewat konsol Google.

## 5d. Akun baru hanya dibuat setelah CAPTCHA **dan** OTP berhasil

Tidak ada baris `users` yang ditulis sebelum kedua syarat itu lolos:

| Jalur | Urutan sebenarnya |
|---|---|
| Daftar dengan email | `POST /api/captcha` -> `POST /api/otp/request` (**captcha diperiksa di sini**) -> `POST /api/otp/verify` -> `POST /api/register` **baru** `User::create` |
| Daftar dengan Google | `POST /api/auth/google` (**captcha**) -> kode OTP dikirim, server mengembalikan `pending_token` **tanpa membuat akun** -> `POST /api/otp/verify` -> `POST /api/auth/google/complete` **baru** `User::create` |

Kenapa begitu: dulu pendaftaran Google langsung membuat akun (`email_verified_at`
kosong) sebelum OTP. Akibatnya pendaftaran yang dibatalkan meninggalkan akun "setengah
jadi" di database, dan tombol daftar bisa dipakai berulang untuk menumpuk akun.

Sekarang:

- Batal di tengah jalan = **tidak ada** baris `users` (dibuktikan tes: hitungan user = 0).
- Mencoba daftar lagi = harus ambil CAPTCHA baru dan menyelesaikan OTP lagi.
- `pending_token` adalah tiket terenkripsi (`Crypt`, butuh `APP_KEY`) berisi klaim Google +
  kedaluwarsa 15 menit. Tanpa tiket itu, `/api/auth/google/complete` menolak (422), jadi
  orang tidak bisa membuat akun lewat endpoint itu tanpa melewati CAPTCHA.
- `POST /api/auth/google/complete` sekarang publik (belum ada sesi), keamanannya bergantung
  pada `pending_token` + `otp_token`, bukan pada Bearer token.
- Kirim ulang kode saat menunggu OTP Google diizinkan, tetapi hanya bila `pending_token`
  sah dan emailnya sama.

Diuji di `tests/Feature/GoogleCaptchaTest.php` (5 tes): tanpa captcha tidak ada akun & tidak
ada email, captcha benar -> OTP terkirim tetapi akun **belum** dibuat, akun dibuat hanya
setelah OTP benar, OTP salah -> tetap tanpa akun, dan akun lama masuk tanpa captcha.

## 5e. CAPTCHA: satu saklar, tiga penyedia (`CAPTCHA_MODE`)

| `CAPTCHA_MODE` | Penyedia | Butuh internet | Catatan |
|---|---|---|---|
| `puzzle` (bawaan) | geser potongan (server sendiri) | tidak | jalan dengan `adb reverse` saja |
| `turnstile` | **Cloudflare Turnstile** | ya | widget dibuka di browser HP |
| `recaptcha` | Google reCAPTCHA | ya | kunci v3 menolak `localhost` |

Semua mode diperiksa di satu tempat, `App\Support\CaptchaGuard`:

- `mode()` memilih penyedia; kalau kunci penyedia kosong, otomatis jatuh ke `puzzle`
  supaya pendaftaran tidak pernah mati.
- `passes()` memeriksa bukti sesuai mode: jawaban puzzle, `captcha_ticket` (Turnstile),
  atau `recaptcha_token`.

### Bagaimana Turnstile dipakai di aplikasi HP

1. Layar Daftar membaca `GET /api/config` → `captcha_mode: "turnstile"` + `captcha_page_url`.
2. Kartu puzzle disembunyikan, muncul tombol **Verifikasi Sekarang**.
3. Tombol membuka `GET /api/captcha/turnstile` di browser (layar penuh). Halaman ini
   menampilkan kotak **"Saya bukan robot"** yang harus ditekan pengguna: widget dirender
   dengan `execution: "execute"` + `appearance: "execute"`, jadi tantangan Cloudflare
   **tidak** berjalan sendiri saat halaman dibuka. `turnstile.execute()` baru dipanggil
   dari klik itu, sehingga lolosnya verifikasi benar-benar karena tindakan manusia.
4. Widget Cloudflare selesai → halaman mengirim token ke `POST /api/captcha/turnstile/verify`.
5. Server memverifikasi token ke Cloudflare (`siteverify`, secret hanya di server), lalu
   menerbitkan **tiket sekali pakai** (`App\Support\CaptchaTicket`, cache 10 menit).
6. Browser diarahkan ke `nutridiet://captcha?ticket=...` → `CaptchaReturnActivity` menyimpan
   tiket di memori → kembali ke layar Daftar.
7. Tiket dikirim sebagai `captcha_ticket` saat `POST /api/otp/request` (email) atau
   `POST /api/auth/google` (Google). Server memakainya sekali, lalu menghapusnya.

Layar **Masuk** memakai alur yang sama: kalau akun Google yang dipilih belum terdaftar,
login dianggap pendaftaran -> verifikasi Cloudflare -> kode OTP dikirim -> layar OTP.
Aplikasi menyimpan ID token sementara, jadi setelah verifikasi selesai prosesnya berlanjut
otomatis tanpa memilih akun Google sekali lagi.

Karena yang dipercaya adalah **tiket yang diterbitkan server**, aplikasi tidak bisa mengaku
"sudah captcha" tanpa benar-benar melewati widget Cloudflare. Alur akun-baru-baru-dibuat-
setelah-OTP (bagian 5d) tetap berlaku.

Diuji di `tests/Feature/TurnstileTest.php` (9 tes): mode jatuh ke puzzle saat kunci kosong,
tiket sekali pakai, Cloudflare sukses → tiket terbit, Cloudflare menolak → tanpa tiket, OTP
tanpa tiket ditolak tanpa email, OTP dengan tiket sah mengirim email, tiket tidak bisa dipakai
untuk email kedua, halaman widget 404 saat mode lain, dan secret tidak bocor ke halaman.

## 5f. Aturan kata sandi untuk akun baru

`POST /api/register` mewajibkan kata sandi:

- minimal **8 karakter**;
- memuat **huruf besar**, **huruf kecil**, **angka**, dan **simbol** (apa pun di luar huruf/angka);
- sama dengan kolom konfirmasi.

Pesan galatnya menyebut bagian yang kurang, contoh:
`"Kata sandi harus memuat huruf besar, simbol."`

Yang **tidak** berubah (sesuai permintaan): akun yang sudah ada tetap memakai kata sandi
lamanya. Aturan ini hanya diperiksa saat pendaftaran, jadi login akun lama tidak terpengaruh
dan tidak ada paksaan ganti sandi. Layar aplikasi juga memeriksa aturan yang sama sebelum
mengirim permintaan, ditambah teks bantuan di bawah kolom sandi.

Diuji di `tests/Feature/PasswordPolicyTest.php` (7 tes): tanpa simbol / huruf besar / huruf
kecil / angka masing-masing ditolak dengan pesan yang tepat, kurang dari 8 karakter ditolak,
kata sandi kuat lolos validasi (berhenti di pemeriksaan OTP), dan akun lama bersandi lemah
tetap bisa masuk.

## 5g. Batas laju (throttle) yang tidak memutus alur sendiri

| Grup | Batas | Isi |
|---|---|---|
| Login | 10 / menit per IP | `/api/login`, `/api/password/reset` |
| Pendaftaran & verifikasi | **30 / menit per IP** | `/api/register`, `/api/auth/google`, `/api/auth/google/complete`, `/api/otp/request`, `/api/otp/verify` |

Dulu grup pendaftaran hanya **5 / menit** dan dipakai bersama lima endpoint. Satu alur
pendaftaran Google normal saja memakai beberapa permintaan:

```
auth/google (422: perlu captcha) -> auth/google (kirim tiket) -> otp/verify -> auth/google/complete
```

Akibatnya pengguna asli bisa kena `429 Too Many Attempts` di tengah alur. Batasnya
dinaikkan ke 30/menit; perlindungan tebak kata sandi tetap di grup login (10/menit), dan
tebakan kode OTP tetap dibatasi 5 percobaan per kode (`OtpController::MAX_ATTEMPTS`).

Pesan 429 juga diganti bahasa Indonesia lewat `bootstrap/app.php`:
`{"message":"Terlalu banyak percobaan. Tunggu 59 detik lalu coba lagi."}` — bukan lagi
"Too Many Attempts." yang membingungkan di aplikasi.

Diuji di `tests/Feature/RateLimitTest.php`: 6 permintaan `auth/google` berturut-turut tidak
kena 429, dan percobaan login ke-11 dibatasi dengan pesan Indonesia.

## 6. Hal yang sudah benar sebelum audit (dipertahankan)

- Password di-hash dengan bcrypt (`Hash::make`), kolom `password` dan `remember_token`
  ada di `$hidden` sehingga tidak pernah ikut JSON.
- IDOR dicegah: `PlanController::pay` memeriksa `$order->user_id !== $user->id`;
  `TrackerController::nutritionDestroy` memakai `$request->user()->nutritionLogs()->find($id)`.
- Rate limit per endpoint: login/reset 10/menit, register/OTP 5/menit, callback OAuth
  20/menit, endpoint ber-token 180/menit.
- Token Google (`id_token`) diverifikasi ke Google, bukan dipercaya dari aplikasi.
- Blade tidak memakai `{!! !!}` (tidak ada hasil grep), jadi tidak ada jalur XSS dari
  input pengguna ke panel admin.
- `.env` tidak ikut Git (hanya `.env.example`).

## 7. Risiko yang diterima (keputusan pemilik proyek)

| Risiko | Alasan diterima | Dampak kalau nanti dipublikasikan |
|---|---|---|
| MySQL memakai `root` tanpa password | Aplikasi hanya untuk demo lokal di laptop sendiri, tidak dibuka ke internet | Wajib diganti ke user khusus + password kuat + `bind-address` sebelum hosting |
| Server memakai `php -S` (satu thread) | Cukup untuk satu pengguna saat sidang | Tidak tahan beban bersamaan; ganti ke Apache/Nginx + php-fpm |
| Tanpa HTTPS di localhost | `adb reverse` hanya lewat kabel USB | Ganti ke tunnel/VPS ber-HTTPS; aplikasi sudah menolak HTTP untuk host non-loopback |

Rincian item ke-3 ada di aplikasi: `ApiConfig.validateBaseUrl()` menolak alamat
`http://` untuk semua host selain `127.0.0.1`, `localhost`, `10.0.2.2`.

## 8. Cara menguji ulang

```bash
cd "backend(laravel)/nutridiet-admin"
php artisan config:clear
php vendor/bin/phpunit --testdox
```

Hasil terakhir: **8 test, 21 assertion, OK** (2 test panel admin + 6 test keamanan API).
