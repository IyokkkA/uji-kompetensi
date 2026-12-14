#!/usr/bin/env bash
# Demo Nutridiet lewat Wireless debugging (tanpa kabel).
#
#   bash scripts/dev-wifi.sh                 # cari HP, sambung, nyalakan backend, buka app
#   bash scripts/dev-wifi.sh --install       # pasang ulang APK release terbaru
#   bash scripts/dev-wifi.sh --check         # hanya memeriksa, tidak mengubah
#   bash scripts/dev-wifi.sh --ip 192.168.18.48:33257   # sambung manual (port dari layar HP)
#
# Syarat di HP: Pengaturan pengembang > Wireless debugging ON, dan HP + PC di Wi-Fi yang sama.
# Kalau HP belum pernah dipasangkan: buka "Pair device with pairing code", lalu
#   adb pair <IP:PORT_PAIRING>   (masukkan kode 6 digit)
set -u

ADB="/c/Users/Angga/AppData/Local/Android/Sdk/platform-tools/adb"
BACKEND="D:/uji kompetensi/backend(laravel)/nutridiet-admin"
PROJECT="D:/uji kompetensi/Frontend(Android)"
APK="$PROJECT/app/build/outputs/apk/release/app-release.apk"
PKG="com.example.nutridietapp"
PORT=8000
MANUAL=""

MODE="run"
while [ $# -gt 0 ]; do
  case "$1" in
    --install) MODE="install" ;;
    --check)   MODE="check" ;;
    --ip)      shift; MANUAL="${1:-}" ;;
  esac
  shift
done

ok=0; bad=0
pass() { echo "  [OK]   $1"; ok=$((ok+1)); }
fail() { echo "  [GAGAL] $1"; bad=$((bad+1)); }

echo "==============================================="
echo " 1. HP via Wireless debugging"
echo "==============================================="
"$ADB" start-server >/dev/null 2>&1

# adb bisa menggantung lama di jaringan; batasi tiap panggilan kalau timeout tersedia.
TMO=""
command -v timeout >/dev/null 2>&1 && TMO="timeout 20"
# Daftar perangkat yang statusnya siap pakai (bukan offline/unauthorized).
ready() { "$ADB" devices 2>/dev/null | awk 'NR>1 && $2=="device"{print $1}'; }

if [ -z "$MANUAL" ]; then
  echo "  mencari HP lewat mDNS ..."
  CANDS=""
  for _ in $(seq 1 5); do
    CANDS=$("$ADB" mdns services 2>/dev/null | awk '/_adb-tls-connect/{print $NF}')
    [ -n "$CANDS" ] && break
    sleep 1
  done
  if [ -z "$CANDS" ]; then
    fail "HP tidak ditemukan. Nyalakan 'Wireless debugging', pastikan satu Wi-Fi, lalu jalankan lagi"
    echo "         atau: bash scripts/dev-wifi.sh --ip <IP:PORT dari layar HP>"
    exit 1
  fi
  # Port wireless debugging berubah tiap dinyalakan ulang, jadi mDNS bisa menyimpan
  # alamat lama di samping yang baru: coba semuanya, pakai yang benar-benar tersambung.
  TARGET=""
  for c in $CANDS; do
    ready | grep -qx "$c" && { TARGET="$c"; break; }
    OUT=$($TMO "$ADB" connect "$c" 2>&1 | tail -1)
    echo "  adb connect $c -> $OUT"
    ready | grep -qx "$c" && { TARGET="$c"; break; }
  done
  if [ -z "$TARGET" ]; then
    fail "tidak ada port mDNS yang menerima: $(echo $CANDS | tr '\n' ' ')"
    echo "         buka layar 'Wireless debugging' di HP dan pakai port yang tertulis:"
    echo "         bash scripts/dev-wifi.sh --ip <IP:PORT>"
    exit 1
  fi
else
  TARGET="$MANUAL"
  if ! ready | grep -qx "$TARGET"; then
    OUT=$($TMO "$ADB" connect "$TARGET" 2>&1 | tail -1)
    echo "  adb connect $TARGET -> $OUT"
  fi
fi
DEV=$(ready | head -1)
if [ -z "${DEV:-}" ]; then
  fail "tidak ada perangkat tersambung. Kalau muncul 'failed to authenticate', pasangkan dulu: adb pair IP:PORT"
  exit 1
