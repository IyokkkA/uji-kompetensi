# Panel Admin — Menu, Fitur, dan Perubahannya

Dokumen ini menjelaskan struktur panel admin (`/admin`), apa yang diperbaiki, dan cara
memverifikasinya. Dipakai sebagai lampiran seminar hasil.

## 1. Daftar menu

| Menu | URL | Fungsi |
|---|---|---|
| Dashboard | `/admin` | Ringkasan pengguna, panel "Perlu tindakan", grafik pertumbuhan |
| Data Pengguna | `/admin/users` | Cari/filter pengguna, nonaktifkan/aktifkan, hapus, tambah |
| **Data Nutrisi** | `/admin/nutrition` | Log makanan semua user + filter + edit/hapus — **baru bisa dibuka** |
| **Data Aktivitas** | `/admin/activities` | Log olahraga semua user + filter + edit/hapus — **baru bisa dibuka** |
| Kelola Makanan | `/admin/foods` | Basis data pangan: tambah, ubah, aktif/nonaktif, hapus |
| Katalog BPOM | `/admin/bpom` | Fakta pendaftaran BPOM dan penautan ke data pangan |
| Paket Premium | `/admin/plans` | Verifikasi pembayaran, aktifkan/tolak pesanan |
| Laporan Chat | `/admin/community` | Tinjau laporan, bisukan, blokir, atau abaikan |

## 2. Yang diperbaiki

### 2.1 Menu Nutrisi & Aktivitas sebelumnya mustahil dibuka

`TrackerController` beserta view `nutrition.blade.php`, `activities.blade.php`,
`nutrition-edit.blade.php`, dan `activities-edit.blade.php` sudah ada sejak awal, tetapi
**tidak ada satu pun route** yang mendaftarkannya. Akibatnya fitur itu tidak muncul di
sidebar dan tautan `/admin/nutrition/{id}/edit` di dalam view akan berakhir 404.

Sekarang terdaftar lengkap di `routes/web.php`:

```
GET    /admin/nutrition                admin.nutrition.index
GET    /admin/nutrition/{log}/edit     admin.nutrition.edit
PUT    /admin/nutrition/{log}          admin.nutrition.update
DELETE /admin/nutrition/{log}          admin.nutrition.destroy
GET    /admin/activities               admin.activities.index
GET    /admin/activities/{log}/edit    admin.activities.edit
PUT    /admin/activities/{log}         admin.activities.update
DELETE /admin/activities/{log}         admin.activities.destroy
```

### 2.2 Penyaringan data

Halaman Nutrisi/Aktivitas dulu menampilkan seluruh log terbaru tanpa cara mencari.
Sekarang ada filter:

- `q` — nama user, email, atau nama makanan/aktivitas
- `from` / `to` — rentang tanggal
- `meal` — jenis waktu makan (khusus nutrisi)

Filter disimpan di URL (`withQueryString()`), jadi bisa di-bookmark atau dibagikan.

### 2.3 Dashboard: angka palsu diganti tindakan nyata

Kartu ketiga dashboard sebelumnya menampilkan **"Uptime Sistem 99.9%"** yang ditulis
langsung di view — angka yang tidak berasal dari data mana pun dan tidak bisa
dipertanggungjawabkan. Sekarang:

- kartu "Pesanan Menunggu" = jumlah pesanan premium `pending` (klik → halaman verifikasi)
- panel **Perlu tindakan**: pesanan premium pending, laporan chat terbuka, jumlah pengguna
  yang dibatasi di chat, plus jumlah catatan makanan yang masuk hari ini

### 2.4 Login admin dibatasi lajunya

Panel ini pintu masuk seluruh data pengguna. Tanpa pembatas, kata sandi bisa ditebak
ribuan kali per menit.

- Maksimal **5 percobaan per email + IP**, jeda 60 detik (`RateLimiter` di
  `AdminAuthController`).
- Pesan menyebutkan sisa percobaan, lalu hitungan mundur saat terkunci.
- Login berhasil menghapus hitungan.

### 2.5 Akun admin tidak bisa menghapus dirinya sendiri

`UserController::destroy()` dan `ban()` sebelumnya menerima model apa pun, termasuk akun
admin — admin bisa mengunci dirinya (atau admin lain) keluar dari panel tanpa jalan masuk
lagi. Sekarang ada `forbiddenTarget()`:

