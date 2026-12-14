# Skrip data produk kemasan

Data produk kemasan diimpor dari sumber publik, bukan dikarang.

1. `scrape_eresep.py` — mengambil halaman produk eresep.com (nomor BPOM + tabel gizi per sajian).
   Hasil: `.logs/source/products.json`
2. `scrape_openfoodfacts.py` — mengambil label Open Food Facts per merek (isi bersih + gizi per 100 g).
   Hasil: `.logs/source/off_products.json`
3. Gabungkan keduanya menjadi `packaged-products.json` (lihat riwayat commit), lalu:

```bash
php artisan foods:import-packaged scripts/packaged-products.json
php artisan foods:sync-units
```

Setiap baris menyimpan URL sumber di kolom `description`, jadi angka bisa diaudit.
Nomor BPOM hanya diisi kalau benar-benar terbaca dari sumber — tidak ada nomor karangan.

## Verifikasi ke database resmi BPOM

`verify_bpom.py` memakai endpoint resmi yang dipakai halaman pencarian BPOM
(`POST https://cekbpom.pom.go.id/produk-dt/all`, 681.170 produk terdaftar).

```bash
python scripts/verify_bpom.py storage/app/import-packaged.json
php artisan foods:apply-bpom storage/app/bpom-verified.json
```

Aturan yang dipakai:

- **Hanya status "terverifikasi"** yang diterapkan: nomor izin kita **sama persis** dengan
  nomor di database BPOM. Kolom `package_verified_at`, `package_registrar`,
  `package_valid_until` diisi dari data BPOM.
- Pencocokan berdasarkan kemiripan nama (**"dikoreksi"**) **tidak** diterapkan, karena
  pencocokan nama bisa mengambil produk lain yang mirip (mis. "Indomie Rasa Kari Ayam"
  tercocokkan ke "Es Krim Rasa Mi Kari"). Salah nomor lebih buruk daripada kosong.

Catatan penting: BPOM hanya menerbitkan **identitas & izin edar**, bukan informasi nilai
gizi. Jadi kalori/protein/karbo/lemak tetap berasal dari label kemasan (transkripsi
eresep.com & Open Food Facts) dan URL sumbernya tersimpan di kolom `description`.
