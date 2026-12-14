# Perubahan terakhir

## 1. Potong foto profil

Foto dari kamera/galeri dipotong dulu sebelum diunggah, supaya hasilnya persegi dan wajah
tidak terpenggal saat ditampilkan dalam lingkaran.

| Bagian | Isi |
|---|---|
| `CropActivity` | layar "Atur Foto Profil": geser & cubit, bingkai persegi di tengah, area luar digelapkan |
| `CropView` | matriks gambar + `cropToBitmap()` → hasil 512×512 JPEG |
| Rotasi | dibaca dari EXIF (foto kamera sering menyimpan rotasi di metadata) |
| Alur | galeri → potong → unggah → tampil bulat di Profil dan kartu Edit Profil |

Bug yang ditemukan saat pengujian: berkas photo picker hanya boleh dibuka **sekali**.
Membaca dua kali (untuk ukuran lalu untuk isi) membuat layar potong langsung tertutup;
sekarang bytes dibaca sekali ke memori.

Diuji di emulator: pilih foto → layar potong → geser → "Gunakan" → server menyimpan
`avatars/u69-*.jpg` (512×512, JPEG valid) dan foto tampil.

## 2. Profil tanpa bagian teknis

- Tombol "Lanjutan" (dropdown) dihapus, beserta isinya yang teknis: alamat server,
  versi aplikasi, riwayat, dan judul "Tentang Aplikasi".
- Tombol logout **duplikat** di bagian bawah dihapus; sekarang hanya satu: kartu
  "Keluar dari Akun".
- Yang tetap ada dan langsung terlihat: Koneksi Aplikasi, Ekspor Data, Hapus Semua Catatan.

## 3. Bilah atas

- Tombol roda gigi (settings) dihapus dari semua layar — tujuannya hanya tab Profil.
- Logo + tulisan "Nutridiet" sekarang di tengah bilah atas.

## 4. Katalog BPOM

Lihat `scripts/harvest_bpom_foods.py` dan `app/Console/Commands/ImportBpomCatalogue.php`.

Fakta yang perlu dicatat jujur:

- BPOM **tidak menerbitkan nilai gizi**, hanya data pendaftaran. Jadi katalog BPOM
  disimpan terpisah di tabel `bpom_catalogue`: 2.833 produk (nama, merek, nomor MD/ML,
  pendaftar, masa berlaku).
- Nilai gizi hanya dari label kemasan. Open Food Facts dicoba sebagai sumber label
  tambahan, tetapi untuk produk Indonesia hampir selalu kosong (0 dari 75+ percobaan),
  jadi **tidak** dipakai sebagai pengisi otomatis.
- `php artisan bpom:match --apply` mengisi nomor izin hanya kalau nama + merek benar-benar
  cocok. Hasil "mirip" hanya dilaporkan (mis. "Royco Ayam Saus Telur Asin" ≠
  "Ayam Goreng Saus Telur Asin").
- Halaman admin baru: **/admin/bpom** untuk mencari katalog, melihat mana yang sudah
  punya gizi dan mana yang belum.

## 5. Katalog lebih besar + satuan sesuai jenis makanan

### Katalog

- Produk BPOM kini juga masuk sebagai makanan: `php artisan bpom:as-foods`
  (2.833 produk katalog → 1.842 masuk; sisanya dilewati karena namanya sudah ada).
- Total makanan: **3.861** (sebelumnya 2.019), dan aplikasi mengambil semuanya
  (`limit` server dinaikkan sampai 8.000, aplikasi meminta 4.000).
- Produk BPOM masuk dengan `nutrition_ready = false`: **tidak bisa dicatat** sampai gizinya
  diisi dari label. Tombolnya berubah jadi "Gizi belum lengkap" — angka 0 tidak pernah ikut
  dihitung. Ini menjaga kejujuran data: katalog besar tanpa angka karangan.

### Satuan menyesuaikan jenis makanan

`foods:sync-units` sekarang memilih satuan awal sesuai cara orang menghitungnya:

| Jenis | Satuan utama | Perkiraan berat | Pilihan lain |
|---|---|---|---|
| Minuman | **1 gelas** | 240 ml | ml, gelas besar (350 ml), botol (450 ml) |
| Makanan pokok | **1 porsi** | 200 g | centong (100 g), piring (250 g) |
| Lauk pauk | **1 porsi** | 100 g | potong (50 g), sdm |
| Sayur | **1 porsi** | 100 g | mangkuk, sdm |
| Buah | **1 porsi** | 150 g | buah (berat per jenis, mis. pisang 118 g), potong |
| Camilan/junkfood | **1 porsi** | 50 g | potong |
| Hidangan saji (fastfood, western, jepang) | **1 porsi** | = berat sajian baris itu | gram |
| Bumbu | sdm | 15 g | sdt |

Diuji lewat API dan aplikasi: `Teh Panas` → default **gelas**; `Nasi Putih` dan
`Ayam Nasi Padang` → default **porsi**, dengan pratinjau "1 porsi = 200 g · 480 kcal".

## 6. Layar pembuka, motivasi harian, banner Beranda

