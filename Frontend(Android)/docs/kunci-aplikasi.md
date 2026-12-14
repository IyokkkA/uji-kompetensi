# Kunci aplikasi (PIN + sidik jari + OTP)

Menggantikan saklar mati di bagian *Pengaturan Akun & Kesehatan*. Sekarang saklar itu
benar-benar berfungsi dan berjudul **Kunci Aplikasi**.

## Cara kerja

| Bagian | Isi |
|---|---|
| PIN | 4 angka, wajib dibuat lebih dulu; `1111`/angka sama ditolak |
| Penyimpanan | hanya `sha256(salt + pin)` di `nutridiet_lock.xml`; PIN asli tidak pernah disimpan dan tidak dikirim ke server |
| Sidik jari | opsional setelah PIN ada; memakai `androidx.biometric` (`BIOMETRIC_WEAK`) |
| Kapan terkunci | saat aplikasi dibuka dan setiap kali aplikasi ditinggal ke latar belakang (tidak ada layar tersisa) |
| Salah PIN | maksimal 5 kali, lalu dikunci 30 detik |
| Lupa PIN | kode 6 angka dikirim ke **email akun** (`POST /api/otp/request` purpose `reset`) lalu diverifikasi (`POST /api/otp/verify`); setelah benar, PIN baru langsung dipasang |
| Keluar akun | kunci otomatis dimatikan, supaya PIN akun lama tidak mengunci akun berikutnya |

Layar: `LockActivity` (membuka), `LockSetupActivity` (membuat / mengganti / mematikan PIN).
Pemeriksaan kunci ada di `BaseActivity.onStart`, jadi berlaku untuk semua layar.

## Diuji di emulator (Pixel_Test, API 36)

```
buat PIN 1234                  -> pin_hash + pin_salt tersimpan, biometric=false
buka ulang aplikasi            -> "Aplikasi Terkunci" muncul
PIN salah (9999)               -> "PIN salah. Sisa 4 percobaan."
PIN benar (1234)               -> masuk Beranda
lupa PIN                       -> kode 6 angka dikirim ke email akun
kode + PIN baru 5678           -> terbuka, PIN lama 1234 ditolak, 5678 diterima
aktifkan sidik jari            -> "Buka Nutridiet" muncul sendiri saat aplikasi dibuka
sidik jari di emulator         -> langsung masuk Beranda
tombol Batal pada dialog       -> "Buka dengan sidik jari" tersedia sebagai jalan lain
```

Perbaikan yang ditemukan saat pengujian: `BiometricPrompt` melempar
`IllegalArgumentException: Negative text must not be set if device credential
authentication is allowed` bila `DEVICE_CREDENTIAL` digabung dengan tombol "Batal".
Karena aplikasi sudah punya PIN sendiri, autentikasi dibatasi ke biometrik saja.

## Catatan pengembangan

Selama `APP_ENV=local`, kode OTP juga dicatat di `storage/logs/laravel.log`
(`Kode OTP untuk <email> (<purpose>): <kode>`) supaya alur bisa diuji tanpa kotak email.
Di produksi baris log itu tidak jalan — matikan `APP_DEBUG` sebelum rilis.