- akun `is_admin` → ditolak
- akun sendiri → ditolak

Tombol "Aktifkan kembali" dan "Nonaktifkan" kini memakai satu method `ban()` yang
membalik status, sehingga keduanya benar (sebelumnya endpoint yang sama selalu
menonaktifkan).

### 2.6 Panel bisa dipakai di layar kecil

- Sidebar: `fixed` dengan translasi untuk layar < 1024px, tombol menu di header,
  overlay gelap saat terbuka, dan tombol tutup di dalam sidebar.
- Konten: `lg:ml-64`, padding `p-4` di layar kecil, `sm:p-8` di layar besar.
- Tabel: `overflow-x-auto` supaya kolom tidak terpotong.

### 2.7 Panel tetap rapi tanpa internet

Tailwind dimuat dari `public/vendor/tailwind.js` (disalin dari CDN, 407 KB) sehingga
tampilan tidak rusak saat laptop demo tanpa koneksi. Kalau berkas itu tidak ada,
layout otomatis jatuh ke CDN sebagai cadangan.

### 2.8 Kesalahan validasi tidak lagi hilang

Layout sebelumnya hanya menampilkan `session('success')` dan `session('error')`.
Kalau validasi gagal (`$errors`), halaman kembali tanpa pesan apa pun — terlihat seperti
tombol simpan tidak berfungsi. Sekarang layout menampilkan daftar kesalahan validasi
untuk semua halaman.

### 2.9 Hal kecil yang dibersihkan

- Kotak dekoratif "API Android: POST /api/register" di sidebar dihapus: isinya bukan
  status nyata dan hanya memakan ruang.
- Logo sidebar yang berupa SVG rusak diganti badge inisial "N".
- Daftar menu dipindah ke satu array di layout, jadi penanda menu aktif (termasuk untuk
  halaman edit) dihitung otomatis.

## 3. Cara memverifikasi

### Test otomatis

```bash
cd "backend(laravel)/nutridiet-admin"
php artisan view:clear && php artisan route:clear
php vendor/bin/phpunit --testdox
```

Hasil: **44 test, 98 assertion, OK**. Yang relevan untuk panel:

| Test | Yang dijaga |
|---|---|
| `test_admin_bisa_membuka_setiap_menu` (10 data) | Dashboard, Pengguna, Nutrisi, Aktivitas, Makanan, BPOM, Premium, Chat |
| `test_tamu_diarahkan_ke_halaman_login` (10 data) | Tidak ada halaman panel yang terbuka tanpa login |
| `test_pengguna_biasa_tidak_bisa_masuk_panel` (10 data) | Akun non-admin ditolak |
| `test_halaman_nutrisi_bisa_disaring_per_user_dan_tanggal` | Filter benar-benar menyaring |
| `test_log_aktivitas_bisa_diubah_dari_panel` | Edit log tersimpan |
| `test_akun_admin_tidak_bisa_dihapus_atau_dinonaktifkan` | Guard akun admin |
| `test_login_admin_dibatasi_setelah_lima_percobaan` | Throttle login |
| `test_login_admin_berhasil_dengan_kredensial_benar` | Login normal tetap jalan |

### Cek langsung di server

```bash
# semua menu harus HTTP 200 setelah login sebagai admin
for p in admin admin/users admin/nutrition admin/activities \
         admin/foods admin/bpom admin/plans admin/community; do
  curl -s -b cookies.txt -o /dev/null -w "$p %{http_code}\n" "http://127.0.0.1:8000/$p"
done
```

Hasil terakhir: seluruh menu **200**, termasuk `/admin/nutrition` dan
`/admin/activities` yang dulu tidak ada.

## 4. Audit kedua — bug yang ditemukan dan diperbaiki

Semua bug di bawah ditemukan dengan mencoba panel langsung (curl + sesi admin), bukan
dari membaca kode saja. Masing-masing punya test regresi di
`tests/Feature/AdminPanelFixTest.php`.