### Layar pembuka (splash)

Dulu layar pembuka menampilkan **status bar tiruan** (jam 09:41, sinyal, wifi, baterai) dan
tulisan teknis seperti "Android · Nutrisi harian yang lebih mudah". Sekarang:

- latar gradien hijau merek, logo daun putih di lingkaran tipis, nama **Nutridiet**, satu kalimat
- penanda memuat tipis + "Menyiapkan aplikasi..." (atau "Menyiapkan data akunmu..." bila sesi ada)
- versi aplikasi kecil di bawah
- logo muncul dengan animasi memantul halus; layar tidak berkedip karena sesi diperiksa sambil menunggu
- `Theme.NutridietApp.Splash` menyamakan splash bawaan Android 12+ (warna & ikon) supaya
  tidak ada kilatan putih sebelum layar pembuka aplikasi

### Motivasi harian (notifikasi)

Pengingat baru **Motivasi Harian** (07.00) yang isinya dihitung dari data pengguna sendiri:

| Target | Contoh isi |
|---|---|
| Turun berat | "Sisa 1.240 kcal hari ini. Tinggal 7,0 kg lagi menuju berat targetmu" |
| Naik/otot | "Masih ada 640 kcal untuk target hari ini, dan 3,2 kg lagi menuju target ototmu" |
| Jaga berat | "Kemarin kamu di 96% dari target kalori. Hari ini cukup pertahankan" |
| Semua | pesan bergilir tiap hari (bukan acak) berisi hari beruntun & tips singkat |

Nyala otomatis sekali setelah masuk akun, dan bisa dimatikan di **Profil → Notifikasi &
Pengingat** seperti pengingat lain. Tidak ada server/push: dihitung di HP.

### Banner geser di Beranda

RecyclerView horizontal dengan snap + titik penanda, bergeser otomatis tiap 6 detik.
Isinya selalu angka nyata pengguna: Motivasi, Anggaran kalori, Hidrasi, Langkah
(dari Health Connect), dan Program (sisa kg + perkiraan minggu). Mengetuk kartu membuka
layar terkait (Aktivitas atau Analisis). Tidak ada banner promosi.

## Bagian 7 — Menu utama yang dipilih (B, E, C, D, A)

### B. Catat cepat favorit (Beranda)

`data/Favorites.kt` memindai 30 hari terakhir, mengambil 6 makanan yang paling sering
dicatat (dikelompokkan per `foodId`, bukan per nama), lalu menampilkannya sebagai chip
"CATAT LAGI" di Beranda. Satu ketuk = catatan hari ini dengan jumlah & satuan yang sama
seperti terakhir kali, langsung dikirim ke server. Bagian ini hilang sendiri kalau belum
ada riwayat.

### E. Pengingat jam makan mengikuti jumlah makan

Dulu pengingat selalu 07.00 / 12.00 / 18.00. Sekarang `data/MealTimes.kt` menentukan
jam dari `mealsPerDay` pilihan pengguna:

| Makan/hari | Jam |
|---|---|
| 2 | 08.00, 18.00 |
| 3 | 07.00, 12.00, 18.00 |
| 4 | 07.00, 11.30, 15.30, 19.00 |
| 5 | 07.00, 10.00, 13.00, 16.30, 19.30 |

Alarm lama dibatalkan sampai slot ke-5 supaya tidak ada pengingat "hantu" setelah
pengguna mengubah jumlah makan.

### C. Pindai barcode kemasan

- Aplikasi: `ScanActivity` (CameraX + ML Kit) membaca EAN-8/13 dan UPC-A/E, lalu memanggil
  `GET /api/barcode/{kode}`.
- Server: `BarcodeController` mencari di katalog sendiri dulu, lalu Open Food Facts.
  Nilai gizi yang dikembalikan adalah **angka label produk** (per 100 g), bukan karangan.
- Pengguna mengisi berapa gram, aplikasi menghitung kalori/protein/karbo/lemak, menyimpan
  ke catatan hari ini, dan mengirim ke server (jalur catatan bebas).
- Kalau barcode tidak ada di basis data label, muncul pesan jujur "Produk belum ada" —
  tidak ada angka yang diisi sendiri.
- Barcode yang rusak masih bisa dicatat lewat **"Ketik kode barcode"**.
- Diuji: `089686010947` → Indomie Mi Goreng Original, 470,6 kkal/100 g, 100 g →
  470 kcal tersimpan di server lengkap dengan `quantity`, `unit_label`, `grams`.

### D. Target harian visual

Tiga cincin di Beranda (Kalori, Air, Langkah) menunjukkan persentase nyata. Langkah
menampilkan "—" kalau Health Connect belum tersambung, bukan 0% palsu.

### A. Ringkasan mingguan + Capaian

- `WeekChartView` menggambar 7 batang kalori dengan garis target; batang di atas target
  berwarna `warning`, label hari H-6 → Hari ini (urutan sudah diperbaiki).
- Mengetuk kartu membuka **Capaian & Lencana** (`AchievementsActivity`): hari beruntun,
  streak terbaik, hari tercatat/30, hari di target, dan 8 lencana. Semua syarat dihitung
  dari catatan pengguna sendiri (`data/Badges.kt`) — tidak ada lencana karena membuka layar.

