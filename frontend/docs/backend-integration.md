# Menyambungkan Nutridiet (Android) ke database Laravel

Aplikasi sekarang **benar-benar membaca dan menulis ke database MySQL** milik web admin
(`D:/uji kompetensi/backend(laravel)/nutridiet-admin`), bukan lagi data contoh di HP.

## Cara kerja singkat

```
HP (Nutridiet)  →  http://127.0.0.1:8000/api/  →  adb reverse  →  laptop :8000 (Laravel)  →  MySQL nutridiet
```

`adb reverse` membuat port 8000 **di dalam HP** diteruskan ke port 8000 laptop lewat kabel
USB. Jadi HP memakai alamat `127.0.0.1` — tidak perlu tahu IP laptop, tidak perlu Wi-Fi
yang sama, dan tidak ada konfigurasi jaringan.

Pola datanya **offline-first**:

1. Semua yang kamu catat langsung disimpan di HP (SharedPreferences) — tidak pernah hilang.
2. Setelah itu dikirim ke API. Kalau gagal (kabel dicabut, laptop tidur, server mati),
   catatan masuk antrean dan dikirim lagi lewat **Profil → Sinkronkan**.

## Langkah menjalankan

### 1. Nyalakan backend (Laragon + Laravel)

```bash
cd "D:/uji kompetensi/backend(laravel)/nutridiet-admin"
php artisan serve --host=0.0.0.0 --port=8000
```

Cek cepat: `curl http://127.0.0.1:8000/api/ping`
→ `{"status":"ok","app":"Nutridiet API","foods":500,...}`

### 2. Pasang HP lewat USB dan teruskan port

```bash
bash docs/tools/connect-device.sh
```

Atau manual:

```bash
adb reverse tcp:8000 tcp:8000
adb reverse --list          # harus muncul: UsbFfs tcp:8000 tcp:8000
```

### 3. Masuk di aplikasi

Layar login hanya menampilkan pesan bila koneksi gagal:

- Forma tampil normal → HP sudah tersambung ke database
- `Tidak dapat menyambung. Periksa koneksi internet lalu coba lagi.` → jalankan langkah 1 dan 2

Tidak ada istilah teknis (server, database, API) yang ditampilkan ke pengguna.

Akun demo hasil seeder:

| Email | Password |
|---|---|
| `ayu.lestari@gmail.com` | `password123` |
| `budi.santoso@gmail.com` | `password123` |
| `admin@nutridiet.id` | `admin123` (punya akses web admin) |

Token Sanctum disimpan di HP, jadi login berikutnya langsung masuk ke Beranda.

## Endpoint yang dipakai aplikasi

| Fitur di aplikasi | Endpoint | Keterangan |
|---|---|---|
| Status sambungan di layar login, Pengaturan | `GET /api/ping` | publik, mengembalikan jumlah makanan |
| Login | `POST /api/login` | email + password → token Sanctum |
| Kirim kode verifikasi | `POST /api/otp/request` | 6 angka dikirim ke email, berlaku 5 menit |
| Periksa kode | `POST /api/otp/verify` | mengembalikan `otp_token` sekali pakai |
| Atur ulang kata sandi | `POST /api/password/reset` | butuh `otp_token` |
| Daftar akun baru | `POST /api/register` | nama, email, password, goal |
| Katalog di tab Makanan | `GET /api/foods?search=&limit=` | data dari tabel `foods` |
| Menambah makanan | `POST /api/nutrition` | menulis baris baru di `nutrition_logs` |
| Menyimpan aktivitas | `POST /api/activities` | menulis baris baru di `activity_logs` |
| Keluar dari akun | `POST /api/logout` | token dihapus di server |

Semua endpoint terautentikasi memakai header `Authorization: Bearer <token>` dan
`Accept: application/json` (tanpa header terakhir, Laravel membalas halaman HTML login
alih-alih error JSON).

## Edit profil & foto profil (kartu mengapung)

Tombol pensil di kartu Profil membuka **BottomSheetDialog** (`sheet_edit_profile.xml`):
foto profil + tombol "Ganti foto profil", isian **nama pengguna**, **email akun**, dan
**nomor telepon**, lalu Simpan/Batal. Angka program (target kalori, BMR/TDEE) sengaja
tidak ada di sini — semuanya tampil di Beranda dan di layar Metrik Tubuh supaya tidak
berulang.

Layar Profil sekarang bisa mengubah data akun langsung dari aplikasi, dan semuanya
tersimpan di database.

### Endpoint

| Method | Path | Isi | Dipakai untuk |
| --- | --- | --- | --- |
| `GET` | `/api/me` | — | Ambil nama, telepon, dan path foto terbaru saat Profil dibuka |
| `PATCH` | `/api/profile` | `name`, `phone`, `email` (parsial) | Tombol **Edit Profil** |
| `POST` | `/api/profile/avatar` | multipart field `avatar` (≤ 4 MB) | Ketuk foto profil di header |

`POST /api/profile` (lama) tetap dipakai onboarding dan sekarang juga menerima `phone`
serta `rate_kg_per_week` (kolom baru, lihat migrasi
`add_rate_kg_per_week_to_users_table`).

### Cara foto disimpan

- File masuk ke `storage/app/public/avatars/` dengan nama `u<id>-<timestamp>.<ext>`
- Kolom `users.avatar` menyimpan **path relatif** (`avatars/u58-1795842577.png`)
- Aplikasi membentuk URL sendiri: `baseUrl` tanpa `/api` + `/storage/` + path
  (`ApiConfig.storageUrl()`), jadi alamat tetap benar saat backend pindah dari
  `127.0.0.1:8000` ke domain ngrok
- Foto lama otomatis dihapus supaya storage tidak menumpuk file yatim
- Wajib sekali: `php artisan storage:link`

### Catatan: `php_fileinfo` tidak aktif di server ini

Validasi bawaan Laravel (`image`, `mimes:`) dan penulisan lewat `Storage::putFile()`
gagal dengan `Unable to guess the MIME type...` karena ekstensi `fileinfo` mati.
Karena itu `ProfileController::avatar()` memvalidasi sendiri:

1. batas ukuran 4 MB,
2. ciri byte awal file (magic number) JPEG / PNG / WebP,
3. file dipindah manual dengan `UploadedFile::move()` ke `storage/app/public/avatars`.

Kalau nanti `php_fileinfo` dinyalakan (dan `php artisan serve` di-restart), validasi
boleh dikembalikan ke aturan bawaan tanpa mengubah sisi aplikasi.

