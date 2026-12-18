# Aturan R8 untuk build release.
#
# Sebelumnya berkas ini masih template kosong sementara `isMinifyEnabled` dimatikan,
# jadi build release sama saja dengan debug (kode tidak disusutkan). Sekarang minify
# menyala, dan aturan di bawah menjaga bagian yang memakai refleksi atau dimuat
# lewat nama kelas oleh library pihak ketiga.

# ML Kit (barcode + image labeling): model dimuat lewat nama kelas dari manifest library.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_label.** { *; }

# Health Connect membaca izin dan tipe record lewat nama kelas.
-keep class androidx.health.connect.client.** { *; }

# AndroidX Credentials / Google Identity membaca kelas dari manifest.
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.** { *; }

# Parcelable yang dibuat dari Bundle dan disimpan di instance state.
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Enum dipakai lewat valueOf() pada data tersimpan (Goal, Sex, Profession, AppLanguage).
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# org.json dipakai langsung (bukan lewat refleksi), tetapi API-nya kecil dan murah
# untuk dipertahankan penuh supaya parsing JSON tidak rusak setelah disusutkan.
-keep class org.json.** { *; }

# Library opsional yang tidak dipakai tetapi ikut terdeteksi: jangan gagalkan build.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