### Perbaikan yang ikut ketemu saat pengujian

| Masalah | Sebab | Perbaikan |
|---|---|---|
| Login akun lama selalu masuk Onboarding | `GET /api/me` tidak mengirim `onboarded` | `me()` mengirim `onboarded` + aplikasi memakai cadangan (tinggi/berat/target terisi) |
| Air tidak terbawa setelah login | Total air hanya dihitung dari sesi lokal | `hydrate()` menjumlah `water_ml` per hari dari server (`LogRepository.setWaterTotal`) |
| Catat hasil pindai gagal 500 | `nutrition_logs.water_ml` NOT NULL | Jalur catatan bebas memakai `water_ml = 0` |
| Jumlah & satuan hasil pindai tidak tersimpan | Jalur catatan bebas tidak menyimpan `quantity/unit/grams` | Server + aplikasi diperbaiki |
| API tanpa token menjawab 500 HTML | `Route [login] not defined` | `bootstrap/app.php` menjawab 401 JSON |

Tes bertambah menjadi **47** (`MealTimesTest` baru). Semua lulus.

## Bagian 8 — Uji di HP (USB) & dua perbaikan

Diuji di Xiaomi 21061110AG (Android 13) lewat USB, backend lokal disambungkan dengan
`adb reverse tcp:8000 tcp:8000`.

| Perbaikan | Sebab | Tindakan |
|---|---|---|
| Crash `IllegalStateException: An instance of OnFlingListener already set` saat Beranda dibuka ulang | `PagerSnapHelper` dipasang dua kali ke RecyclerView banner | Satu helper disimpan di field dan hanya dipasang kalau `onFlingListener` masih kosong. Diuji buka-tutup-paksa 3x: 0 crash |
| Beranda campur Inggris–Indonesia di HP berbahasa Inggris | 160 string baru (banner, motivasi, splash, crop, pindai, capaian, cincin, mingguan) belum ada di tabel terjemahan | `.logs/i18n/add_new_keys.py` + `add_new_keys2.py` menambah 70–87 kunci per bahasa; cakupan en 87%, 10 bahasa lain 39–42% |

Yang terbukti jalan di HP: sesi tersimpan (langsung Beranda tanpa login), data akun asli
(240 kcal hari ini), cincin Kalori 12% / Air 0% / Langkah **44% dari Health Connect**,
chip "LOG AGAIN", dan seluruh teks Beranda kini konsisten satu bahasa.

Catatan: MIUI memblokir injeksi sentuhan adb (`INJECT_EVENTS`), jadi layar Capaian dan
pemindai barcode di HP harus dibuka sendiri oleh pengguna.

## Bagian 9 — Perbaikan tampilan & fitur langganan

### 1–2. Cincin statistik di Beranda

| Masalah | Sebab | Perbaikan |
|---|---|---|
| Warna cincin Kalori/Air/Langkah tidak jelas di tema gelap | Kalori memakai `primary` dan Air memakai `secondary` — di tema gelap keduanya hijau pucat, dan track-nya (`surface_variant`) hampir sama dengan kartu | Warna khusus `ring_kcal` (hijau), `ring_water` (biru), `ring_steps` (oranye) + `ring_track` yang lebih terang, masing-masing untuk terang dan gelap |
| Cincin besar terlihat "terpotong kotak" | `indicatorSize=116dp` di dalam wadah 112dp, dan ujung garisnya kotak | Indikator 108dp di wadah 112dp + `trackCornerRadius` sehingga ujung garis membulat |

Sekalian bug: id `tvRingKcal` dipakai dua kali (cincin kecil dan cincin besar), sehingga
angka di tengah cincin besar bisa mengambil nilai milik cincin kecil. Cincin besar kini
memakai id sendiri (`tvHeroKcal`).

### 3. Aksi Cepat dihapus

Grid "Aksi Cepat" (4 kartu: Catat Makanan, Cari Makanan, dst.) dihapus dari Beranda.
Semua tujuan kartu itu sudah ada di navigasi bawah dan chip "CATAT LAGI".

### 4. Kalori terbakar mengikuti Health Connect

Sebelumnya angka "Energi Keluar" hanya menjumlahkan sesi olahraga yang tertulis sebagai
aktivitas. Sekarang Beranda memakai **kalori aktif** dari Health Connect
(`IntegrationStore.activeKcalFor`) dan hanya memakai catatan lokal kalau Health Connect
belum memberi angka — supaya tidak dihitung dua kali. Kalau Health Connect tersambung
tetapi angkanya 0, muncul catatan kecil "Health Connect belum mengirim kalori aktif hari
ini" sebagai penjelasan, bukan angka 0 tanpa keterangan.

### 5. Logo di header Profil dihapus

Logo daun + tulisan "Nutridiet" di toolbar Profil dibuang; halaman langsung dibuka dengan
judul "Profil Saya".

### 6. Nutridiet Premium