### Sisi aplikasi

- `NutridietApi.me()`, `updateAccount()`, `uploadAvatar()`
- `ApiConfig.setIdentity()` menyimpan nama/telepon/avatar di prefs; `storageUrl()` membentuk URL foto
- `RemoteImage` mengunduh foto ke cache lalu men-decode-nya (tanpa pustaka gambar)
- Foto dikecilkan ke maksimal 1024 px & JPEG 85% sebelum diunggah (`shrinkImage()`)
- Profil memanggil `/api/me` setiap kali dibuka, jadi nama/foto ikut tersinkron
  setelah pasang ulang atau login di HP lain

## Bukti sudah tersambung

- Tab **Makanan** menampilkan 40 item dari tabel `foods` (Alpukat, Anggur, Apel, …) dengan
  kalori dan makro asli. Menekan `+` menambah baris di `nutrition_logs`.
- Menyimpan aktivitas menambah baris di `activity_logs`.
- Beranda bagian **Makanan Terakhir** dan **Aktivitas → Riwayat** kini menampilkan catatan
  nyata hari itu (sebelumnya kartu contoh seperti "Oatmeal with berries" dan "Lari Pagi").
- **Profil** menampilkan nama, email, dan nomor HP milik akun yang sedang masuk (bukan data contoh).
- Log server mencatat permintaan dari HP:

```bash
grep 'api/ping hit' "D:/uji kompetensi/backend(laravel)/nutridiet-admin/storage/logs/laravel.log"
# local.INFO: api/ping hit {"agent":"Dalvik/2.1.0 (Linux; U; Android 13; 21061110AG ...)"}
```

## Kalau memakai Wi-Fi, bukan kabel

Alamat server bawaan ada di `data/api/ApiConfig.kt` (`DEFAULT_BASE_URL`), bisa diubah ke
`http://192.168.1.10:8000/api/` (IP laptop). Backend harus dijalankan dengan
`--host=0.0.0.0` dan Windows Firewall mengizinkan port 8000.

## Catatan teknis

- Klien API: `app/src/main/java/com/example/nutridietapp/data/api/`
  (`ApiConfig`, `NutridietApi`, `SyncQueue`) — tanpa library tambahan, hanya
  `HttpURLConnection` + `org.json`.
- Cleartext HTTP hanya diizinkan untuk `127.0.0.1`, `localhost`, dan `10.0.2.2`
  (`res/xml/network_security_config.xml`).
- `adb reverse` hilang setiap HP dicabut / adb restart — jalankan skrip lagi.

## Verifikasi email (OTP)

Pendaftaran dan atur ulang kata sandi memakai kode 6 angka yang **dibuat di server**:

1. Aplikasi memanggil `POST /api/otp/request` → server membuat kode acak, menyimpannya
   sebagai hash di tabel `otp_codes` (berlaku 5 menit, maksimal 5 percobaan, sekali pakai),
   lalu mengirim email.
2. Pengguna memasukkan kode di layar **Verifikasi**.
3. `POST /api/otp/verify` memeriksa kode. Kalau benar, server mengeluarkan `otp_token`.
4. `otp_token` dipakai untuk menyelesaikan `POST /api/register` atau `POST /api/password/reset`.

### Pengiriman email OTP

Laravel **harus** memakai SMTP sungguhan. Dengan `MAIL_MAILER=log` kode hanya ditulis ke
`storage/logs/laravel.log`, pengguna menunggu email yang tidak pernah datang, dan aplikasi
tetap berkata "kode dikirim" — bug ini sudah diperbaiki di dua sisi:

- `OtpController::request()` membungkus pengiriman email dengan `try/catch`. Kalau gagal,
  kode OTP yang baru dibuat dihapus dan API mengembalikan **502** dengan pesan
  "Email verifikasi gagal dikirim…" sehingga aplikasi menampilkannya, bukan pura-pura sukses.
- `config/mail.php` memakai `MAIL_TIMEOUT` (bawaan 12 detik) supaya SMTP yang tidak merespons
  tidak menggantung permintaan.

Mengaktifkan Gmail SMTP (satu perintah):

```bash
bash docs/tools/set-smtp.sh alamat@gmail.com "app-password-16-huruf"
```

App password dibuat di <https://myaccount.google.com/apppasswords> (akun Google wajib sudah
mengaktifkan verifikasi 2 langkah). Skrip ini menulis `.env`, mencadangkan `.env` lama,
menjalankan `config:clear`, lalu mengirim email percobaan.

Nilai `.env` yang dipakai:

```env
MAIL_MAILER=smtp
MAIL_SCHEME=null
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_ENCRYPTION=tls
MAIL_FROM_ADDRESS=alamat@gmail.com
MAIL_FROM_NAME="Nutridiet"
MAIL_TIMEOUT=12
```

> `MAIL_SCHEME` harus `null` untuk port 587. Nilai `tls` ditolak Laravel
> ("The tls scheme is not supported").

Untuk menguji tanpa kredensial asli, jalankan sink SMTP lokal lalu arahkan
`MAIL_HOST=127.0.0.1` / `MAIL_PORT=2525`:

```bash
python docs/tools/smtp-sink.py 2525      # isi pesan tercetak + docs/tools/_smtp_inbox.txt
```

### Keluar akun

Tombol **Keluar dari Akun** (di Pengaturan maupun Profil) memanggil `POST /api/logout`,
sehingga token di server ikut dihapus — bukan hanya dihapus dari HP. Setelah itu aplikasi
kembali ke layar Masuk.

## Catatan tampilan

Aset visual memakai **Material Symbols** (Apache 2.0) yang ditulis sebagai vector drawable
lokal, bukan menyalin dari Mobbin/UI8 karena katalog mereka berlisensi berbayar. Pola
tata letaknya mengikuti Material Design 3: kartu bergaris tipis, radius 20–24dp, chip
dengan ikon, dan warna permukaan bertingkat.

## Katalog makanan besar (±2.000 item)

Awalnya tabel `foods` berisi 500 item dari `FoodSeeder`. Sekarang ditambah **1.500 item
baru** dari dataset terbuka berisi makanan, minuman, jajanan pasar, bumbu, dan masakan
internasional lengkap dengan gizi per 100 g.

