# Formulir, notifikasi, dan ekspor PDF

Catatan perubahan atas empat keluhan pemakaian (Desember 2026).

## 1. Kolom isian tidak lagi bawaan Android

Sebelumnya semua `<EditText>` memakai garis bawah bawaan Android, sehingga formulir
login, daftar, onboarding, dan catatan terlihat seperti aplikasi contoh.

Yang dikerjakan:

- `res/drawable/bg_input_normal.xml`, `bg_input_focused.xml`, `bg_input_error.xml`,
  dan `bg_input.xml` (selector): kotak membulat 14 dp dengan isi
  `surface_container_high`; berubah hijau 2 dp saat kolom sedang diisi.
- `Widget.Nutridiet.EditText` di `themes.xml`, dipasang lewat
  `android:editTextStyle` pada tema aplikasi — jadi **semua** kolom isian ikut berubah
  tanpa menyunting 30+ EditText satu per satu.
- `bg_field.xml` (dipakai langsung di 27 tempat) diubah menjadi selector yang sama,
  supaya kolom dengan latar sendiri pun mendapat sorotan hijau saat difokuskan.
- Gaya sengaja **tidak** memaksa `inputType` atau `maxLines`, agar kolom multi-baris
  (catatan, pesan) tetap berperilaku seperti sebelumnya.

## 2. Notifikasi mengambang ikut bergaya

- `res/layout/view_toast.xml`: kartu gelap-hijau, sudut 18 dp, ikon centang.
- `Notify.kt`: satu pintu untuk semua pesan singkat (`Notify.toast(context, pesan, long)`),
  aman dipanggil dari thread lain.
- 49 pemanggilan `Toast.makeText(...)` di 22 berkas diganti menjadi `Notify.toast(...)`.
- Snackbar di layar Makanan memakai `snackbarStyle` + `snackbarTextViewStyle` dari tema.

## 3. Tombol bagikan di Profil dihapus

`btnShare` beserta `setupShare()` dan teks ringkasan yang dibagikan dihapus dari
`activity_profile.xml` dan `ProfileActivity.kt`. Fitur bagikan di layar Laporan Mingguan
(premium) tidak diubah.

## 4. Ekspor data menjadi laporan PDF

Sebelumnya ekspor menghasilkan **CSV mentah** yang harus ditebak kolomnya.
Sekarang `NutritionPdfReport.kt` membuat PDF A4 berisi:

1. **Kop** — nama, nomor, waktu ekspor, paket, periode laporan.
2. **Program** — tujuan, laju, berat awal/program, berat terakhir, berat target, tinggi,
   usia/jenis kelamin, tingkat aktivitas, target kalori, target makro, target air, langkah.
3. **Ringkasan** — hari tercatat, jumlah porsi, rata-rata kalori vs target, total asupan,
   total makro, total air, aktivitas (menit & kkal), perubahan berat.
4. **Rincian per hari** — dari hari pertama ada catatan sampai hari ekspor; hari kosong
   tetap ditulis ("Tidak ada catatan pada hari ini") agar urutan tanggal tidak bolong.
   Tiap hari: makanan (nama, porsi, kkal, P/K/L), aktivitas, air, berat.

Teknis:

- Halaman digambar dengan `android.graphics.pdf.PdfDocument` (tanpa pustaka tambahan),
  kop garis, judul bagian, dan kaki halaman bernomor.
- `FileProvider` baru (`${applicationId}.fileprovider` → `cache-path reports/`) sehingga
  PDF bisa dibuka aplikasi pembaca PDF atau dibagikan.
- Setelah selesai muncul dialog: **Buka** / **Bagikan** / **Tutup** beserta ukuran berkas.
- `ReportFormat.kt` memisahkan pemformatan angka (koma desimal, satuan porsi) supaya bisa
  diuji tanpa Android — 8 unit test di `ReportFormatTest`.

## Verifikasi yang sudah dan belum dilakukan

Sudah:

```
:app:compileDebugKotlin      BUILD SUCCESSFUL
:app:testDebugUnitTest       79 test, 0 gagal
:app:assembleRelease         BUILD SUCCESSFUL, app-release.apk 35,3 MB
```

Belum (butuh HP):

- Tampilan kolom isian dan Toast baru di layar sungguhan.
- PDF hasil ekspor (belum pernah dijalankan di perangkat).
