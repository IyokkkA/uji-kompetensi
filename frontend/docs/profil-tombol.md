# Saklar mati di "Pengaturan Akun & Kesehatan"

## Yang dihapus

Baris `rowReminder` berisi `SwitchCompat android:id="@+id/reminderToggle"` **tanpa judul, tanpa
keterangan, dan tidak dipakai kode sama sekali** (`grep reminderToggle` hanya menemukan
layout, tidak ada satu pun baris Kotlin). Saklar bisa digeser tetapi tidak mengubah apa pun —
menyesatkan pemakai. Baris itu sudah dihapus dari `activity_profile.xml`.

Saklar yang **benar-benar berfungsi** tetap ada di bagian *Notifikasi & Pengingat*
(`swWater`, `swMeals`, `swWeekly`, `swSport`), tersimpan di `Reminders`.

## Pilihan pengganti (belum dipilih)

| # | Isi baris | Fungsinya | Data pendukung | Usaha |
|---|---|---|---|---|
| A | **Sinkron otomatis** (saklar) | Tarik data Health Connect + server tiap Beranda dibuka | `IntegrationStore` (sudah ada) | kecil |
| B | **Health Connect: Terhubung / Belum** + tombol Hubungkan | Satu baris status izin, tanpa pindah layar | `HealthConnectBridge` (sudah ada) | kecil |
| C | **Pengingat: Saklar induk** | Satu saklar menyalakan/mematikan keempat pengingat sekaligus | `Reminders` (sudah ada) | kecil |
| D | **Target air harian** (− 8 gelas +) | Ubah target air langsung dari Profil | `profile.waterGoalMl` | kecil |
| E | **Kunci aplikasi** (PIN 4 angka) | Minta PIN saat aplikasi dibuka | perlu layar + penyimpanan PIN | sedang |
| F | **Masuk dengan biometrik** | Buka aplikasi dengan sidik jari, tanpa isi sandi | perlu BiometricPrompt | sedang |
| G | **Hemat data** (saklar) | Unduh katalog makanan hanya saat Wi-Fi | perlu cek jaringan | kecil |

Saran: **A** (paling berguna harian, tanpa backend baru) atau **B** (menjawab "apakah data
aktivitas saya sudah tersambung").