| Berkas | Isi |
|---|---|
| `database/data/foods_bulk.csv` | 1.564 baris data mentah: `nama\|kalori\|protein\|karbo\|lemak\|serat\|sajian\|deskripsi` |
| `database/seeders/FoodBulkSeeder.php` | Membaca CSV, menebak kategori, menyisipkan 1.500 item (nama yang sudah ada dilewati) |
| `app/Support/FoodClassifier.php` | Aturan penebak kategori |
| `app/Console/Commands/ReclassifyBulkFoods.php` | `php artisan foods:reclassify` untuk menghitung ulang kategori |

### Kategori ditebak otomatis

CSV sengaja **tidak** memuat kolom kategori. `FoodClassifier` menentukan kategori dalam
tiga tahap:

1. **Awalan nama** – "Es Campur" → minuman, "Kue Cucur" → camilan, "Nasi Goreng Sayur" →
   makanan pokok. Ini mencegah "Risoles"/"Kentang Wedges" ikut jadi minuman hanya karena
   berakhiran "es ".
2. **Kata kunci di dalam nama** – "gulai", "sate", "bayam", "sushi", "kimchi", dst.
3. **Cadangan gizi** – kalau nama tidak dikenali: protein tinggi → lauk, karbo tinggi →
   makanan pokok, kalori rendah → sayur, sisanya camilan.

Hasil saat ini (2.000 item): camilan 372, lauk pauk 334, minuman 253, makanan pokok 186,
sayur 154, junkfood 117, buah 116, bumbu & saus 86, western 55, japanese 51, chinese 29,
korean 24, dan 223 item fast food per brand.

### Perintah

```bash
# tambah/isi ulang katalog sampai 1.500 item (aman dijalankan berkali-kali)
php artisan db:seed --class=FoodBulkSeeder

# lihat perubahan kategori tanpa menyimpan
php artisan foods:reclassify --dry-run

# simpan hasil hitung ulang (hanya baris dari CSV; kategori brand tidak disentuh)
php artisan foods:reclassify
```

Catatan: kalori/gizi adalah nilai rujukan umum (TKPI/USDA-style) per 100 g atau per sajian,
bukan hasil uji laboratorium.

## Tiga cara menyambung HP ke backend

Alamat server sekarang **bisa diganti dari dalam aplikasi** (Profil → SERVER & KONEKSI →
Alamat Server). Tidak perlu build ulang untuk pindah jaringan.

| Cara | Alamat yang dipakai | Butuh |
|---|---|---|
| Kabel USB (`adb reverse`) | `http://127.0.0.1:8000/api/` | kabel + `bash docs/tools/connect-device.sh` |
| Wi-Fi satu jaringan | `http://192.168.x.x:8000/api/` | `php artisan serve --host=0.0.0.0 --port=8000` |
| Tunnel HTTPS | `https://xxxx.trycloudflare.com/api/` | `bash docs/tools/tunnel.sh` |

Menekan baris tersebut membuka dialog berisi kolom alamat + tombol **Uji & Simpan**:
aplikasi memanggil `GET /api/ping` ke alamat itu dulu, jadi salah ketik atau server mati
langsung terlihat sebelum alamat disimpan.

### Kenapa tunnel berguna di proyek ini

- `adb reverse` mati setiap kabel dicabut / adb restart — penyebab paling sering muncul
  pesan "Tidak dapat menyambung".
- IP LAN berubah saat pindah Wi-Fi dan sering diblokir jaringan kampus/kantor.
- Tunnel memberi **HTTPS**, jadi `network_security_config.xml` di build release tetap
  ketat (hanya loopback yang boleh HTTP). Build `debug` sendiri mengizinkan HTTP ke
  IP LAN lewat `app/src/debug/res/xml/network_security_config.xml`.

### Pengamanan saat API terbuka ke internet

`routes/api.php` sekarang membatasi laju permintaan: login & reset sandi 10×/menit,
register & OTP 5×/menit, endpoint bertoken 180×/menit. Tanpa ini, URL tunnel publik bisa
dipakai menebak sandi atau membanjiri pengiriman email OTP.

Tunnel tetap bersifat sementara: URL `trycloudflare.com` berubah setiap dijalankan, dan
tidak boleh dipakai untuk data produksi.

## Satu perintah untuk demo (paling praktis)

```bash
cd "D:/uji kompetensi/Frontend(Android)"
bash docs/tools/serve.sh          # otomatis pilih ngrok lalu cloudflared
bash docs/tools/serve.sh ngrok    # paksa ngrok
bash docs/tools/serve.sh cloudflared
```

Skrip itu melakukan empat hal:

1. menyalakan `php artisan serve` kalau port 8000 belum hidup,
2. menyalakan tunnel dan menangkap URL publiknya (`https://xxxx.ngrok-free.dev`),
3. **menulis URL itu langsung ke pengaturan "Alamat Server" di HP** lewat
   `adb shell run-as` (hanya bisa untuk build debug) — jadi tidak perlu tempel manual
   setiap tunnel restart,
4. menguji `GET /api/ping` dari sisi HP dan membuka aplikasinya.

Kalau HP tidak terpasang, langkah 3 dilewati dan URL hanya dicetak untuk ditempel manual.

### Akun ngrok ini sudah mendapat alamat stabil

Diuji dengan mematikan lalu menyalakan ulang tunnel: URL tetap

```
https://eccentric-majestic-payable.ngrok-free.dev/api/
```

Jadi aplikasi yang sudah diarahkan ke alamat itu akan terus jalan tanpa perlu diubah.
Kalau suatu saat alamatnya berubah, pakai domain statis eksplisit:

```bash
STATIC_DOMAIN=abc.ngrok-free.app bash docs/tools/serve.sh
```

Catatan: `ngrok` versi winget (3.3.1) terlalu tua untuk akun ini; jalankan
`ngrok update` sekali supaya naik ke versi 3.30+.

## Email pengirim OTP (Gmail SMTP)

Pengirim: **nutridiet.official@gmail.com**. Kode OTP 6 digit dikirim lewat
`App\Mail\OtpMail` dari `OtpController` (`POST /api/otp/request`).

### Kenapa sebelumnya selalu gagal

`.env` berisi `MAIL_USERNAME=null` (teks "null", bukan kosong) dan `MAIL_PASSWORD`
kosong, sementara `MAIL_FROM_ADDRESS=noreply@nutridiet.id` — alamat yang bukan milik akun
Gmail yang dipakai login. Gmail menolak dua-duanya:

| Masalah | Gejala |
|---|---|
| Tanpa username + App Password | `535-5.7.8 Username and Password not accepted` |
| `From` bukan alamat akun/alias terverifikasi | `550` / `553` dari server |

