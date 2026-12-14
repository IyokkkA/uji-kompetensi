# Runbook Hari-H Seminar

Satu halaman untuk hari presentasi. Kalau bingung, mulai dari langkah 1 dan jangan
melompat.

## Sebelum berangkat (30 menit sebelumnya)

1. **Nyalakan XAMPP** → Start **MySQL** saja (Apache tidak dipakai).
2. Buka terminal di `D:/uji kompetensi/Frontend(Android)`:

   ```bash
   bash scripts/dev-usb.sh --check
   ```

   Harus muncul `7 OK, 0 GAGAL`. Kalau ada yang gagal, baca bagian **Kalau bermasalah**
   di bawah.
3. Kalau baru selesai mengubah kode (build ulang APK):

   ```bash
   ./gradlew :app:assembleRelease
   bash scripts/dev-usb.sh --install
   ```

## Saat akan demo (5 menit sebelum dipanggil)

```bash
cd "D:/uji kompetensi/Frontend(Android)"
bash scripts/dev-usb.sh
```

Script ini akan: menyalakan backend kalau mati, memasang tunnel `adb reverse`, menguji
dari HP, lalu membuka aplikasi. Output terakhirnya harus `7 OK, 0 GAGAL`.

## Urutan demo yang aman (7 menit)

| Menit | Yang ditunjukkan | Kalimat pembuka |
|---|---|---|
| 0:00 | **Beranda** (HP) | "Ini ringkasan kalori hari ini, datanya dari server, bukan angka contoh." |
| 1:00 | **Makanan** → cari "nasi" | "Katalog lengkap dari server; tanpa server tetap ada katalog lokal." |
| 2:00 | **Profil → Alamat Server** | "Server bisa diubah dari aplikasi; alamat non-localhost wajib https." |
| 3:00 | **Profil → Keluar dari semua perangkat** (jangan diklik, tunjuk saja) | "Sesi di HP lain bisa dicabut dari sini." |
| 4:00 | **Panel admin** (browser: `http://127.0.0.1:8000/admin`) | "Premium aktif otomatis setelah pembayaran; panel admin hanya memantau dan bisa mencabut." |
| 5:00 | Admin → **Data Nutrisi** → filter nama user | "Admin bisa menelusuri catatan user per tanggal." |
| 6:00 | Admin → **Perlu tindakan** di dashboard | "Yang menunggu tindakan admin terlihat di satu tempat." |

Angka pendukung kalau ditanya:

- 94 unit test Android, 62 test backend — semua lulus
- APK rilis 35 MB, ditandatangani, R8 minify aktif
- Token kedaluwarsa 30 hari, data di HP tersandi AES-GCM (Android Keystore)
- Panel admin gzip: halaman 50 KB → 5 KB
- Katalog API: 1,19 MB → 93 KB (gzip)

## Kalau bermasalah

| Gejala | Perbaikan cepat |
|---|---|
| HP tidak terdeteksi | Cabut-colok kabel; di notifikasi USB pilih **Transfer file**; jalankan script lagi |
| Aplikasi kosong / "tidak bisa menghubungi server" | Tunnel hilang → `bash scripts/dev-usb.sh` |
| Login gagal terus | Backend mati → script menyalakannya; cek `curl http://127.0.0.1:8000/api/ping` |
| Admin tidak bisa dibuka | MySQL mati → XAMPP → Start MySQL |
| Halaman admin tanpa warna | Buka dengan internet, atau pastikan `public/vendor/tailwind.js` ada |
| Pemasangan APK ditolak (MIUI) | Pengaturan pengembang → **Pasang lewat USB** nyalakan; atau kirim APK manual |
| HP minta izin "USB debugging" berulang | Pilih **Selalu izinkan dari komputer ini** |

## Kalau benar-benar kehabisan waktu

Yang tetap bisa ditunjukkan tanpa HP:

```bash
# 1. API hidup
curl http://127.0.0.1:8000/api/ping

# 2. Endpoint terlindungi menjawab 401
curl -i http://127.0.0.1:8000/api/nutrition

# 3. Premium tidak bisa diaktifkan sendiri (perlu token user)
#    -> cukup tunjukkan tests/Feature/ApiSecurityTest.php di editor

# 4. Semua test
cd "D:/uji kompetensi/backend(laravel)/nutridiet-admin" && php vendor/bin/phpunit --testdox
cd "D:/uji kompetensi/Frontend(Android)" && ./gradlew :app:testDebugUnitTest
```

## Peta dokumen (kalau penguji bertanya "mana buktinya?")

| Pertanyaan | Dokumen |
|---|---|
| Keamanan API & sesi | `backend(laravel)/nutridiet-admin/docs/keamanan.md` |
| Keamanan data di HP | `Frontend(Android)/docs/keamanan.md` |
| Panel admin & menunya | `backend(laravel)/nutridiet-admin/docs/admin-panel.md` |
| Pembayaran premium (Xendit) | `Frontend(Android)/docs/xendit.md` |
| Efisiensi + angka ukur | `backend(laravel)/nutridiet-admin/docs/efisiensi.md` |
| Terjemahan 12 bahasa | `Frontend(Android)/docs/i18n.md` |
| Build rilis & tanda tangan | `Frontend(Android)/docs/release-build.md` |
| Sambungan HP–PC | `Frontend(Android)/docs/backend-integration.md` |
| Laporan revisi (untuk slide) | `Frontend(Android)/artifacts/revisi/laporan-revisi.html` |