- **Backend**: kolom `users.plan` (`free`/`premium`) dan `users.premium_until`, tabel
  `plan_orders`, `App\Support\Plans` (harga & daftar keuntungan di satu tempat).
- **API**: `GET /api/plan`, `POST /api/plan/orders`, `POST /api/coach/messages`,
  `GET /api/coach/export.csv`.
- **Admin**: `/admin/plans` — daftar pesanan, tombol **Aktifkan** (menghitung masa aktif
  dari durasi paket, menambah dari sisa masa aktif bila masih ada) dan **Tolak**.
- **Aplikasi**: `PremiumActivity` menampilkan status, keuntungan, dua paket
  (Rp29.000/bulan, Rp249.000/tahun), dan tombol "Ajukan paket ini".
- **Sengaja tanpa pembayaran otomatis**: pesanan berstatus `pending` sampai admin
  mengonfirmasi. Tidak ada tombol yang berpura-pura membuka fitur.

**NutriCoach** (`CoachActivity`): tanya jawab gizi. Kalau `services.openai.key` diisi di
`.env`, jawaban datang dari model bahasa dengan data pengguna sebagai konteks
(`source: ai`). Kalau tidak, jawaban dihitung langsung dari database (`source: data`) —
sisa kalori, protein, air, berat, dan saran menu dari katalog yang muat di sisa kalori.
Label sumbernya selalu tampil di bawah balon jawaban.

### 7. AI Camera

`AiCameraActivity` memakai ML Kit Image Labeling untuk menebak isi foto, lalu
menerjemahkan label Inggris ke kata kunci katalog lewat `data/AiLabelMap.kt`
(rice→nasi, chicken→ayam, fried→goreng, dst.), mencari kandidat di `GET /api/foods`,
dan menampilkan maksimal 8 kandidat. Pengguna memilih satu, mengatur jumlahnya di
`FoodDetailSheet`, baru dicatat.

Batas kemampuannya dinyatakan di layar: *"AI hanya menebak dari gambar … Angka gizi yang
dipakai berasal dari katalog Nutridiet, bukan dari foto."* Kalau tebakan tidak cocok,
aplikasi bilang "belum ada katalog yang cocok" — tidak mengarang menu.

Foto bisa diambil langsung atau dipilih dari galeri.

Tes bertambah menjadi **53** (`AiLabelMapTest`: 6 tes). Semua lulus.

### 4b. Kenapa kalori terbakar tetap 0 (dan perbaikannya)

Diperiksa langsung di HP lewat `nutridiet_integrations.xml`: Health Connect mengirim
**langkah** setiap hari (2.211 langkah hari ini) tetapi `activeKcal` **0 untuk semua hari**.
Sumber datanya Fitbit, Google Fit, dan Zepp — ketiganya hanya menulis langkah, tidak
menulis catatan kalori ke Health Connect. Jadi angka 0 itu jujur, bukan bug tampilan.

Tiga perbaikan supaya angkanya berguna tanpa mengarang:

1. **Izin "total kalori"** ditambahkan (`READ_TOTAL_CALORIES_BURNED`). Kalau sebuah sumber
   hanya menulis total kalori (bukan aktif), kalori istirahat (BMR × jam berjalan) dikurangkan
   dari totalnya — angkanya tetap dari Health Connect.
2. **Perkiraan dari langkah** dipakai kalau Health Connect tidak punya catatan kalori sama
   sekali: `0,04 kkal × (berat/70) × langkah`. Hasilnya **selalu ditandai** `estimated`,
   dan di Beranda tampil sebagai **"≈ 95"** dengan keterangan *"Perkiraan dari langkah;
   Health Connect tidak mengirim kalori"*.
3. **Sinkron tidak lagi buntu** karena izin baru: izin langkah tetap wajib, izin lain
   dipakai kalau ada. Kalau ada yang kurang, aplikasi membuka layar izin sistem sekali saat
   Beranda dibuka, lalu memberi pesan berapa izin yang belum diberikan.

Hasil di HP: `{"dayKey":"2026-11-28","steps":2211,"activeKcal":95,"estimated":true}`.

## Bagian 10 — Navigasi, catatan makanan, komunitas, dan pembayaran

### AI Camera pindah ke navbar

Ikon ✨ "AI" jadi item navbar (bukan lagi tombol kecil di layar Makanan). Karena AI Camera
adalah alat bantu, mengetuknya membuka layarnya tanpa mengubah tab aktif. Navbar sekarang
6 item: Beranda · Makanan · AI · Komunitas · Aktivitas · Profil.

### Recent food tanpa ikon

Chip "CATAT LAGI" diganti kartu tanpa ikon/gambar/emoji: nama 15sp tebal + rincian
`720 kcal · P 12 g · K 159 g · L 1 g`. Baris katalog makanan juga naik dari 15sp ke 17sp
dengan baris gizi (13sp) dan tanda panah dihapus.

### Hapus catatan makanan

- `TodayLogActivity` (`activity_today_log.xml`): daftar makanan hari ini + tombol **Hapus**
  dengan konfirmasi. Dibuka dengan mengetuk kartu "Target Kalori Harian".