Yang sudah diperbaiki di `.env`: `MAIL_USERNAME`, `MAIL_FROM_ADDRESS`, `MAIL_FROM_NAME`
menjadi `nutridiet.official@gmail.com` / "Nutridiet Official", `MAIL_SCHEME=smtp`,
`MAIL_PORT=587`, `MAIL_TIMEOUT=20`, dan `APP_DEBUG=false` supaya API publik lewat tunnel
tidak membocorkan stack trace.

### App Password (sudah dipasang)

Gmail menolak kata sandi akun biasa untuk SMTP. Buat **App Password 16 huruf**:

1. Aktifkan verifikasi 2 langkah di akun `nutridiet.official@gmail.com`.
2. Buka <https://myaccount.google.com/apppasswords> → buat sandi aplikasi baru.
3. Simpan dan uji sekaligus (sandi diketik di terminal sendiri, tidak ditampilkan):

```bash
cd "D:/uji kompetensi/backend(laravel)/nutridiet-admin"
bash docs/tools/set-mail.sh
```

Skrip itu menulis `MAIL_PASSWORD` ke `.env` (membackup ke `.env.bak-*` yang sudah
di-gitignore), membersihkan cache config, lalu mengirim email percobaan ke alamat pengirim.

Status: App Password sudah terpasang dan `php artisan mail:test` mengembalikan
`Berhasil dikirim`. Sandi akun Google biasa **tidak bisa** dipakai (Gmail menjawab
`535-5.7.8 BadCredentials`), jadi jangan tergoda mengisinya dengan sandi akun.

Template email: `resources/views/emails/otp.blade.php` (HTML) + `otp-text.blade.php`
(versi teks biasa). Versi teks disertakan karena email HTML-saja lebih mudah masuk Spam.

### Memeriksa kapan saja

```bash
php artisan mail:test alamat@tujuan.com   # ringkasan SMTP + terjemahan error Gmail
grep "local.ERROR" storage/logs/laravel.log | tail -3   # error asli dari server
```

### Alur OTP sudah diuji tanpa Gmail

Dengan SMTP sink lokal (`docs/tools/smtp-sink.py`) alur ini terbukti berjalan:
`POST /api/otp/request` → email berisi kode tampil di inbox sink → `POST /api/otp/verify`
mengembalikan `otp_token` → kode salah dijawab `422`. Jadi satu-satunya yang kurang
memang hanya kredensial SMTP.

## Onboarding + program diet/latihan otomatis

Pengguna baru (setelah OTP terverifikasi) langsung masuk wizard **Buat Program Saya**
3 langkah, bukan langsung ke beranda. Data yang dikumpulkan:

| Langkah | Data |
|---|---|
| 1 | Nama panggilan, umur, jenis kelamin |
| 2 | Tinggi, berat sekarang, berat target, tujuan (turun/jaga/naik), laju perubahan |
| 3 | Hari olahraga/minggu, menit per sesi, profesi, pola makan, jumlah makan/hari, jam tidur |

Hasilnya dibuka di layar **Program Saya**: target kalori, makro, air & langkah, jadwal
makan (jam + kalori + protein per waktu makan), jadwal latihan 7 hari, dan catatan
analisis personal.

### Cara angkanya dihitung (`ProgramPlanner.kt` + `App\Support\NutritionPlanner`)

| Bagian | Rumus |
|---|---|
| BMR | Mifflin-St Jeor (1990) |
| NEAT | faktor profesi 1,25 (banyak duduk) - 1,70 (pekerja fisik) |
| EAT | hari x menit x 6,5 kcal/menit, dirata-ratakan per hari |
| TDEE | NEAT + EAT |
| Target kalori | TDEE + delta tujuan, dengan pagar: defisit maks 25%, surplus maks 20%, minimal 1.200 (wanita) / 1.500 (pria) |
| Laju | maksimal 1% berat badan per minggu |
| Protein | 1,8 g/kg (defisit) - 2,2 g/kg (pola tinggi protein), dibatasi 35% kalori |
| Lemak | 25-33% kalori menurut pola makan |
| Air | 35 ml/kg + 300 ml bila olahraga >= 3 hari |
| Jadwal makan | 3/4/5 waktu makan dengan pembagian 30/40/30, 25/35/15/25, 20/10/30/15/25 |
| Jadwal latihan | template per tujuan; hari yang melebihi jumlah hari olahraga otomatis jadi recovery |

Dua implementasi (Kotlin & PHP) sengaja dibuat identik supaya angka di HP (offline) dan di
database tidak berbeda. Angka yang ditampilkan tetap bisa ditelusuri: layar selalu
menuliskan BMR, TDEE, dan BMI yang dipakai.

### API

```
POST /api/profile   (Bearer token)  -> simpan onboarding + hitung program
GET  /api/profile/plan              -> program tersimpan
```

Kolom baru di `users`: `age, gender, profession, exercise_days, exercise_minutes,
diet_preference, meals_per_day, sleep_hours, protein_target, carbs_target, fat_target,
step_target, program_plan (JSON), onboarded_at`.

Alur di aplikasi: `OtpActivity` -> `OnboardingActivity` -> `ProgramPlanActivity`.
Profil lama yang belum mengisi akan ditawari sekali saat membuka beranda, dan bisa
dibuka kapan saja lewat **Profil -> Program & Jadwal**.

## Sistem air: 3 sesi sehari (bukan tambah per gelas)

Sebelumnya beranda punya tombol **+250 ml** yang menambah air tiap kali ditekan. Akibatnya
jumlah minum bergantung pada seberapa sering pengguna ingat menekan tombol, dan sering
berakhir kurang dari target. Sekarang target air **dibagi menjadi 3 sesi tetap**:

| Sesi | Jam | Porsi |
|---|---|---|
| Pagi | 07.00 | ± 1/3 target |
| Siang | 13.00 | ± 1/3 target |
| Malam | 19.00 | sisanya |

- Total porsi **selalu sama dengan target harian**. Dua sesi pertama dibulatkan ke 50 ml
  terdekat, sesi ketiga mengambil sisa (mis. target 2.400 -> 800/800/800; 3.200 -> 1.050/1.050/1.100).
- Mengetuk tombol sesi menandai sesi selesai (lalu menambahkan porsi sesi itu), mengetuk
  lagi membatalkannya — jadi salah tekan bisa dibetulkan, dan angkanya tetap kelipatan porsi.
