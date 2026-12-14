# Integrasi aplikasi pihak ketiga

NutriDiet menarik data kesehatan dari aplikasi lain dan mengirim balik catatan
makan/olahraga. Semuanya lewat satu layar: **Profil → Koneksi Aplikasi**
(`IntegrationsActivity`).

| Jalur | Cakupan | Butuh apa |
| --- | --- | --- |
| **Health Connect** | Langkah, kalori aktif, jarak, tidur, berat, sesi olahraga, makanan | Izin Health Connect di HP |

## Kenapa integrasi Strava langsung dilepas

Aplikasi Strava API sekarang memerlukan langganan developer berbayar. Karena itu kartu
Strava, `StravaClient`, deep link `nutridiet://strava`, dan penyimpanan token di
`IntegrationStore` sudah dihapus dari aplikasi ini.

Aktivitas Strava tetap bisa masuk ke NutriDiet lewat Health Connect kalau aplikasi
Strava di HP mengirim datanya ke Health Connect. Kalau tidak, pengguna masih bisa
mencatat aktivitas secara manual dari layar Aktivitas.

## Kenapa tidak ada tombol "Google Fit"

Google Fit API (`com.google.android.gms:play-services-fitness`) dan Google Health
(Fit REST) sudah dihentikan Google. Aplikasi yang masih memanggilnya akan menerima
error. Penggantinya adalah **Health Connect**, yang menerima data dari:

Google Fit · Samsung Health · Garmin Connect · Fitbit · Zepp/Amazfit · Polar Flow ·
Huawei Health · Mi Fitness · Adidas Running · Nike Run Club · MyFitnessPal · Yazio.

Artinya satu izin Health Connect = semua aplikasi di atas ikut. Karena itu layar
Koneksi Aplikasi hanya punya satu kartu Health Connect, bukan satu tombol per aplikasi.

## Health Connect

### Yang dibaca (hanya tiga, dan aplikasi tidak menulis apa pun)

| Data | Permission | Dipakai untuk |
| --- | --- | --- |
| Langkah harian | `READ_STEPS` | Kartu langkah vs target 5.000 |
| Kalori aktif harian | `READ_ACTIVE_CALORIES_BURNED` | Energi keluar harian |
| Sesi olahraga | `READ_EXERCISE` | Daftar di menu Aktivitas |

Tidur, berat, jarak, makanan, dan detak jantung **tidak** dibaca. Aplikasi juga tidak
menulis ke Health Connect, jadi izinnya turun dari 11 menjadi 3 dan angka yang tampil
selalu berasal dari tracker, bukan isian pengguna.

### Aturan anti-duplikat

1. Baris hasil tarikan diberi id `ext:...` (`ext:hc-<recordId>`,
   `ext:hc-food-<recordId>`). Sebelum menambah, `IntegrationSync` memeriksa id yang
   sudah ada di log hari itu. Baris `ext:strava-...` dari versi lama tetap dikenali
   labelnya oleh `ActivityMerge.sourceLabel()`.
2. Record yang **dibuat NutriDiet sendiri** dilewati saat membaca
   (`record.metadata.dataOrigin.packageName == context.packageName`). Tanpa ini, olahraga
   yang kita kirim akan terbaca balik dan menjadi aktivitas kembar.
3. Tidak ada penulisan ke Health Connect sama sekali, jadi tidak ada risiko menggandakan
   data di aplikasi lain.

### Manifest yang wajib ada

Ketiga hal ini menentukan apakah izin bisa diminta sama sekali:

```xml
<!-- 1. Izin, harus sama dengan HealthConnectBridge.allPermissions -->
<uses-permission android:name="android.permission.health.READ_STEPS" />
...

<!-- 2. Visibilitas paket (Android 11-13) -->
<queries>
    <package android:name="com.google.android.apps.healthdata" />
</queries>

<!-- 3. Layar "kenapa aplikasi ini minta data" -->
<activity android:name=".IntegrationsActivity" ...>
    <intent-filter>
        <action android:name="androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</activity>
<activity-alias
    android:name="ViewPermissionUsageActivity"
    android:targetActivity=".IntegrationsActivity"
    android:permission="android.permission.START_VIEW_PERMISSION_USAGE">
    <intent-filter>
        <action android:name="android.intent.action.VIEW_PERMISSION_USAGE" />
        <category android:name="android.intent.category.HEALTH_PERMISSIONS" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</activity-alias>
```

