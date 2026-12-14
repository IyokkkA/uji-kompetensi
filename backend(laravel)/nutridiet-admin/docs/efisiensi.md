# Efisiensi — Hasil Pengukuran dan Perubahan

Dokumen ini mencatat pekerjaan efisiensi di **panel admin** dan **aplikasi Android**,
beserta angka sebelum/sesudah. Semua angka diukur pada mesin yang sama
(XAMPP MySQL 8.0.30 + `php -S`, HP Xiaomi 21061110AG / Android 13).

## 1. Panel admin (Laravel)

### Angka sebelum → sesudah

| Halaman | Waktu (rata-rata 3x) | HTML |
|---|---|---|
| `/admin/foods` | 0,53 s → **0,15 s** (≈3,5× lebih cepat) | 52,9 KB → 50,4 KB |
| `/admin/bpom` | 0,88 s → **0,15 s** (≈6× lebih cepat) | 49,0 KB → 46,5 KB |
| `/admin/nutrition` | 0,24 s | 32,2 KB |
| `/admin/users` | 0,28 s | 35,8 KB |

### Penyebab lambat

`EXPLAIN` pada query katalog:

```
sebelum : type=ALL   key=NULL                        rows=2705  Using filesort
sesudah : type=index key=bpom_catalogue_name_index   rows=40    Using index
```

`bpom_catalogue` hanya punya PRIMARY KEY, sementara halaman mengurutkan seluruh
katalog berdasarkan nama → full scan + filesort di setiap halaman.

### Yang diubah

1. **Index database** (`2026_11_29_130000_add_admin_list_indexes.php`)
   - `bpom_catalogue.name`
   - `foods (category, name)` — dipakai filter kategori + urutan nama
2. **Ambil kolom seperlunya** (`select([...])`) di daftar makanan dan katalog BPOM.
   Tabel `foods` punya deskripsi panjang dan kolom audit yang tidak ditampilkan tabel.
3. **Cache angka ringkasan**
   - daftar kategori makanan: 5 menit
   - statistik katalog BPOM (3 COUNT): 1 menit
4. **Pagination lebih ringkas**: `onEachSide(1)` di tujuh daftar admin → jumlah tautan
   halaman yang dirender jauh lebih sedikit.

Tidak ada fitur yang dihapus; penyaringan dan jumlah baris per halaman tetap sama.

## 2. Aplikasi Android

### 2.1 Pembacaan preferensi tersandi

`SecurePrefs` menyandikan nilai dengan AES-GCM. Masalahnya, setiap `getString`/`getInt`
memakai `backing.all[key]` — artinya **seluruh peta preferensi disalin** pada setiap
pembacaan, dan dekripsi terjadi berulang untuk kunci yang sama. Satu render Beranda
membaca belasan kunci.

Perbaikan:

- pembacaan satu kunci langsung (`backing.getString(key)`) tanpa menyalin seluruh peta;
- cache nilai terdekripsi di memori, disinkronkan saat menulis (`apply`/`commit`);
- `remove`/`clear` langsung memperbarui cache.

Bukti: `SecurePrefsTest.pembacaan_berulang_memakai_nilai_cache` menghitung pemanggilan
dekripsi — **10 pembacaan berturut-turut menambah 0 dekripsi**.

### 2.2 Parsing JSON log

`foodsRaw()`, `activitiesRaw()`, dan `weightsRaw()` mem-parse ulang seluruh teks JSON
setiap dipanggil, padahal satu kali menggambar Beranda memanggilnya beberapa kali
(catatan hari ini, kartu "Catat lagi", chip langkah, ringkasan).

Perbaikan: hasil parse disimpan bersama teks sumbernya; kalau teksnya tidak berubah,
hasil lama dipakai. Ditambah dua pemanggilan yang benar-benar duplikat di
`MainActivity.render()` dihapus (makanan & menit aktivitas hari ini dibaca sekali lalu
dipakai tiga tempat).

### 2.3 Pemindaian preferensi di Riwayat

`LogRepository.loggedDayKeys()` memanggil `prefs.all` **tiga kali** (sekali untuk daftar
kunci, dua kali di dalam filter). Dengan penyimpanan tersandi itu berarti tiga kali
mendekripsi seluruh berkas. Sekarang peta dibaca sekali lalu dipakai ulang.

### 2.4 Foto profil

`RemoteImage` dulu men-dekode PNG dari disk pada setiap pemuatan, tanpa cache memori.

Perbaikan:

- `LruCache` bitmap (1/8 memori aplikasi);
- dekode diperkecil (`inSampleSize`) sesuai lebar view — avatar 40 dp tidak lagi
  memuat bitmap 512×512 penuh;
- tag URL pada view, jadi hasil lama tidak salah pasang saat view dipakai ulang.

### 2.5 Angka di perangkat

| Metrik | Nilai |
|---|---|
| Cold start (`am start -W`, 3x) | 361 / 286 / 261 ms |
| Total PSS setelah Beranda terbuka | ±72 MB |
| Unit test Android | **66 test, 0 gagal** |
| Feature test backend | **44 test, 98 assertion** |