- Penyimpanan: `LogRepository.setWaterSession(dayKey, index, done, amounts)` menyimpan
  daftar sesi (`water_sessions_<tanggal>`) dan total ml (`water_<tanggal>`), sehingga
  beranda, riwayat, dan pengingat membaca angka yang sama.
- Kartu hidrasi menampilkan `0 dari 3 sesi · ± 800 ml per sesi`; sesi yang sudah dicentang
  berubah menjadi `✓ 07.00`.

### Notifikasi pengingat 3x sehari

`reminders/Reminders.kt` menjadwalkan **tiga alarm harian** (07.00, 13.00, 19.00) dengan
`PendingIntent` terpisah (`REMIND_WATER_0..2`). Isi notifikasi menyesuaikan sesi:

```
Sesi minum Siang · 13.00
Minum 800 ml (3 gelas). Sudah 1/3 sesi, total 900 ml.
```

Kalau sesi itu sudah dicentang: "Sesi Siang sudah selesai — 1.700/2.400 ml hari ini."
Pengingat dinyalakan sekali secara otomatis saat onboarding selesai atau saat beranda
pertama kali dibuka **bila izin notifikasi sudah diberikan**; kalau belum, aplikasi tidak
memaksa dan pengguna bisa menyalakannya di Profil (switch akan meminta izin).

## Sumber dan mutu data gizi

Data gizi adalah inti aplikasi ini, jadi asal angkanya harus jelas.

### Acuan resmi: TKPI 2017 (Kemenkes RI)
`database/data/tkpi_reference.csv` berisi 1.346 baris Tabel Komposisi Pangan Indonesia
2017 (energi, protein, karbohidrat, lemak per 100 g). Berkas ini adalah rujukan, bukan
data yang langsung tampil.

```bash
php artisan foods:sync-tkpi --dry-run   # lihat perubahan
php artisan foods:sync-tkpi             # terapkan
```

Yang dilakukan perintah itu pada setiap makanan:

1. Kalau namanya **persis** ada di TKPI -> nilai ditimpa dengan nilai resmi, porsi saji
   diseragamkan ke 100 g, keterangan menjadi "`<nama TKPI>` per 100 g (TKPI 2017)".
2. Kalau tidak persis, dipakai **daftar alias yang diperiksa manual** (mis. "Nasi Putih"
   -> "Nasi", "Telur Rebus" -> "Telur Ayam", "Bawang Daun" -> "Daun bawang").
3. Tambahan kata hanya untuk "masakan"/"masak" ("Rawon" -> "Rawon masakan"), karena
   kata itu tidak mengubah jenis makanan.
4. **Tidak ada pencocokan "mirip" otomatis.** Ini disengaja: pencocokan mirip membuat
   "Ayam Rebus" mengambil nilai "Bayam Rebus", "Kelapa Muda" mengambil "Air Kelapa Muda",
   dan "Bihun Rebus" mengambil "Bihun" kering. Semua contoh itu nyata terjadi saat uji.
5. Entri TKPI yang diukur dalam keadaan lain dilewati lewat `SKIP_REFERENCE`
   ("Mie Goreng" 468 kkal/100 g = mie kering, bukan mie matang).
6. Makanan yang tidak punya padanan diberi `source = estimasi`; yang bersumber resmi
   `source = tkpi`.

**Rujukan diperiksa dulu sebelum dipakai.** Dataset TKPI pihak ketiga yang dipakai
ternyata mengandung kolom yang tertukar pada sebagian baris: "Bubur" tercatat lemak
60 g/100 g, "Pepaya segar" lemak 12 g, "Pisang Goreng" karbohidrat 6,3 g. Karena itu
`foods:sync-tkpi` hanya menerima baris rujukan yang lolos uji energi
(`4P + 4K + 9L` berselisih ≤ 20% dari kalori tercatat, dan tiap zat gizi 0-100 g).
Hasil saring: **1.281 dari 1.346 baris dipakai, 65 baris dibuang**.

Hasil akhir: **174 baris bersumber TKPI**, 1.777 baris perkiraan (mayoritas makanan
internasional/cepat saji yang tidak ada di TKPI).

Sesudah penyelarasan, seluruh katalog diuji ulang: dari 1.951 makanan, **8 baris** yang
energinya masih menyimpang dan semuanya dapat dijelaskan — 7 bumbu kering (serat tinggi,
sehingga rumus 4-4-9 melebih-lebihkan) dan "Sayur Daun Ubi" yang sudah dikoreksi.

### Keterangan sumber di aplikasi
Kolom `foods.source` dikirim API dan ditampilkan di lembar detail makanan:

```
Porsi saji 100 g · nilai resmi TKPI 2017 (Kemenkes)
Porsi saji 250 g · nilai perkiraan
```

Jadi pengguna (dan penguji) selalu tahu mana angka resmi dan mana perkiraan.

### Katalog bersih
```bash
php artisan foods:dedupe --dry-run
php artisan foods:dedupe
```
- Nama ganda antarmerek diberi merek: "Cheeseburger" menjadi "Cheeseburger McDonald's",
  "Cheeseburger Burger King", dan seterusnya, karena kalorinya berbeda.
- Baris yang benar-benar kembar dihapus, menyisakan satu.
- Kondisi akhir: 1.951 makanan, **0 nama ganda**.

## Daftar makanan: nilai gizi muncul setelah diketuk

Sebelumnya baris daftar makanan langsung menampilkan protein/karbohidrat/lemak dan satu
ketukan langsung mencatat makanan ke catatan harian. Dua hal itu berubah:

- **Baris daftar hanya berisi nama makanan** dan tanda panah. Tidak ada kalori atau angka
  gizi lain sebelum diketuk, jadi daftar lebih ringkas dan tidak "membocorkan" angka.
- **Ketuk baris = membuka kartu detail** (bottom sheet) yang memuat kalori per saji,
  protein/karbohidrat/lemak, porsi saji + sumber data, dan porsi kontribusinya terhadap
  target harian.
- Di dalam kartu ada dua pilihan: **"Tambahkan ke Catatan"** dan **"Batal"**. Mencatat
  makanan hanya terjadi kalau pengguna menekan tombol tambah, sehingga salah pencet tidak
  lagi menambah kalori.
- Setelah ditambahkan, muncul snackbar `"<nama> ditambahkan · <n> kcal"` dengan tombol
  **"Batalkan"** (undo satu ketuk). Snackbar diangkat ke atas bilah navigasi lewat
  `setAnchorView(bottomNavigation)` — tanpa itu tombol "Batalkan" tertutup nav bar dan
  ketukannya justru berpindah tab (bug ini ditemukan saat pengujian).