- Server: `DELETE /api/nutrition/{id}`.
- Supaya catatan tidak "hidup lagi" setelah data dimuat ulang, aplikasi menyimpan pasangan
  `id lokal -> id server` (`LogRepository.mapServerId`, diisi `SyncQueue.pushFood`).
- Terbukti: 1 catatan 720 kcal dihapus dari HP → `nutrition_logs` user kosong.

### Banner: motivasi paling akhir

`Highlights.build` menaruh anggaran kalori di urutan pertama dan motivasi di urutan
terakhir, supaya target kalori harian yang dilihat lebih dulu.

### Kalori terbakar di tab Aktivitas

`ActivitiesActivity` sekarang memakai helper yang sama dengan Beranda
(`data/integrations/Burn.kt`): kalori Health Connect dulu (ditandai "≈" kalau perkiraan),
catatan lokal sebagai cadangan, plus keterangan saat angkanya 0.

### Komunitas global (reset 3 hari)

- Tabel `community_messages` + `community_reports`; endpoint
  `GET/POST /api/community/messages`, `POST /api/community/report`.
- Jendela chat = blok 3 hari yang dihitung dari tanggal, jadi semua pengguna melihat isi
  yang sama dan reset serentak (mis. "Chat 3 hari · direset 2026-11-30").
- `CommunityActivity`: gelembung pesan, kirim, muat ulang, dan tautan **Laporkan** pada
  pesan orang lain (pelecehan, ujaran kebencian, spam, lainnya).
- Terbukti: pesan terkirim & tampil; laporan tersimpan (`community_reports` id 1).

### Admin: laporan chat

`/admin/community` menampilkan pesan yang dilaporkan, pelapor, pelaku, dan tombol
**Bisukan 1/7/30 hari**, **Blokir dari chat**, **Abaikan**, serta **Cabut blokir/bisukan**.
Penegakan di API: `chat_muted_until` → "Kamu sedang dibisukan sampai …",
`chat_banned` → "Akun ini diblokir dari chat komunitas oleh admin." (keduanya terbukti
menolak kiriman dengan 403).

### Premium: pembayaran sandbox, aktif otomatis

- Alur baru: `POST /api/plan/orders` (pesanan) → `POST /api/plan/orders/{id}/pay`
  (pembayaran **sandbox**, ref `SBX-…`) → server menandai `paid_at` + gateway `sandbox`,
  lalu `users.plan = premium` dan `premium_until` dihitung otomatis. Tidak perlu admin.
- Tombol di aplikasi berubah menjadi **"Bayar sekarang (sandbox)"** setelah pesanan dibuat,
  dan catatan di layar menjelaskan bahwa tidak ada uang sungguhan yang ditarik.
- Kalau nanti gateway asli dipakai, method `pay()` tinggal diganti webhook (sudah: Xendit, lihat docs/xendit.md)
  yang memverifikasi tanda tangan gateway.
- Terbukti: pesanan → bayar → `users.plan = premium`, `premium_until = 2026-12-28`,
  `plan_orders.status = approved`, `gateway_ref = SBX-248197DEAEA6`.

Tes tetap **53 lulus**.

### Penyesuaian kecil setelah uji di HP

- Label navbar dengan 6 tab sempat terpotong ("Commun…"); `itemTextAppearanceActive/Inactive`
  disetel ke `TextAppearance.Nutridiet.NavLabel` (9,5sp) sehingga "Community" tampil penuh.
- 33 string baru (komunitas, catatan hari ini, rincian gizi, pembayaran sandbox) ditambahkan
  ke `en.tsv` supaya HP berbahasa Inggris tidak lagi campur Indonesia.

## Bagian 11 — Navbar 4 tab + tombol AI Camera (Opsi A) & AI khusus Premium

### Navbar jadi 4 tab

`bottom_nav_menu.xml` sekarang: **Beranda · Makanan · Aktivitas · Profil**. Item `nav_ai`
dan `nav_community` dihapus dari bilah.

### Tombol AI Camera (ikon kamera + kilau)

- Ikon baru `ic_ai_camera_fab.xml`: badan kamera dengan lensa berlubang (fillType evenOdd)
  plus kilau di sudut kanan atas — supaya jelas ini fitur kamera, bukan sekadar "AI".
- Tombolnya dipasang **dari kode** (`TabNavigation.installAiFab`) di lapisan paling atas
  layar, 12dp di atas bilah navigasi. Alasan: bilah navigasi tingginya mengikuti inset
  sistem, dan menaruh tombol di dalam layout tab membuat setengahnya tertutup (percobaan
  dengan elevation/translation/`clipChildren` gagal karena bilah selalu digambar di atas).
- Karena dipasang lewat `TabNavigation.setup`, tombol ini otomatis ada di keempat tab.

### Komunitas pindah jadi pintu masuk

- Beranda: kartu **Komunitas** ("Berbagi & tanya dengan pengguna lain (chat 3 hari)").
- Profil: baris **Komunitas** di bagian pengaturan.
- `CommunityActivity` tidak lagi memilih tab di bilah navigasi.

### AI Camera hanya untuk Premium