Cold start tidak berubah banyak karena beban terbesarnya adalah inisialisasi proses dan
render pertama; perbaikan di atas menghemat kerja **per interaksi** (setiap ketukan yang
memicu gambar ulang Beranda), yang tidak terlihat di angka cold start.


## 5. Putaran kedua (gzip, payload katalog, ukuran APK)

### 5.1 gzip respons (middleware `CompressResponse`)

`php -S` tidak mengompres apa pun. Middleware baru mengompres HTML/JSON (>1 KB) saat
klien mengirim `Accept-Encoding: gzip`.

| Halaman | Tanpa gzip | Dengan gzip | Hemat |
|---|---|---|---|
| `/admin/foods` | 49,6 KB | **5,2 KB** | 90% |
| `/admin/bpom` | 46,5 KB | **5,3 KB** | 89% |
| `/admin/users` | 35,8 KB | **4,6 KB** | 87% |
| `/admin` (dashboard) | 21,1 KB | **4,5 KB** | 79% |

Header yang dipasang: `Content-Encoding: gzip`, `Content-Length` baru, `Vary:
Accept-Encoding`. Berkas statis, unduhan, streaming, respons non-2xx, dan respons yang
sudah terkompresi dilewati.

### 5.2 Payload katalog di API Android

`GET /api/foods?limit=4000` mengirim **seluruh model** termasuk `description` (teks
panjang) dan kolom audit.

| Metrik | Sebelum | Sesudah |
|---|---|---|
| Ukuran mentah | 2,38 MB | **1,19 MB** |
| Ukuran gzip | 151 KB | **93 KB** |
| Waktu server | 1,01 s | **0,36 s** |

Kolom yang dikirim sekarang hanya 15 kolom yang benar-benar dibaca aplikasi (id, nama,
kategori, kalori, protein/karbo/lemak, porsi, basis gram, sumber, info kemasan,
`nutrition_ready`). Endpoint detail `/api/foods/{id}` tetap lengkap (25 kolom + daftar
satuan), sehingga layar detail tidak kehilangan data.

### 5.3 Cache katalog di aplikasi (`FoodCache`)

Tab Makanan dulu mengunduh ulang ±1,2 MB setiap kali dibuka. Sekarang hasilnya disimpan
di memori selama 10 menit, jadi membuka-tutup tab tidak memicu unduhan baru.

### 5.4 Ukuran APK

APK rilis berisi pustaka native ML Kit untuk empat arsitektur; x86 dan x86_64 hanya
dipakai emulator.

| | Ukuran APK |
|---|---|
| Sebelum | 73,7 MB |
| Sesudah (`abiFilters = arm64-v8a, armeabi-v7a`) | **35,3 MB** (−52%) |

Kalau perlu menjalankan di emulator x86, hapus blok `ndk { abiFilters }` pada
`app/build.gradle.kts`.

### 5.5 Cache angka dashboard

Hitungan `users`, `target tercapai`, dan pertumbuhan 30 hari di-cache 60 detik. Angka
"catatan masuk hari ini" sengaja **tidak** di-cache supaya langsung berubah saat
pengguna mencatat dari HP.

### 5.6 Tabel Kelola Makanan

Dari 9 kolom menjadi 6 (makro digabung dalam satu sel, info kemasan pindah ke baris kecil
di bawah nama), plus `overflow-x-auto` yang sebelumnya tidak ada. Halaman tetap 49,6 KB
mentah tetapi jauh lebih terbaca di layar sempit.

## 3. Cara memverifikasi ulang

```bash
# panel admin: ukur waktu & ukuran halaman
for p in admin/foods admin/bpom; do
  curl -s -b cookies.txt -o /dev/null -w "$p %{time_total}s\n" "http://127.0.0.1:8000/$p"
done

# periksa index benar-benar dipakai
php -r '$p=new PDO("mysql:host=127.0.0.1;dbname=nutridiet","root","");
foreach($p->query("EXPLAIN SELECT id,name FROM bpom_catalogue ORDER BY name LIMIT 40") as $r)
  echo $r["type"]," ",$r["key"]," ",$r["Extra"],"\n";'

# Android
cd "Frontend(Android)"
./gradlew :app:testDebugUnitTest
```

## 4. Yang belum dikerjakan (jujur)

- **Kompresi gzip** untuk panel admin belum aktif: `php -S` tidak mengompres, dan
  mengubah konfigurasi PHP di luar proyek butuh persetujuan. Dengan Apache/Nginx, satu
  baris `gzip on;` akan memangkas HTML 50 KB menjadi sekitar 10 KB.
- **`NutridietApi.kt` (877 baris)** belum dipecah; ini utang struktur, bukan penyebab
  lambat (beban jaringan dan parsing sudah diukur dan kecil).
- **Halaman Kelola Makanan** masih menampilkan seluruh kolom gizi; mempersempit kolom
  akan mengubah alur kerja admin, jadi perlu keputusan pemilik produk.