## Identitas merek di kepala layar: satu ukuran

Sebelumnya ukuran logo berbeda antar tab: Beranda 28dp dengan judul 20sp, sedangkan
Aktivitas/Profil/Nutrisi 24dp dengan judul 18sp, plus jarak ke tepi kiri 24dp vs 16dp
dan tinggi header 56dp vs `?attr/actionBarSize`. Akibatnya logo tampak "berubah" saat
berpindah tab.

Sekarang semua memakai `res/values/dimens.xml`:

```xml
<dimen name="brand_logo_size">28dp</dimen>
<dimen name="brand_title_size">20sp</dimen>
<dimen name="brand_gap">10dp</dimen>
```

- Logo 28dp, judul 20sp, jarak logo-judul 10dp, tepi kiri 16dp, tinggi header
  `?attr/actionBarSize` di keempat layar.
- Diukur dengan `uiautomator` pada emulator (kerapatan 420 dpi): ketiga tab memberi
  hasil identik — logo **74x74 px (=28dp) di x=42 px**, judul tinggi 209 px (=20sp)
  di x=142 px.

## Bug yang ketemu saat pengujian: Riwayat crash

`LogRepository.loggedDayKeys()` memindai semua kunci berawalan `water_` lalu membacanya
dengan `getInt()`. Kunci baru `water_sessions_<tanggal>` bertipe String, sehingga
muncul `ClassCastException` dan layar **Riwayat & Progres** gagal dibuka.

Perbaikan: kunci `water_sessions_*` dikecualikan dan hanya nilai bertipe Int yang dibaca.
Setelah perbaikan, layar Riwayat terbuka normal ("Program berjalan · 4 hari", tanpa crash).

## Rotasi layar

Semua activity **tidak lagi** dipaku ke portrait (`android:screenOrientation` dihapus dari
`AndroidManifest.xml`, 14 tempat). Aplikasi sekarang mengikuti sensor HP: kalau pengguna
mematikan "auto-rotate", tetap portrait; kalau menyalakannya, layar ikut berputar.
Layout memakai ScrollView, jadi di landscape isinya tetap bisa digulir.

## Privasi & Keamanan (OTP wajib)

Data akun yang rahasia **tidak** diubah dari kartu Edit Profil. Pindahannya di
**Profil → Privasi & Keamanan** (`PrivacyActivity`):

| Data | Endpoint | Wajib OTP |
|---|---|---|
| Nama pengguna | `PATCH /api/profile/private` | ya |
| Nomor telepon | sama | ya |
| Email akun | sama | ya (unik antar pengguna) |
| Umur / jenis kelamin | sama | ya |
| Kata sandi (min. 8) | sama | ya |

Alur di aplikasi (satu kartu dua tahap, `sheet_privacy_edit.xml`):

1. `POST /api/profile/otp` — server membuat 6 angka, menyimpannya sebagai hash, dan
   mengirim email ke **email akun yang sedang masuk** (bukan email yang diketik user).
   Balasannya hanya email tersamar, mis. `a**********i@gmail.com`.
2. `POST /api/otp/verify` dengan `purpose=profile` — kode benar → `otp_token` sekali pakai.
3. `PATCH /api/profile/private` dengan `otp_token` + satu field — server memeriksa token,
   menyimpan, lalu menghanguskan token itu.

Aturan server: kode berlaku **5 menit**, maksimal 5 percobaan, token hangus setelah dipakai.
Tanpa email akun, pemegang HP tidak bisa mengganti nomor telepon, email, atau kata sandi.

Catatan pengembangan: di `APP_ENV=local` kode OTP ikut ditulis ke `storage/logs/laravel.log`
baris `OTP profil untuk ...` supaya bisa diuji tanpa membuka kotak email. Di produksi
(`APP_ENV=production`) baris itu tidak muncul.

## Profil yang lebih ringkas

Baris yang duplikat dengan Beranda dihapus dari layar Profil (target makro, program &
jadwal, edit data tubuh, bahasa ganda, pusat bantuan), dan bagian teknis (alamat server,
ekspor/riwayat/hapus data, versi aplikasi) dilipat di balik tombol **Lanjutan**
(`advancedSection`, `aboutSection`).

## Satuan & jumlah makanan (pencatatan yang bisa diaudit)

Dulu `nutrition_logs` hanya menyimpan nama makanan + total kalori, jadi tidak ada bukti
berapa gram yang dimakan. Sekarang setiap entri menyimpan jumlah, satuan, dan gram.

### Tabel

| Tempat | Isi |
|---|---|
| `foods.basis_grams` | angka gizi pada baris itu berlaku untuk berapa gram (diisi dari `serving_size_ml`) |
| `foods.is_packaged` | produk pabrik: porsi & gizi tercantum di kemasan |
| `foods.package_label` | teks porsi kemasan, mis. `1 bungkus (30 g)` |
| `food_units` | satuan per makanan: `label`, `grams`, `kind` (massa/rumah/sajian), `is_estimate`, `is_default` |
| `nutrition_logs` | `food_id`, `quantity`, `unit_label`, `grams`, `unit_kind`, `basis_grams` |

### Aturan satuan (tidak mengarang angka)

- **Massa** selalu ada dan pasti: gram (1 g), ons (100 g), kg (1000 g). Minuman juga
  mendapat `ml` (1 ml ≈ 1 g).
- **Takaran rumah tangga** diberi `is_estimate = true` dan ditampilkan dengan tanda "≈":
  centong 100 g, piring 200 g (makanan pokok), mangkuk 100 g (sayur), potong 50 g
  (lauk), potong 30 g (camilan), sdm 15 g, sdt 5 g, gelas 240 g.
- **Buah** memakai berat rata-rata bagian yang bisa dimakan (apel 182 g, pisang 118 g,
  jeruk 131 g, mangga 200 g, alpukat 150 g, ...); buah yang tidak dikenali memakai
  potong 100 g.
- **Produk kemasan** memakai berat sajian dari baris `foods` itu sendiri, sehingga
  pengguna hanya memilih berapa bungkus/sachet/botol.

Pengisian: `php artisan foods:sync-units` (idempoten, 9.334 satuan untuk 1.951 makanan).

### API

