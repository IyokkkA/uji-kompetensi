# Login satu ketuk dengan Google

Kode sudah lengkap di aplikasi dan backend. Yang belum ada hanya **kredensial OAuth milik
proyek Google Cloud kamu** — tanpa itu Google tidak mau mengeluarkan token, dan aplikasi
akan menampilkan tombolnya dalam keadaan tersembunyi (bukan tombol palsu).

## Bagian yang sudah jadi

| Sisi | Isi |
|---|---|
| Aplikasi | `GoogleAuth.kt` (Credential Manager + Google ID), tombol "Lanjutkan dengan Google" di layar Masuk, `NutridietApi.loginWithGoogle()` |
| Backend | `POST /api/auth/google` — verifikasi ID token ke `oauth2.googleapis.com/tokeninfo`, buat/cari user, terbitkan token Sanctum |
| Database | `users.google_id` (unik) + `users.auth_provider` |
| Sesudah masuk | Akun baru → layar isi data; akun lama → langsung Beranda. Sesi disimpan, jadi buka aplikasi berikutnya tidak perlu email/sandi lagi |
| OTP sekali | Pendaftaran pertama lewat Google tetap meminta kode 6 angka ke email (purpose `verify`). Setelah terverifikasi, login berikutnya langsung Beranda tanpa kode |
| Hapus akun | Profil → Privasi → "Hapus akun permanen" meminta kode OTP (purpose `delete`); `DELETE /api/me` menolak 422 tanpa token itu |

## Langkah mengaktifkan (sekali saja, ±10 menit)

1. Buka https://console.cloud.google.com → buat/pilih project.
2. **APIs & Services → OAuth consent screen**: pilih *External*, isi nama aplikasi + email.
3. **APIs & Services → Credentials → Create credentials → OAuth client ID**:
   - **Android**: package name `com.example.nutridietapp`, SHA-1 debug:
     `97:C0:8F:80:41:D5:3A:8C:A1:31:19:56:60:75:9D:E1:E1:2D:50:68`
     (untuk rilis, pakai SHA-1 keystore rilis)
   - **Web application**: ini yang menghasilkan Client ID berbentuk
     `xxxxx.apps.googleusercontent.com`
4. Isi Client ID **Web** tadi di **server** (aplikasi membacanya lewat `GET /api/config`, jadi tidak perlu build ulang):

```env
# backend(laravel)/nutridiet-admin/.env
GOOGLE_WEB_CLIENT_ID=xxxxx.apps.googleusercontent.com
```

5. `php artisan config:clear` di backend, lalu buka aplikasi lagi. Tombol Google
   sudah terlihat sejak awal; tanpa Client ID ia menampilkan pesan yang menyebut
   langkah ini.

Setelah itu tombol Google muncul, dan akun Google yang masuk **tercatat di tabel `users`**
(ada `google_id`-nya) sehingga data antar akun tidak tertukar.

## Diuji tanpa kredensial

- `POST /api/auth/google` dengan token palsu → ditolak `401`
  "Token Google tidak valid atau sudah kedaluwarsa."
- Tombol tetap tersembunyi selama `GOOGLE_WEB_CLIENT_ID` kosong.