- Saat dibuka, aplikasi menanyakan status ke server (`GET /api/plan`) sebelum menyalakan
  kamera — aplikasi tidak bisa "mengaku" premium sendiri.
- Akun gratis melihat penjelasan + tombol **"Lihat paket Premium"**; izin kamera tidak
  diminta dan preview tidak dinyalakan.
- Akun premium langsung masuk ke kamera seperti sebelumnya.
- Terbukti di emulator: akun gratis → gerbang premium; setelah `plan=premium` di server →
  kamera terbuka (tombol "Pilih dari galeri" dan "Foto & tebak makanan" muncul).

Tes tetap **53 lulus**.

## 2. Header Beranda ikut bergulir

Sebelumnya `activity_main.xml` memakai root `LinearLayout`: `AppBarLayout` hanya menumpang
di atas `NestedScrollView`, sehingga header "Nutridiet" diam di tempat sementara isi
bergulir di bawahnya.

| Bagian | Perubahan |
|---|---|
| Root layout | `LinearLayout` → `androidx.coordinatorlayout.widget.CoordinatorLayout` |
| Header | `app:layout_scrollFlags="scroll\|enterAlways\|snap"` — hilang saat isi ditarik ke atas, kembali begitu digulir ke bawah |
| Isi | `app:layout_behavior="@string/appbar_scrolling_view_behavior"`, tinggi `match_parent` |
| Bottom nav | `android:layout_gravity="bottom"` (di CoordinatorLayout tidak lagi berurutan di bawah isi) |

Header tetap di bawah status bar karena `TabNavigation` memberi inset atas pada `R.id.root`.

Catatan pengujian: animasi gulir tidak bisa diverifikasi lewat `adb shell input swipe` di
perangkat uji (Xiaomi memblokir injeksi input selama "USB debugging (Security settings)"
mati), jadi perilakunya diperiksa manual di layar. Tampilan awal (header, jarak, garis
pemisah, kartu sapaan) sudah dipastikan utuh lewat tangkapan layar.

## 3. Efisiensi penyimpanan & gambar

Setelah data disandikan (AES-GCM), ada tiga pemborosan yang muncul dan sudah diperbaiki:

| Bagian | Sebelum | Sesudah |
|---|---|---|
| `SecurePrefs` | setiap baca menyalin seluruh peta preferensi + dekripsi ulang | baca satu kunci + cache memori (10 baca = 0 dekripsi tambahan) |
| `LogRepository` | JSON di-parse ulang setiap panggilan, `prefs.all` dipanggil 3x di `loggedDayKeys()` | hasil parse di-cache per teks sumber; peta dibaca sekali |
| `RemoteImage` | dekode PNG dari disk setiap pemuatan | `LruCache` + dekode diperkecil sesuai lebar view + tag URL |
| `MainActivity.render()` | makanan/menit hari ini dibaca di 3 tempat | dibaca sekali, dipakai bersama |

Angka: cold start 361/286/261 ms (3x), PSS ±72 MB, 66 unit test lulus.
Rincian lengkap: `backend(laravel)/nutridiet-admin/docs/efisiensi.md`.

## 4. AI Camera: tiga tingkat keyakinan

Sebelumnya model ML Kit dipasang ambang 50%, jadi tebakan yang keyakinannya di bawah 50%
dibuang diam-diam. Kalau semua label terbuang, layar hanya berkata "Belum ada katalog yang
cocok" — pengguna tidak tahu apakah fotonya salah atau katalognya kosong.

Sekarang ambang model diturunkan ke 0 dan keputusan diambil sendiri di
`data/FoodConfidence.kt`:

| Keyakinan label makanan | Yang dilakukan aplikasi |
|---|---|
| < 5% | "Tidak mendeteksi makanan" + tombol **Foto ulang**, katalog tidak dicari |
| 5% – 40% | "AI belum cukup yakin (NN%)" + tombol **Foto ulang** |
| > 40% | katalog dicari, hasil diurutkan dari yang paling cocok dan kalorinya ditaksir |

Tiga hal penting di balik angka itu:

1. **Hanya label makanan yang dihitung.** `AiLabelMap.isFoodLabel()` menyaring label
   seperti "Table", "Kitchen", atau "Screenshot" yang bisa berkeyakinan 97% tapi bukan
   makanan. Foto meja kosong karena itu jatuh ke "Tidak mendeteksi makanan".
2. **Kalori tetap dari katalog.** Di atas 40%, label diterjemahkan (`AiLabelMap`) dan
   katalog dicari per kata kunci. Hasil diurutkan: label paling yakin lebih dulu
   (penalti 2% per urutan kata kunci), kartu teratas ditandai **PALING COCOK**, dan tiap
   kartu menampilkan `kcal · porsi · keyakinan NN%` supaya pengguna tahu dasar angkanya.
3. **Bisa diuji tanpa kamera.** `FoodConfidence` hanya menerima daftar `(label, keyakinan)`,
   jadi batas 5%/40% dijaga `FoodConfidenceTest` (7 kasus) tanpa perlu perangkat.

Batasnya diuji langsung: 4% → bukan makanan, 40% → foto ulang, 72% → katalog.