- `GET /api/foods/{id}` → detail + `units[]` (id, label, grams, is_estimate, is_default).
- `POST /api/nutrition` dengan `food_id` + `quantity` + `unit` (atau `unit_id`):
  server menghitung `grams = quantity × unit.grams`, lalu
  `kalori = kalori_per_basis × grams / basis_grams`. Angka dari aplikasi tidak dipercaya
  mentah-mentah. Satuan yang tidak dikenal ditolak `422`.
- Tanpa `food_id`, jalur catatan bebas (`food_name` + `calories`) tetap ada untuk air
  dan entri lama.

### Aplikasi

`FoodDetailSheet` meminta daftar satuan ke server lalu menampilkan: stepper jumlah,
chip satuan (yang `is_estimate` diberi awalan "≈"), dan baris pratinjau
`1,5 piring = 300 g · 540 kcal`. Satuan bawaan dipilih yang paling wajar (porsi/kemasan →
takaran rumah tangga → gram), dan jumlah otomatis menyesuaikan saat satuan berganti.
Untuk produk kemasan pemilih satuan diganti keterangan `Produk kemasan · 1 bungkus (30 g)`.

## Produk kemasan: nomor BPOM/SNI & isi kemasan

### Panel admin (`/admin/foods`)

Form tambah/edit makanan punya bagian **"Produk kemasan (pabrik)"**:
`basis_grams`, `package_label`, `jenis izin edar` (BPOM MD/ML, SNI, halal, lainnya),
`nomor izin`, dan centang `is_packaged`. Daftar makanan menampilkan badge **Kemasan**,
porsi, nomor izin, atau penanda kuning "nomor izin belum ada"; filternya ada dua:
**Produk kemasan / bukan** dan **Belum ada nomor izin**.

### Impor data (tidak ada angka karangan)

| Perintah | Sumber | Isi |
|---|---|---|
| `foods:import-packaged` | halaman produk publik (eresep.com) + label Open Food Facts | nama, kategori, kalori/protein/karbo/lemak per sajian, takaran saji, nomor BPOM |
| `foods:sync-units` | aturan satuan | gram/ons/kg, takaran rumah tangga, satuan kemasan |

Setiap baris impor menyimpan **URL sumber** di kolom `description`, jadi angka bisa dicek
ulang. Baris tanpa takaran saji atau tanpa kalori dilewati, bukan diisi angka tebakan.

Hasil impor saat ini: **83 produk kemasan**, **44 di antaranya bernomor BPOM asli**
(mie instan, minuman, bumbu kemasan, biskuit, susu, kopi sachet). Gizi diskalakan ke basis
gram bulat supaya `kalori / basis_grams` tetap konsisten.

### Aplikasi

Kartu detail produk kemasan menampilkan `Produk kemasan · 1 bungkus (139 g) · BPOM RI MD …`
dan menyembunyikan pemilih satuan (pengguna hanya memilih jumlah kemasan). Logika teksnya
di `PackageBadge` + `PackageBadgeTest` (4 tes) supaya nomor tidak tampil dua kali.

### Verifikasi nomor izin ke BPOM (sumber resmi)

Nomor izin tidak dipercaya begitu saja dari transkripsi label. `scripts/verify_bpom.py`
mencocokkannya ke endpoint resmi cekbpom.pom.go.id (`POST /produk-dt/all`, 681.170 produk
terdaftar), lalu `php artisan foods:apply-bpom` menyimpannya:

| Kolom baru | Isi |
|---|---|
| `package_verified_at` | kapan nomor cocok dengan database BPOM |
| `package_registrar` | nama pendaftar menurut BPOM, mis. `PT BAMBOE INDONESIA` |
| `package_valid_until` | masa berlaku izin edar di BPOM |

Aturan: **hanya nomor yang sama persis** yang diterapkan. Hasil pencocokan berbasis
kemiripan nama sengaja ditolak — pencocokan itu pernah mengambil produk lain
("Indomie Rasa Kari Ayam" -> "Es Krim Rasa Mi Kari"), dan nomor salah lebih buruk
daripada nomor kosong.

Status sekarang: **83 produk kemasan**, 12 di antaranya bernomor terverifikasi BPOM,
32 bernomor dari label tapi belum terverifikasi, 39 belum bernomor. Admin menampilkan
badge "✓ cocok database BPOM" atau "belum dicek ke BPOM" dan menyediakan filter
**Belum ada nomor izin** untuk melengkapi sisanya.

Catatan: BPOM tidak menerbitkan informasi nilai gizi; kalori/makro tetap dari label
kemasan (URL sumber di kolom `description`).

## Pola makan, tanda pilih, foto bawaan, dan bahasa

- **Tanda pilih registrasi**: dulu ikon "terpilih" dan "belum" sama-sama `ic_check`, jadi
  kartu tujuan/centang syarat tidak bisa dibedakan. Sekarang memakai
  `ic_radio_checked` (lingkaran penuh + centang) dan `ic_radio_unchecked` (lingkaran kosong).
  Chip pilihan di onboarding juga dibuat hijau penuh + huruf tebal saat terpilih.
- **Pola makan**: `DietPreference` bertambah dari 4 menjadi 8 pilihan — termasuk
  **Tidak seimbang** (sering gorengan/cepat saji, jarang sayur), Banyak sayur & serat,
  Vegan, dan Campur/belum tahu. Tiap pilihan punya judul **dan** penjelasan singkat
  (`hint`) di dialog pemilih; `ProgramPlanner` menyesuaikan protein/lemak dan tipsnya.
- **Foto profil bawaan**: pengguna baru tanpa foto otomatis memakai `ic_profile_avatar`
  (lingkaran + siluet). `ApiConfig.saveSession`/`clearSession` menghapus `avatar` lama
  supaya akun baru tidak mewarisi foto akun sebelumnya, dan `GET /api/me` dengan avatar
  kosong mengembalikan tampilan ke foto bawaan.
- **Bahasa**: `AppLanguage` berisi 12 bahasa (Indonesia, Inggris, Jepang, Arab, Mandarin,
  Rusia, Thailand, Vietnam, Korea, Spanyol, Hindi, Melayu), dipilih di
  **Profil → Tampilan → Bahasa aplikasi**. Penerapan lewat
  `AppCompatDelegate.setApplicationLocales` (tersimpan otomatis), diterapkan saat aplikasi
  start (`NutridietApplication`). Terjemahan yang sudah tersedia: navigasi bawah, judul
  layar Profil/Privasi, dan tombol Simpan/Batal; teks lain kembali ke bahasa Indonesia
  sampai file `values-<kode>/strings.xml` dilengkapi.

