#!/usr/bin/env bash
# Menyiapkan demo Nutridiet lewat USB: backend, tunnel, aplikasi.
#
#   bash scripts/dev-usb.sh              # cek + nyalakan semuanya, buka aplikasi
#   bash scripts/dev-usb.sh --install    # pasang ulang APK terbaru dulu (kalau baru build)
#   bash scripts/dev-usb.sh --check      # hanya memeriksa, tidak mengubah apa pun
#
# Aman dijalankan berulang kali.
set -u

ADB="/c/Users/Angga/AppData/Local/Android/Sdk/platform-tools/adb"
BACKEND="D:/uji kompetensi/backend(laravel)/nutridiet-admin"
PROJECT="D:/uji kompetensi/Frontend(Android)"
APK="$PROJECT/app/build/outputs/apk/release/app-release.apk"
PKG="com.example.nutridietapp"
PORT=8000

MODE="run"
for arg in "$@"; do
  case "$arg" in
    --install) MODE="install" ;;
    --check)   MODE="check" ;;
  esac
done

ok=0; bad=0
pass() { echo "  [OK]   $1"; ok=$((ok+1)); }
fail() { echo "  [GAGAL] $1"; bad=$((bad+1)); }

echo "==============================================="
echo " 1. Kabel & perangkat"
echo "==============================================="
"$ADB" start-server >/dev/null 2>&1
DEV=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1; exit}')
if [ -z "${DEV:-}" ]; then
  fail "HP tidak terdeteksi. Cek kabel, izinkan 'USB debugging', lalu jalankan lagi."
  echo
  echo "  Kalau muncul dialog di HP: pilih 'Izinkan' / 'Selalu izinkan'."
  exit 1
fi
pass "perangkat: $DEV"

INSTALLED=$("$ADB" shell pm list packages 2>/dev/null | grep -c "^package:$PKG$")
[ "$INSTALLED" = "1" ] && pass "aplikasi terpasang" || fail "aplikasi belum terpasang (jalankan: bash scripts/dev-usb.sh --install)"

echo
echo "==============================================="
echo " 2. Backend Laravel (port $PORT)"
echo "==============================================="
if curl -s -m 5 -o /dev/null "http://127.0.0.1:$PORT/api/ping"; then
  pass "backend sudah jalan"
else
  if [ "$MODE" = "check" ]; then
    fail "backend mati"
  else
    echo "  backend mati -> menyalakan php -S ..."
    ( cd "$BACKEND" && nohup php -S 127.0.0.1:$PORT server.php \
        > "$PROJECT/.logs/php-serve.log" 2>&1 & )
    for _ in $(seq 1 20); do
      curl -s -m 2 -o /dev/null "http://127.0.0.1:$PORT/api/ping" && break
      sleep 1
    done
    curl -s -m 5 -o /dev/null "http://127.0.0.1:$PORT/api/ping" \
      && pass "backend dinyalakan (log: .logs/php-serve.log)" \
      || fail "backend gagal dinyalakan (lihat .logs/php-serve.log)"
  fi
fi
curl -s -m 5 "http://127.0.0.1:$PORT/api/ping" | head -c 120; echo

echo
echo "==============================================="
echo " 3. Database"
echo "==============================================="
if ( cd "$BACKEND" && php artisan migrate:status >/dev/null 2>&1 ); then
  pass "MySQL terjangkau"
else
  fail "MySQL tidak terjangkau — nyalakan XAMPP (MySQL)"
fi

echo
echo "==============================================="
echo " 4. Tunnel HP -> PC (adb reverse)"
echo "==============================================="
if [ "$MODE" != "check" ]; then
  "$ADB" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null
fi
if "$ADB" reverse --list | grep -q "tcp:$PORT"; then
  pass "tunnel aktif (HP bisa akses 127.0.0.1:$PORT)"
else
  fail "tunnel tidak aktif"
fi

echo
echo "==============================================="
echo " 5. Pasang APK (opsional)"
echo "==============================================="
if [ "$MODE" = "install" ]; then
  if [ ! -f "$APK" ]; then
    fail "APK belum dibuild. Jalankan: cd \"$PROJECT\" && ./gradlew :app:assembleRelease"
  else
    echo "  mengirim APK ($(du -m "$APK" | cut -f1) MB) ..."
    MSYS_NO_PATHCONV=1 "$ADB" push "$APK" /data/local/tmp/nd.apk >/dev/null 2>&1
    OUT=$(MSYS_NO_PATHCONV=1 "$ADB" shell "pm install -r -d /data/local/tmp/nd.apk" 2>&1 | tail -1)
    case "$OUT" in
      *Success*) pass "APK terpasang" ;;
      *)         fail "pemasangan ditolak: $OUT (aktifkan 'Pasang lewat USB' di Pengaturan pengembang)" ;;
    esac
  fi
else
  echo "  dilewati (pakai --install kalau baru selesai build)"
fi

echo
echo "==============================================="
echo " 6. Tes dari HP"
echo "==============================================="
HP=$("$ADB" shell "curl -s -m 8 -o /dev/null -w '%{http_code}' http://127.0.0.1:$PORT/api/ping" 2>/dev/null | tr -d '\r')
[ "$HP" = "200" ] && pass "HP mendapat HTTP 200 dari backend" || fail "HP tidak bisa akses backend (HTTP=$HP)"

echo
echo "==============================================="
echo " 7. Buka aplikasi"
echo "==============================================="
if [ "$MODE" != "check" ]; then
  "$ADB" shell am force-stop "$PKG"
  "$ADB" shell am start -n "$PKG/.SplashActivity" >/dev/null 2>&1
  sleep 3
  TOP=$("$ADB" shell dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -o "$PKG[^ }]*")
  [ -n "${TOP:-}" ] && pass "aplikasi tampil: $TOP" || fail "aplikasi tidak tampil (cek logcat)"
fi

echo
echo "==============================================="
printf " RINGKASAN: %d OK, %d GAGAL\n" "$ok" "$bad"
echo "==============================================="
if [ "$bad" -gt 0 ]; then
  cat <<'TIPS'

 Kalau ada yang GAGAL, urutan perbaikannya:
   1. HP tidak terdeteksi      -> cabut-colok kabel, pilih "Transfer file" pada notifikasi USB
   2. Tunnel tidak aktif       -> jalankan ulang: bash scripts/dev-usb.sh
   3. MySQL tidak terjangkau   -> buka XAMPP, Start MySQL
   4. Pemasangan ditolak       -> Pengaturan pengembang > Pasang lewat USB (nyalakan)
                                  atau kirim APK manual ke HP
TIPS
  exit 1
fi
echo " Siap demo. Buka kunci HP, lalu tunjukkan Beranda / Makanan / Profil."
