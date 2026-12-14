#!/usr/bin/env bash
# Menyambungkan HP (lewat kabel USB) ke backend Laravel di laptop.
#
#   bash docs/tools/connect-device.sh            # pakai HP pertama yang terhubung
#   bash docs/tools/connect-device.sh emulator-5554
#
# `adb reverse` membuat port 8000 di HP diteruskan ke port 8000 laptop,
# sehingga aplikasi cukup memanggil http://127.0.0.1:8000/api/.
#
# Skrip ini hanya berlaku selama kabel terpasang dan adb aktif.
# Kalau HP dicabut, jalankan lagi.

set -euo pipefail

PORT="${API_PORT:-8000}"
# Git Bash tidak selalu mengisi $USER; pakai $USERNAME sebagai cadangan.
SDK="${ANDROID_SDK_ROOT:-/c/Users/${USER:-$USERNAME}/AppData/Local/Android/Sdk}"
export PATH="$PATH:$SDK/platform-tools"

DEVICE="${1:-}"
if [ -z "$DEVICE" ]; then
  DEVICE=$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')
fi

if [ -z "$DEVICE" ]; then
  echo "Tidak ada HP terdeteksi. Pasang kabel, aktifkan USB debugging, lalu coba lagi."
  adb devices
  exit 1
fi

echo "Perangkat : $DEVICE"

# 1. Teruskan port backend ke HP
adb -s "$DEVICE" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null
echo "adb reverse: $(adb -s "$DEVICE" reverse --list | tr '\n' ' ')"

# 2. Pastikan backend benar-benar hidup di laptop
if ! curl -s --max-time 5 "http://127.0.0.1:$PORT/api/ping" > /tmp/nutridiet_ping.json; then
  echo "Backend belum jalan di port $PORT."
  echo "Jalankan dulu:  cd 'D:/uji kompetensi/backend(laravel)/nutridiet-admin' && php artisan serve --host=0.0.0.0 --port=$PORT"
  exit 1
fi
echo "Backend   : $(cat /tmp/nutridiet_ping.json)"

# 3. Bukti dari sisi HP: server akan mencatat permintaan ini di storage/logs/laravel.log
echo "Uji dari HP: buka aplikasi Nutridiet -> layar login menampilkan 'Terhubung ke database'."
echo "Log server : grep 'api/ping hit' 'D:/uji kompetensi/backend(laravel)/nutridiet-admin/storage/logs/laravel.log'"