## 9. Login tidak lagi memaksa mengisi data ulang

Keluhan: setelah daftar dengan akun Google lain lalu logout, saat masuk lagi aplikasi
meminta mengisi data dari awal dan tidak langsung ke Beranda.

Penyebab dan perbaikannya:

| Bagian | Masalah | Perbaikan |
|---|---|---|
| `GET /api/me`, `POST /api/login`, `POST /api/auth/google`, `.../complete` | `onboarded` hanya dibaca dari kolom `onboarded_at` | `User::isOnboarded()` — bernilai **true juga kalau data profil sudah lengkap** (tinggi, berat, target terisi) |
| `POST /api/login` | responsnya **tidak punya** `onboarded` sama sekali | ditambahkan |
| `LoginActivity` (email) | memutuskan onboarding hanya dari salinan **lokal** | memakai `session.onboarded` dari server, lokal hanya cadangan |
| `RegisterActivity` (Google) | akun lama langsung dilempar ke Beranda, akun baru **tidak** diarahkan ke isi data | sekarang mengikuti `onboarded` dari server: lengkap → Beranda, belum → Onboarding |
| Data lama | 50 akun punya profil lengkap tetapi `onboarded_at` kosong | penanda diisi sekali (`onboarded_at = now()`), jadi tidak ada lagi yang diminta mengisi ulang |

Tes: `tests/Feature/OnboardedStatusTest.php` (5 kasus) — login melaporkan `onboarded`
true saat profil lengkap walau penanda kosong, false saat profil kosong, dan `/api/me`
konsisten.

## 8. CAPTCHA di pendaftaran

- `app/Support/Captcha.php` (baru): **puzzle geser** — latar acak 300×120 dengan satu
  lubang, potongan 46×46 dipotong dari latar yang sama, posisi lubang hanya di cache
  server, token 40 karakter **sekali pakai** (5 menit), toleransi ±5%.
- `GET /api/captcha` (throttle 30/menit) mengembalikan `token`, `bg`, `piece`,
  `gap_top`, `tolerance` (gambar = data URI PNG), jadi tidak perlu pustaka pemuat gambar
  dan tetap jalan tanpa internet. **Posisi benar tidak pernah dikirim** ke aplikasi.
- `RegisterActivity`: latar + potongan yang digeser (SeekBar 0–100%) setinggi lubang,
  tombol **Ganti**, lalu mengirim posisi saat mendaftar; posisi-tepat ditentukan server.
- `POST /api/register` **wajib** `captcha_token` + `captcha_answer` (angka 0–100);
  salah → `422 {"captcha_required": true}` dan OTP tidak ikut terpakai.
- `tests/Feature/CaptchaTest.php` (7 kasus): latar & potongan PNG sah, posisi benar tidak
  bocor di respons, token sekali pakai, toleransi 4% diterima / 12% ditolak, jawaban
  bukan angka ditolak, dan register ditolak tanpa/posisi salah.

## 7. Persetujuan manual premium dihapus

Karena pembayaran sudah mengaktifkan paket sendiri (webhook Xendit atau PIN benar di
halaman simulasi), konfirmasi manual admin tidak lagi dipakai:

- Rute `admin/plans/{order}/approve` dan `/reject` **dihapus**, begitu juga method
  `approve()`/`reject()` di `AdminPlanOrderController`.
- `/admin/plans` sekarang hanya memantau: tab **Belum dibayar / Lunas / Kedaluwarsa /
  Ditolak / Semua**, tanpa tombol Aktifkan atau Tolak. Kuasa yang tersisa cuma
  **Cabut premium** (untuk pembatalan/refund).
- Dashboard: kartu "Pesanan Menunggu" menjadi **"Belum Dibayar"** (informasi, bukan tugas
  admin), label donat bergeser ke **Belum dibayar / Lunas / Ditolak**.
- Teks aplikasi ikut disesuaikan: "menunggu konfirmasi admin" → "selesaikan pembayaran
  agar paket aktif".
- `AdminPanelFixTest` diperbarui: halaman paket tidak boleh lagi memuat `/approve` atau
  `/reject`.

## 6. Pembayaran dibuka di browser + pendapatan di dashboard

- **Tidak lagi di dalam dialog WebView.** `PremiumActivity.openPayment()` melempar URL
  pembayaran ke browser (`Intent.ACTION_VIEW`) supaya halaman tampil penuh, dengan
  `PaymentDialog` hanya sebagai cadangan kalau perangkat tidak punya browser.
- **Kembali otomatis ke aplikasi.** Halaman penutup memanggil skema
  `nutridiet://payment/done`; `PaymentReturnActivity` (`exported`, `Theme.NoDisplay`)
  meneruskannya ke layar Premium yang langsung memeriksa `GET /api/plan`. Tombol manual
  "Buka aplikasi Nutridiet" tersedia kalau browser memblokir pengalihan otomatis.
- **Lebih terasa nyata:** hitung mundur masa bayar, rincian dana (biaya layanan, sumber
  dana saldo, saldo setelah bayar), halaman **"Memproses pembayaran"** berputar sebelum
  struk, dan struk dengan badge **LUNAS** + nomor referensi.