**Jangan diganti menjadi `activity-alias` untuk poin 3.** Health Connect mencari
`ACTION_SHOW_PERMISSIONS_RATIONALE` di dalam paket aplikasi dan menutup layar izinnya
dengan pesan log `App should support rationale intent, finishing!` kalau komponennya
tidak ditemukan — tanpa pesan apa pun ke pengguna. Selain itu, mulai targetSdk 34 izin
`android.permission.health.*` bisa dicabut diam-diam kalau komponen ini tidak ada.

### Menguji di emulator

Health Connect adalah modul sistem di Android 14+. Di image emulator Play Store,
buka aplikasi **Health Connect** sekali dan selesaikan layar "Get started" sebelum
menekan *Berikan izin akses*; kalau belum, aplikasi akan menampilkan dialog
"Selesaikan pengaturan Health Connect".

Data langkah butuh sensor; di emulator cukup uji arah tulis: catat aktivitas 20 menit,
lalu buka Health Connect → Data and access → Exercise, sesi "Nutridiet App" akan muncul.

## Layar Aktivitas: hanya baca, tanpa input manual

Input aktivitas manual (chips olahraga, durasi, kalori, tombol simpan) sudah **dihapus**.
Alasannya: angka aktivitas harus datang dari sumber yang tidak bisa dikarang sendiri oleh
pengguna.

| Kondisi | Yang tampil |
| --- | --- |
| Tracker terhubung | Kartu langkah vs target 5.000, ring kalori dari sesi tracker, riwayat per tanggal dengan label sumber |
| Belum terhubung | Daftar kosong + kartu pengingat "Target harianmu: 5.000 langkah" + tombol hubungkan tracker |

Catatan manual yang lebih lama (kalau ada dari versi sebelumnya) tetap tersimpan di log;
yang dihapus hanya cara memasukkannya.

## Pengingat olahraga harian

`Reminders.KEY_SPORT` menyala otomatis sekali untuk setiap pengguna (bisa dimatikan di
Profil → Pengingat Olahraga) dan berbunyi tiap hari jam 17.00:

- **Belum terhubung:** "Target minimal 5.000 langkah (jalan cepat 30-40 menit). Hubungkan
  Health Connect supaya langkahmu terhitung otomatis."
- **Sudah terhubung, langkah kurang:** "Sisa N langkah lagi" memakai angka Health Connect.
- **Sudah terhubung, target lewat:** apresiasi singkat, bukan pengingat.

## Sinkron otomatis

`MainActivity.onResume()` → `IntegrationSync.syncInBackground()` kalau:

- `IntegrationStore.autoSync()` menyala (default), **dan**
- ada minimal satu provider terhubung.

Tombol *Sinkron sekarang* di layar Koneksi Aplikasi memakai jalur yang sama
(`syncBlocking()` = tarik + kirim). Rentang tarik diatur 3/7/14/30 hari; makin panjang
rentangnya, makin banyak panggilan agregat ke Health Connect (3 panggilan per hari).

## Sebelum rilis ke publik

1. Isi deklarasi *Health Connect data types* di Play Console dengan alasan pemakaian
   setiap tipe data, dan sediakan kebijakan privasi di URL aplikasi.
2. Sertakan layar alasan izin (sudah ada: `IntegrationsActivity`) beserta tautan
   kebijakan privasi.
3. Kalau nanti ingin integrasi langsung ke Strava lagi, tukar kode OAuth wajib lewat
   backend (client secret tidak boleh ada di APK), dan biaya langganan API Strava harus
   diperhitungkan dulu.
