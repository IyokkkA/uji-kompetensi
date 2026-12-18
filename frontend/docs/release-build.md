# Build Release (APK yang Ditandatangani)

Sebelum audit, `app/build.gradle.kts` tidak punya `signingConfig` dan
`isMinifyEnabled = false`: APK rilis isinya sama dengan debug, tanpa penyusutan kode dan
tanpa tanda tangan.

## 1. Buat kunci (sekali saja)

```bash
cd "Frontend(Android)"
keytool -genkeypair -keystore nutridiet-release.jks -alias nutridiet \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass <PASSWORD_ANDA> -keypass <PASSWORD_ANDA> \
  -dname "CN=Nutridiet, OU=Teknik Informatika, O=<Institusi>, L=Indonesia, C=ID"
```

**Simpan berkas `.jks` dan password-nya di tempat aman.** Kalau hilang, aplikasi tidak
bisa diperbarui di Play Store lagi (harus terbit dengan nama paket baru).

## 2. Daftarkan kunci

Buat `keystore.properties` di root proyek (sudah masuk `.gitignore`):

```properties
storeFile=nutridiet-release.jks
storePassword=<PASSWORD_ANDA>
keyAlias=nutridiet
keyPassword=<PASSWORD_ANDA>
```

Tanpa berkas ini, `assembleRelease` tetap berjalan tetapi menghasilkan
`app-release-unsigned.apk` — cukup untuk demo, tidak bisa dipasang langsung.

## 3. Build

```bash
./gradlew :app:assembleRelease
```

Hasil: `app/build/outputs/apk/release/app-release.apk`.

Yang aktif di build rilis:

- `isMinifyEnabled = true` + `isShrinkResources = true` (R8) → kode disusutkan dan nama
  kelas diobfuskasi, resource yang tidak dipakai dibuang.
- `app/proguard-rules.pro` mempertahankan bagian yang memakai refleksi:
  ML Kit, Health Connect, Credentials/Google Identity, `Parcelable`, `enum`, `org.json`.

## 4. Pasang di perangkat

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

Kalau muncul `INSTALL_FAILED_USER_RESTRICTED` (MIUI/Xiaomi): nyalakan
**Pengaturan pengembang → Pasang lewat USB**, atau kirim APK ke HP dan pasang manual.

## 5. Untuk Play Store (kalau nanti dipublikasikan)

- Unggah **AAB** (`./gradlew :app:bundleRelease`), bukan APK.
- Aktifkan Play App Signing; kunci di atas menjadi *upload key*.
- Naikkan `versionCode` dan `versionName` setiap rilis.
- `applicationId` sekarang masih `com.example.nutridietapp` — ganti ke domain sendiri
  sebelum publikasi, karena paket tersebut tidak bisa dipakai di Play Store.