| # | Bug | Bukti sebelum diperbaiki | Perbaikan |
|---|---|---|---|
| 1 | Centang **Aktif** tidak bisa dimatikan saat menambah/mengubah makanan | Menyimpan makanan tanpa mencentang "Aktif" tetap tersimpan `is_active = 1` | `$request->boolean('is_active')` tanpa default `true` |
| 2 | Makanan yang sudah dipakai catatan pengguna bisa dihapus | Baris makanan hilang, `nutrition_logs.food_id` jadi menggantung | Ditolak dengan pesan "sudah dipakai di N catatan — nonaktifkan saja" |
| 3 | Foreign key `bpom_catalogue.food_id` menunjuk tabel `food` (salah nama) | MySQL: tidak ada FK sama sekali; SQLite: `no such table: main.food` | Migrasi pembuat ditulis `constrained('foods')` + migrasi baru memasang FK yang hilang |
| 4 | Endpoint taut BPOM ada tanpa antarmuka | `POST /admin/bpom/{id}/link` tidak bisa dipakai dari layar mana pun | Kolom "Tautan makanan" dengan input ID + tombol, hanya muncul untuk produk yang belum tertaut |
| 5 | Pesan validasi berbahasa Inggris | "The email has already been taken." | `APP_LOCALE=id` + `lang/id/validation.php` (35 pesan + nama atribut) |
| 6 | Validasi form login tidak terlihat | Kirim email kosong → tidak ada pesan apa pun | Blok `$errors` di halaman login |
| 7 | Pesan sukses tampil **dua kali** | "Premium aktif untuk …" muncul 2× di halaman Paket Premium dan Laporan Chat | Blok flash lokal dihapus; layout yang menampilkan |
| 8 | Judul halaman tampil dua kali | `<h1>` layout + `<h1>` di view | Halaman memakai `@section('title')` saja |
| 9 | Nama paket tampil sebagai kode | "premium_monthly" | Nama dari `Plans::find()` → "Premium Bulanan" |
| 10 | Aktivasi premium manual | Tombol "Aktifkan" bisa mengaktifkan paket tanpa uang masuk | **dihapus**: premium aktif otomatis setelah pembayaran diterima (webhook Xendit / PIN simulasi); panel hanya memantau dan bisa mencabut |
| 11 | Blokir pengguna chat tanpa konfirmasi | Tombol "Blokir" langsung jalan | `confirm()` |
| 12 | Tombol berlabel Inggris "Ban" | di tabel pengguna | "Nonaktifkan" |
| 13 | Error 500 kalau pelaku/pemesan sudah dihapus | `$user->name` pada null | Guard + pesan jelas |
| 14 | Tabel tidak bisa digulir di layar sempit | — | `overflow-x-auto` di Pengguna, Makanan, Katalog, Paket |
| 15 | Katalog BPOM terlalu lebar | Kolom "Pendaftar" panjang | 6 → 5 kolom (pendaftar jadi baris kecil), 40 → 25 baris/halaman |

### Hasil verifikasi setelah perbaikan

```
10/10 halaman admin  → HTTP 200, tanpa teks error
52 feature test      → OK (120 assertion)
ukuran halaman       → gzip 4,5–5,8 KB per halaman
```

### Kolom yang sengaja ditampilkan seperlunya

| Halaman | Kolom |
|---|---|
| Kelola Makanan | Makanan (+info kemasan kecil), Kategori, Kalori, P/K/L, Status, Aksi |
| Katalog BPOM | Produk (+merek/pendaftar kecil), Nomor izin, Berlaku s.d., Gizi, Tautan |
| Data Nutrisi | Tanggal (+waktu makan), User, Makanan, Kalori, Makro, Air, Aksi |
| Data Aktivitas | Tanggal, User, Aktivitas, Durasi, Terbakar, Langkah, Aksi |
| Pengguna | User (+email), Goal, Target, Status, Aksi |
| Paket Premium | Pengguna (+email, masa aktif), Paket, Nominal, Status, Masuk, Aksi |

## 5. Grafik dashboard — semua dari data nyata

Sebelumnya dashboard hanya punya dua grafik, satu di antaranya memakai daftar label tetap
(`['Weight Loss','Maintenance','Healthy Bulk']`) dan Chart.js dimuat dari CDN sehingga
grafik hilang saat demo tanpa internet.

Sekarang ada empat grafik, semuanya dihitung dari database:

| Grafik | Sumber data | Catatan |
|---|---|---|
| Pengguna Baru — 30 hari (garis) | `users.created_at` | hari kosong diisi 0 |
| Catatan Harian — 14 hari (batang, 2 seri) | `nutrition_logs.log_date` + `activity_logs.log_date` | makanan vs aktivitas |
| Distribusi Tujuan Diet (donat) | `users.goal` | label & warna mengikuti data |
| Status Pesanan Premium (donat) | `plan_orders.status` | menunggu / aktif / ditolak |

