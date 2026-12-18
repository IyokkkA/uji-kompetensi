# Keamanan Data di Perangkat (Android)

Halaman ini menjelaskan apa yang berubah setelah audit dan **kenapa**, supaya bisa
ditunjukkan saat sidang.

## 1. Token dan data kesehatan tersandi (Android Keystore)

**Masalah sebelumnya:** token login, email, nomor HP, catatan makanan, berat, air, dan
hasil tarikan Health Connect disimpan sebagai teks biasa di `SharedPreferences`.

**Sekarang:** semua nilai itu ditulis lewat `SecurePrefs`
(`app/src/main/java/com/example/nutridietapp/data/SecurePrefs.kt`):

- Kunci AES-256-GCM dibuat di **Android Keystore** (`KeystoreCodec`), tidak pernah
  ditulis ke penyimpanan aplikasi dan tidak bisa diekspor.
- Setiap nilai disandikan dengan IV acak dan tag autentikasi 128-bit.
- Kunci preferensi tetap teks biasa, nilainya yang disandikan (format `v1:iv:data`).
- **Migrasi otomatis:** nilai lama yang masih teks biasa disandikan sekali saat pertama
  dibaca (`migrateLegacy()`), jadi pengguna yang sudah login tidak perlu masuk ulang.

Yang memakai `SecurePrefs`:

| Preferensi | Isi |
|---|---|
| `nutridiet_api` | token Bearer, nama, email, telepon, path avatar, alamat server |
| `nutridiet_log` | catatan makanan, aktivitas, berat, air, profil, langkah |
| `nutridiet_integrations` | status koneksi + hasil tarikan Health Connect/Strava |

`nutridiet_lock` (PIN kunci aplikasi) tidak perlu disandikan karena yang disimpan sudah
berupa hash SHA-256 dengan salt acak per pemasangan — PIN asli tidak pernah disimpan.

**Bukti uji:** `app/src/test/java/com/example/nutridietapp/data/SecurePrefsTest.kt`
(6 test: tipe nilai utuh, nilai tidak tersimpan sebagai teks biasa, migrasi nilai lama,
`all` terdekripsi, `clear`).

## 2. Cadangan otomatis dimatikan

- `android:allowBackup="false"` pada `AndroidManifest.xml`.
- `res/xml/backup_rules.xml` dan `res/xml/data_extraction_rules.xml` mengecualikan
  `sharedpref`, `database`, dan `file` untuk backup cloud maupun transfer antarperangkat.

**Kenapa:** dengan `allowBackup="true"`, perintah `adb backup` (atau backup cloud) bisa
menarik berkas preferensi keluar perangkat. Menyandikan nilainya saja tidak cukup kalau
kuncinya bisa ikut terbawa melalui mekanisme cadangan yang berbeda.

## 3. Alamat server divalidasi

`ApiConfig.validateBaseUrl()`:

- `http://` hanya diizinkan untuk `127.0.0.1`, `localhost`, `::1`, `10.0.2.2`
  (loopback / `adb reverse` saat demo USB).
- Host lain **wajib** `https://`.
- Skema selain http/https ditolak.
- Alamat lama yang tersimpan dan tidak lolos validasi diabaikan (`baseUrl()` kembali ke
  bawaan), sehingga tidak ada sesi yang jalan tanpa enkripsi.

Alamat server bisa diubah dari aplikasi: **Profil → Alamat Server** (baris baru).
Ini menghapus kelemahan sebelumnya saat alamat server terkunci di `localhost` dan harus
diubah dengan build ulang.

**Bukti uji:** `app/src/test/java/com/example/nutridietapp/data/api/ApiConfigUrlTest.kt`.

## 4. Sesi bisa dicabut dari semua perangkat

- Tombol **Profil → Keluar dari semua perangkat** memanggil `POST /api/logout-all`.
- Berbeda dari "Keluar" biasa (hanya menghapus token di HP ini), tombol ini menghapus
  semua token akun di server.

## 5. Premium tidak bisa dibuka sendiri

- Tombol di layar Premium sekarang hanya **mengajukan** paket (`pending`).
- Kalau sudah ada pesanan menunggu, tombol dinonaktifkan dan bertuliskan
  "Menunggu pembayaran".
- Endpoint `pay` di server menolak permintaan pengguna (403) — lihat
  `backend(laravel)/nutridiet-admin/docs/keamanan.md`.

## 5a. CAPTCHA puzzle saat pendaftaran

Pendaftaran akun memakai **CAPTCHA puzzle geser** yang dibuat server sendiri (tanpa kunci
pihak ketiga, tanpa internet):

| Bagian | Isi |
|---|---|
| `GET /api/captcha` | `token`, `bg` (latar 300×120 dengan lubang), `piece` (potongan 46×46), `gap_top`, `tolerance` — gambar dikirim sebagai data URI PNG |
| Rahasia | posisi lubang **tidak pernah** dikirim ke aplikasi; hanya disimpan di cache server |
| Jawaban | aplikasi mengirim posisi geser dalam persen (0–100); server menerima selisih ≤ **5%** |
| Sekali pakai | token langsung hangus setelah diperiksa; kedaluwarsa 5 menit |
| `POST /api/register` | wajib `captcha_token` + `captcha_answer`; salah → **422** `captcha_required: true` |
| Aplikasi | `RegisterActivity` menampilkan latar + potongan yang bisa digeser (SeekBar), tombol **Ganti**, lalu mengirim posisi saat mendaftar |

## 6. Teks yang bisa diterjemahkan & aksesibilitas## 6. Teks yang bisa diterjemahkan & aksesibilitas

- 40+ teks yang sebelumnya ditulis langsung di Kotlin dipindah ke `strings.xml`
  (status "Menyinkronkan…", OTP, privasi, onboarding, dsb).
- 67 `contentDescription` yang berisi teks nyata sekarang memakai `@string/…`;
  69 ikon dekoratif memakai `contentDescription="@null"` +
  `importantForAccessibility="no"` supaya TalkBack tidak membacakan nama ikon
  ("Glass filled", "Chevron right").
- Cakupan terjemahan ditampilkan apa adanya di daftar bahasa (lihat `docs/i18n.md`).

## 7. Build release

- `isMinifyEnabled = true`, `isShrinkResources = true`, aturan R8 di
  `app/proguard-rules.pro` (ML Kit, Health Connect, Credentials, Parcelable, enum, org.json).
- Penandatanganan membaca `keystore.properties` (tidak di-commit).
- Cara membuat kunci sendiri: `docs/release-build.md`.
- Release APK sudah dipasang dan dijalankan di perangkat uji: layar Beranda tampil
  dengan data asli, tanpa crash.

## 8. Cara menguji ulang

```bash
cd "Frontend(Android)"
./gradlew :app:testDebugUnitTest        # 63 unit test
./gradlew :app:assembleRelease          # build rilis + R8
```

Setelah itu pasang di HP:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
bash scripts/dev-usb.sh                 # adb reverse + nyalakan backend + buka app
```