### Perbaikan setelah uji coba pengguna

| Keluhan | Perbaikan |
|---|---|
| Centang registrasi tidak bisa dibedakan | Ikon "terpilih" dan "belum" dulu **sama** (`ic_check`). Sekarang `ic_radio_checked` (hijau penuh + centang) vs `ic_radio_unchecked` (lingkaran kosong), ikon `termsCheck` dilepas tint-nya, dan pilihan awal langsung ditandai. Chip di onboarding juga hijau penuh + huruf tebal saat aktif. |
| Pola makan kurang jelas / tidak ada "tidak seimbang" | `DietPreference` naik dari 4 ke 8 pilihan dengan `hint` penjelasan; dialog pemilih menampilkan judul + penjelasan. Backend `POST /api/profile` ikut menerima nilai baru (`tidak_seimbang`, `tinggi_serat`, `vegan`, `bebas`) — sebelumnya 422 sehingga **seluruh** data onboarding gagal tersimpan. |
| Foto profil tidak default untuk pengguna baru | `ic_profile_avatar` dibuat lingkaran + siluet; `saveSession`/`clearSession` membuang `avatar` lama; `GET /api/me` dengan avatar kosong mengembalikan tampilan ke foto bawaan; nilai teks `"null"` dari org.json diperlakukan sebagai kosong (dulu tampil tulisan "null" di kartu profil). |
| Belum ada pilihan bahasa | `AppLanguage` 12 bahasa (Indonesia, Inggris, Jepang, Arab, Mandarin, Rusia, Thailand, Vietnam, Korea, Spanyol, Hindi, Melayu) di **Profil → Tampilan → Bahasa aplikasi**. Diterapkan lewat `BaseActivity.attachBaseContext` → `LanguageStore.wrap`, jadi langsung benar tanpa menunggu layar dibuat ulang. Resource: `values-en`, `values-ja`, `values-ar`, `values-zh-rCN`, `values-ru`, `values-th`, `values-vi`, `values-ko`, `values-es`, `values-hi`, `values-ms` untuk navigasi bawah, judul Profil/Privasi, dan tombol Simpan/Batal. Teks lain masih Indonesia sampai file terjemahannya dilengkapi. |

## Data per akun & login satu ketuk

### Kenapa data akun lama masih tampil

Catatan (makanan, aktivitas, berat, profil) disimpan di HP, bukan di akun. Saat logout lalu
masuk dengan email lain, isi HP tidak dibersihkan sehingga angka akun lama ikut tampil.

Perbaikan (`data/AccountData.kt`):

1. **Login** → `clearLocal()` menghapus `profile_json`, `foods_json`, `activities_json`,
   `weights_json`; lalu `hydrate()` mengambil milik akun ini:
   `GET /api/me` (profil, tinggi/berat, tujuan, pola makan) dan riwayat
   `GET /api/nutrition` + `GET /api/activities` → disimpan lokal.
2. **Logout** → `clearLocal()` juga dijalankan, jadi akun berikutnya mulai dari nol.
3. **Login menunggu unduhan selesai** sebelum pindah layar, supaya nama & angka sudah benar
   pada render pertama.
4. **Splash**: kalau token masih tersimpan, langsung ke Beranda (tanpa mengisi email/sandi)
   sambil menyegarkan data di latar belakang.
5. Akun baru (belum onboarding) langsung dibawa ke layar isi data.

Diuji: akun A punya catatan 720 kcal → logout → masuk akun B: Beranda B kosong (1.703 kcal
default), tanpa jejak data A.

### Login Google

Lihat `docs/google-login.md`. Ringkasnya: `POST /api/auth/google` memverifikasi ID token ke
Google (bukan dipercaya dari aplikasi), membuat/menemukan user lewat `google_id`/email, lalu
mengembalikan token Sanctum. Kolom baru: `users.google_id`, `users.auth_provider`.
Tombol di aplikasi hanya muncul kalau `GOOGLE_WEB_CLIENT_ID` sudah diisi.

## Riwayat berat badan ikut akun

**Masalah:** timbangan hanya disimpan di HP (`weights_json`), tidak pernah dikirim ke akun.
Akibatnya berat akun lama terbaca di akun baru, dan riwayat hilang saat pasang ulang.

**Perbaikan:**

| Sisi | Isi |
|---|---|
| Backend | tabel `weight_logs` (`user_id`, `log_date`, `weight_kg`, unik per user+tanggal); `GET /api/weights`, `POST /api/weights` |
| Aturan | satu timbangan per hari (tanggal sama = diperbarui); berat terbaru ikut disalin ke `users.weight_kg` |
| Aplikasi | `Weights.record()` di satu tempat: simpan lokal **dan** kirim ke server; dipakai Onboarding, Edit Data Tubuh, dan Catat Berat |
| Saat masuk | `AccountData.hydrate()` mengganti riwayat lokal dengan milik akun, lalu memakai timbangan terbaru sebagai berat profil |

Diuji: akun A (70,0 kg) → keluar → akun B (55,0 kg): Profil menampilkan **55,0 kg**,
angka akun A tidak muncul; masuk lagi ke A, angkanya kembali. `POST /api/weights`
menghasilkan 201 dan baris tersimpan di `weight_logs`.

## Bahasa aplikasi

Seluruh teks layout sudah dipindah ke `res/values/strings.xml` (472 string, otomatis lewat
`.logs/extract_strings.py`), jadi mengganti bahasa tidak lagi menyentuh layout.

Cakupan terjemahan (`res/values-<kode>/strings.xml`):

| Bahasa | Cakupan |
|---|---|
| Inggris | 398/472 (84%) — seluruh layar utama |
| Melayu, Jepang, Arab, Mandarin, Rusia, Thai, Vietnam, Korea, Spanyol, Hindi | 161–170/472 (34–36%) — navigasi, judul, tombol, label Home/Profil/Makanan/Aktivitas, salam, status katalog, pengingat |

Teks yang belum diterjemahkan otomatis memakai teks Indonesia (bukan kosong), karena
`values/strings.xml` adalah default. Arab sudah diuji: tata letak berbalik ke kanan-ke-kiri
dan tanggal ikut bahasa (`السبت, 28 نوفمبر`).

Mengisi sisa terjemahan: tambahkan baris `kunci<TAB>terjemahan` di `.logs/i18n/<kode>.tsv`
lalu jalankan `python .logs/build_i18n.py`.