Perbaikan pendukung:

- **Chart.js disajikan lokal** (`public/vendor/chart.umd.min.js`, 205 KB) dengan cadangan
  CDN, sama seperti Tailwind. Grafik tetap muncul tanpa internet.
- **Label & warna mengikuti data**, bukan urutan baris: `weight_loss` selalu merah,
  `healthy_bulk` selalu hijau, `approved` selalu hijau. Kalau nanti ada tujuan diet baru,
  grafiknya otomatis ikut.
- **Keadaan kosong ditangani**: kalau belum ada data, canvas tidak dirender dan diganti
  teks "Belum ada pendaftaran dalam 30 hari terakhir." — bukan grafik kosong yang
  membingungkan.
- Angka ringkasan grafik ikut di-cache 60 detik (kecuali "catatan masuk hari ini").

Bukti dari HTML yang benar-benar dikirim server:

```
growth labels = ["31 Oct","01 Nov", ... 30 hari]
growth data   = [0,0,0,0,0,0,1,0,0,1,1,0,0,0,1,0,0,0,0,0,2, ...]
daily labels  = ["16 Nov", ... 14 hari]
daily foods   = [125,0,0,0,0,0,0,0,0,0,3,13,3,3]
daily acts    = [36,0,0,0,0,0,0,0,0,0,1,0,2,0]
goal labels   = ["Turun berat badan","Naik berat badan","Jaga berat badan"]
goal values   = [22,17,16]
plan labels   = ["Aktif"]  plan values = [2]
```

Test regresi: `AdminPanelFixTest::test_grafik_dashboard_memakai_data_nyata` dan
`..._menampilkan_pesan_saat_data_kosong`.

## 6. Putaran ketiga — perbaikan atas keluhan pemakaian

| # | Keluhan | Penyebab | Perbaikan |
|---|---|---|---|
| 1 | Menu **Dashboard** selalu terlihat terpilih | Menu dashboard memakai pencocokan awalan `admin`, sehingga `admin/users`, `admin/foods`, … semuanya ikut menyalakannya | Dashboard dicocokkan **persis** (`$seg === 'admin'`); menu lain tetap awalan agar sub-halaman tetap menyorot induknya |
| 2 | Menu **Data Aktivitas** tidak perlu | — | Menu, 4 route, method controller, dan 2 view dihapus. Data aktivitas **tetap** disimpan dan tetap muncul di grafik "Catatan Harian" |
| 3 | Admin perlu bisa **mencabut premium** | Hanya ada aktifkan/tolak | `POST /admin/plans/user/{user}/cancel` + tombol "Cabut premium" (dengan konfirmasi). Pesanan yang masih menunggu ikut ditolak, `plan` kembali `free`, `premium_until` dikosongkan |
| 4 | Ikon sidebar tidak jelas | Campuran path SVG rusak dan `stroke-width` tidak seragam | Semua ikon diganti ikon garis 24px yang konsisten (`stroke-width="1.5"`, `stroke="currentColor"`) |
| 5 | Halaman login admin berantakan | ASCII/ilustrasi besar, latar dari Unsplash (butuh internet), Tailwind dari CDN, dan **email terisi otomatis** `admin@nutridiet.id` | Login ditulis ulang: kartu tengah sederhana, Tailwind lokal, tanpa gambar eksternal, email kosong, label "Kata sandi", pesan galat + daftar kesalahan validasi tampil |

### Bukti

```
menu sidebar           : Dashboard, Data Pengguna, Data Nutrisi, Kelola Makanan,
                         Katalog BPOM, Paket Premium, Laporan Chat
penyorotan menu        : /admin → Dashboard · /admin/users → Data Pengguna ·
                         /admin/nutrition → Data Nutrisi · … (tepat satu per halaman)
/admin/activities      : HTTP 404 (halaman dihapus)
cabut premium          : plan=free, premium_until=NULL, pesanan pending → rejected
                         ("Dibatalkan admin")
/admin/login           : HTTP 200, tanpa Unsplash, tanpa email terisi otomatis
test                   : 53 test, 132 assertion — OK
```

## 7. Putaran keempat — tampilan dirapikan setelah dicek dengan tangkapan layar