fi
pass "perangkat: $DEV ($("$ADB" shell getprop ro.product.model 2>/dev/null | tr -d '\r'))"

echo
echo "==============================================="
echo " 2. Backend Laravel (port $PORT)"
echo "==============================================="
if curl -s -m 5 -o /dev/null "http://127.0.0.1:$PORT/api/ping"; then
  pass "backend sudah jalan"
elif [ "$MODE" = "check" ]; then
  fail "backend mati"
else
  ( cd "$BACKEND" && nohup php -S 0.0.0.0:$PORT server.php \
      > "$PROJECT/.logs/php-serve.log" 2>&1 & )
  for _ in $(seq 1 20); do
    curl -s -m 2 -o /dev/null "http://127.0.0.1:$PORT/api/ping" && break
    sleep 1
  done
  curl -s -m 5 -o /dev/null "http://127.0.0.1:$PORT/api/ping" \
    && pass "backend dinyalakan (log: .logs/php-serve.log)" \
    || fail "backend gagal menyala (lihat .logs/php-serve.log)"
fi
curl -s -m 5 "http://127.0.0.1:$PORT/api/ping" | head -c 120; echo

echo
echo "==============================================="
echo " 3. Tunnel HP -> PC (adb reverse)"
echo "==============================================="
if [ "$MODE" != "check" ]; then
  "$ADB" -s "$DEV" reverse "tcp:$PORT" "tcp:$PORT" >/dev/null
fi
if $TMO "$ADB" -s "$DEV" reverse --list 2>/dev/null | grep -q "tcp:$PORT"; then
  pass "tunnel aktif (app pakai 127.0.0.1:$PORT)"
else
  fail "tunnel tidak aktif"
fi

echo
echo "==============================================="
echo " 4. Pasang APK"
echo "==============================================="
if [ "$MODE" = "install" ]; then
  if [ ! -f "$APK" ]; then
    fail "APK belum ada. Build dulu: ./gradlew :app:assembleRelease"
  else
    MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" push "$APK" /data/local/tmp/nd.apk >/dev/null 2>&1
    OUT=$(MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" shell "pm install -r -d /data/local/tmp/nd.apk" 2>&1 | tail -1)
    case "$OUT" in
      *Success*) pass "APK terpasang" ;;
      *)         fail "pemasangan ditolak: $OUT" ;;
    esac
  fi
else
  echo "  dilewati (pakai --install kalau baru build)"
fi

echo
echo "==============================================="
echo " 5. Tes dari HP"
echo "==============================================="
HP=$($TMO "$ADB" -s "$DEV" shell "curl -s -m 8 -o /dev/null -w '%{http_code}' http://127.0.0.1:$PORT/api/ping" 2>/dev/null | tr -d '\r')
[ "$HP" = "200" ] && pass "HP dapat HTTP 200 dari backend" || fail "HP tidak bisa akses backend (HTTP=$HP)"

echo
echo "==============================================="
echo " 6. Buka aplikasi"
echo "==============================================="
if [ "$MODE" != "check" ]; then
  $TMO "$ADB" -s "$DEV" shell am force-stop "$PKG"
  $TMO "$ADB" -s "$DEV" shell am start -n "$PKG/.SplashActivity" >/dev/null 2>&1
  sleep 5
  # topResumedActivity kadang kosong sesaat setelah splash, jadi mCurrentFocus dipakai juga.
  TOP=$($TMO "$ADB" -s "$DEV" shell dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -o "$PKG[^ }]*")
  [ -z "${TOP:-}" ] && TOP=$($TMO "$ADB" -s "$DEV" shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -o "$PKG[^ }/]*")
  if [ -z "${TOP:-}" ]; then
    # Notification shade / layar kunci bisa menutupi app; yang penting prosesnya hidup.
    if "$ADB" -s "$DEV" shell dumpsys activity activities 2>/dev/null | grep -q "$PKG/.MainActivity"; then
      pass "aplikasi jalan di belakang shade/layar kunci (tarik shade ke atas untuk melihat)"
    else
      fail "aplikasi tidak tampil (cek logcat)"
    fi
  else
    pass "aplikasi tampil: $TOP"
  fi
fi

echo
echo "==============================================="
printf " RINGKASAN: %d OK, %d GAGAL\n" "$ok" "$bad"
echo "==============================================="
[ "$bad" -gt 0 ] && exit 1
echo " Siap demo lewat Wi-Fi."