- **Dashboard admin** sekarang punya panel **Total Pendapatan Premium**: total rupiah,
  jumlah pembelian lunas, jumlah pembeli, rata-rata per transaksi, pendapatan bulan ini,
  rincian per paket, dan 6 pembelian terakhir. Hanya pesanan `approved` yang dihitung,
  jadi angkanya tidak pernah melebihi uang yang benar-benar diterima.

## 5. Payment gateway: Midtrans → Xendit

Seluruh alur pembayaran premium pindah ke **Xendit Invoice**. Aplikasi tetap tidak bisa
mengaktifkan paket sendiri; hanya webhook yang tokennya sah, *sync* status invoice, atau
admin yang bisa.

| Bagian | Sebelum (Midtrans) | Sekarang (Xendit) |
|---|---|---|
| Pembuatan transaksi | `POST /snap/v1/transactions` (Basic auth server key) | `POST /v2/invoices` (Basic auth secret key) |
| Halaman pembayaran | `snap_redirect_url` | `invoice_url` (`gateway_url`) |
| Kunci pesanan | `midtrans_order_id` | `gateway_order_id` (`external_id`) |
| Verifikasi webhook | `signature_key` sha512 | header `x-callback-token` (`hash_equals`) |
| Status | `settlement`/`capture` | `PAID`/`SETTLED`, `EXPIRED` |
| Kalau webhook tak sampai | paket tetap menunggu admin | `GET /api/plan` menanyakan status invoice ke Xendit (maks. 5 detik sekali) |
| Endpoint | `/api/midtrans/notification` | `/api/xendit/callback` |
| Halaman penutup | `/api/midtrans/finish` | `/api/payment/finish` (netral gateway) |

Yang ikut dirapikan: kolom database diganti nama jadi netral gateway lewat migrasi
`2026_12_01_000001_switch_plan_orders_to_xendit` (data lama disalin, tidak hilang), label
tombol pesanan yang menunggu pembayaran berubah dari "Menunggu verifikasi admin" menjadi
"**Bayar sekarang**" karena halaman pembayaran memang bisa dibuka lagi, dan
`tests/Feature/XenditCallbackTest.php` mengunci 6 kasus (token salah, tanpa token,
pesanan asing, nominal kurang, PAID/SETTLED idempotent, EXPIRED).

Panduan konfigurasi lengkap: `docs/xendit.md`.

### 5a. Mode pembayaran dummy (untuk demo)

Supaya demo tetap jalan tanpa tunnel dan tanpa callback, gateway bisa diganti ke halaman
simulasi milik server sendiri:

```dotenv
PAYMENT_DRIVER=dummy   # xendit = invoice sungguhan
```

- `app/Support/Payment.php` memilih driver; `PlanController` tidak lagi menyebut Xendit
  secara langsung.
- `app/Http/Controllers/Api/DummyPaymentController.php` menyajikan checkout **gaya invoice
  Xendit** (`/api/payment/dummy/{order}?sig=...`): banner merah *Test Mode*, nominal biru
  `IDR 29.000`, daftar metode dengan grup **E-Wallet (ShopeePay, GoPay, DANA, PayPal)**
  lengkap dengan ikon merek (SVG inline, tanpa aset dari internet), panel
  *Order Summary*, pil *Powered by xendit* → layar e-wallet (akun, saldo, merchant) →
  **PIN 6 angka** → **Pembayaran berhasil**.
- Tampilan diperbaiki: latar dialog pembayaran di aplikasi jadi putih (sebelumnya gelap
  sehingga seperti bezel tebal), dan field PIN tidak lagi memakai `type=password` yang
  memicu garis hitam bawaan browser — diganti `tel` + `-webkit-text-security:disc`.
- PIN salah = pembayaran ditolak (status tetap `pending`); **3× salah = pesanan dijeda
  24 jam** lewat kolom baru `plan_orders.payment_locked_until` (+`payment_pin_fails`),
  jadi tahan restart dan terlihat di panel admin. Hanya PIN benar yang memanggil
  `Plans::activate()`.
- E-wallet **asli** dari Xendit sandbox juga tersedia: `PAYMENT_DRIVER=xendit` +
  `XENDIT_PAYMENT_METHODS=SHOPEEPAY,OVO,DANA` menghasilkan invoice nyata dengan grup
  E-Wallet (GoPay tidak ada di Invoice Xendit — hanya lewat XenPayments).
- Aman karena: hanya hidup kalau `.env` menyetel `dummy`, tautan wajib bertanda tangan
  HMAC (`id + nominal` dengan `APP_KEY`), dan **404 total saat `APP_ENV=production`**.
  `/plan/orders/{order}/pay` tetap 403.
- `phpunit.xml` memaku `PAYMENT_DRIVER=xendit` supaya hasil tes tidak bergantung pada
  `.env` pengembang; `DummyPaymentTest` (7 kasus) menyalakan mode dummy sendiri.

Panduan: `docs/xendit.md` bagian "Mode simulasi (dummy) untuk demo".