Keluhan "halaman admin makin berantakan" ternyata benar dan penyebabnya saya temukan
dengan mengambil tangkapan layar halaman yang sebenarnya (Chrome headless), bukan menebak.

### Kerusakan yang saya buat sendiri

Saat mengganti blok menu di `layouts/admin.blade.php`, tag `<aside>` beserta blok merek
ikut terhapus. Akibatnya menu tampil melebar selebar halaman di atas, dan konten terdorong
ke kanan menyisakan ruang kosong besar. Sudah dipulihkan:

```
<aside id="adminSidebar" class="fixed inset-y-0 left-0 z-40 w-64 … lg:static lg:shrink-0">
  merek → menu → kartu akun + tombol Keluar
</aside>
```

Ditambah test regresi `test_sidebar_tampil_sebagai_kolom_tetap` supaya tidak terulang.

### Perbaikan tampilan lain

| Halaman | Masalah | Perbaikan |
|---|---|---|
| Dashboard | 4 grafik dipecah dua baris, tinggi kartu donat tidak sama | satu kisi 2×2, kartu `flex flex-col`, kanvas `h-56` seragam |
| Dashboard | kartu "Penggunaan Memori" (22 MB) tidak berguna bagi admin | diganti kartu **Pengguna Premium** yang bisa diklik |
| Dashboard | panah "Verifikasi →" hijau walau tidak ada tugas | hijau hanya jika jumlahnya > 0 |
| Sidebar | tombol Keluar tampak seperti teks biasa | tombol berbingkai + ikon, kontras dinaikkan |
| Data Pengguna | "Showing 1 to 10 of 55 results" bahasa Inggris | view paginasi Indonesia (`Menampilkan 1–10 dari 55 data`) |
| Data Pengguna | tujuan diet berbahasa Inggris | `Turun / Jaga / Naik berat badan` (model `goalLabel()`) |
| Data Pengguna | tombol Filter & Tambah menempel, Aksi berupa dua tautan merah menyatu | grid kolom tetap, "Terapkan" + "+ Tambah pengguna", Aksi jadi tombol berbingkai, Hapus jadi ikon |
| Data Pengguna | angka target tanpa pemisah ribuan | `number_format` → `1.461 kkal` |
| Kelola Makanan | header "P / K / L" tidak jelas | "Gizi (P/K/L)" + tooltip |
| Kelola Makanan | header Kalori kiri, nilainya kanan | header diratakan kanan |
| Kelola Makanan | tiga tautan aksi berdesakan | tombol berbingkai dengan jarak, Hapus jadi ikon |
| Kelola Makanan | "Semua Kategori" vs "Semua jenis" | kapitalisasi diseragamkan |

### Bukti

```
aside per halaman     : 1 (seimbang <aside>…</aside>) di 9 halaman yang diuji
div buka/tutup        : selalu sama (mis. bpom 69/69)
paginasi              : "Menampilkan" ada, "Showing" tidak ada
test                  : 55 test, 138 assertion — OK
```

Catatan jujur: pemeriksaan visual memakai model penglihatan pada tangkapan layar Chrome
headless, bukan mata manusia, dan saya tidak bisa menguji lebar layar lain selain 1440 px.

## 8. Hanya pengajuan premium terbaru yang tampil

Masalah: setelah admin mencabut premium seorang pengguna, pengajuan lamanya tetap
tertinggal di tabel. Saat pengguna mengajukan lagi, admin melihat beberapa baris untuk
orang yang sama dan harus menebak mana yang masih berlaku.

Perbaikan di `AdminPlanOrderController::index`:

```php
$latestPerUser = PlanOrder::query()
    ->selectRaw('MAX(id) as id')
    ->groupBy('user_id')
    ->pluck('id');
```

Daftar hanya memuat satu pesanan per pengguna — yang **terbaru**. Riwayat lama tetap
tersimpan di database (tidak dihapus) untuk keperluan pemeriksaan, hanya tidak
ditampilkan.

Bukti (pengguna dengan 3 pengajuan: approved lama, rejected, pending baru):

```
status=all     → plans/16/approve      (id 14 dan 15 tidak muncul)
status=pending → plans/16/approve
jumlah baris per pengguna: 1
```

Test regresi: `AdminPanelFixTest::test_pengajuan_lama_tidak_muncul_setelah_premium_dicabut`.
Ringkasan test: **56 test, 141 assertion — OK**.
