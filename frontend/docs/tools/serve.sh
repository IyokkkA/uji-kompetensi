#!/usr/bin/env bash
# Satu perintah untuk menyiapkan seluruh lingkungan demo Nutridiet:
#
#   1. memastikan backend Laravel hidup di port 8000,
#   2. menyalakan tunnel (ngrok atau cloudflared) dan menangkap URL publiknya,
#   3. menulis URL itu langsung ke pengaturan "Alamat Server" di HP lewat adb,
#   4. menguji dari sisi HP bahwa alamat baru benar-benar menjawab.
#
# Pemakaian:
#   bash docs/tools/serve.sh                 # otomatis: ngrok kalau ada, lalu cloudflared
#   bash docs/tools/serve.sh ngrok           # paksa ngrok
#   bash docs/tools/serve.sh cloudflared     # paksa cloudflared
#   STATIC_DOMAIN=abc.ngrok-free.app bash docs/tools/serve.sh
#       (pakai domain statis ngrok supaya alamatnya tidak berubah tiap restart)
#
# Tekan Ctrl+C untuk menutup tunnel (backend yang sudah jalan tidak dimatikan).

set -uo pipefail

PORT="${API_PORT:-8000}"
SDK="${ANDROID_SDK_ROOT:-/c/Users/${USER:-$USERNAME}/AppData/Local/Android/Sdk}"
PKG="${APP_PACKAGE:-com.example.nutridietapp}"
PREFS="$PKG/shared_prefs/nutridiet_api.xml"
BACKEND="${BACKEND_DIR:-D:/uji kompetensi/backend(laravel)/nutridiet-admin}"

export PATH="$PATH:$SDK/platform-tools"
export PATH="$PATH:/c/Program Files (x86)/cloudflared:/c/Program Files/cloudflared"
export PATH="$PATH:/c/Users/${USER:-$USERNAME}/AppData/Local/Microsoft/WinGet/Packages/Ngrok.Ngrok_Microsoft.Winget.Source_8wekyb3d8bbwe"
export MSYS_NO_PATHCONV=1

ENGINE="${1:-auto}"
URL_FILE=".logs/tunnel-url.txt"
mkdir -p .logs

say() { printf '%s\n' "$*"; }

# ----------------------------------------------------------------- 1. backend
if curl -s --max-time 4 "http://127.0.0.1:$PORT/api/ping" >/tmp/nd_ping.json 2>/dev/null; then
  say "[1/4] Backend sudah hidup: $(cat /tmp/nd_ping.json)"
else
  say "[1/4] Backend belum hidup, menyalakan php artisan serve ..."
  if [ ! -d "$BACKEND" ]; then
    say "      Folder backend tidak ditemukan: $BACKEND"
    exit 1
  fi
  ( cd "$BACKEND" && php artisan serve --port="$PORT" >/tmp/nd_serve.log 2>&1 & )
  for _ in $(seq 1 20); do
    sleep 1
    curl -s --max-time 2 "http://127.0.0.1:$PORT/api/ping" >/tmp/nd_ping.json 2>/dev/null && break
  done
  if ! curl -s --max-time 3 "http://127.0.0.1:$PORT/api/ping" >/dev/null 2>&1; then
    say "      Gagal menyalakan backend. Cek /tmp/nd_serve.log"
    exit 1
  fi
  say "      Backend siap di :$PORT"
fi

# ------------------------------------------------------------------- 2. tunnel
have() { command -v "$1" >/dev/null 2>&1; }

if [ "$ENGINE" = "auto" ]; then
  if have ngrok; then ENGINE="ngrok"; elif have cloudflared; then ENGINE="cloudflared"; fi
fi

case "$ENGINE" in
  ngrok)
    if ! have ngrok; then say "ngrok tidak ada di PATH."; exit 1; fi
    # Matikan tunnel lain supaya tidak ada dua URL aktif.
    taskkill //F //IM cloudflared.exe >/dev/null 2>&1
    taskkill //F //IM ngrok.exe >/dev/null 2>&1
    sleep 1

    say "[2/4] Menyalakan ngrok ..."
    if [ -n "${STATIC_DOMAIN:-}" ]; then
      say "      memakai domain statis: $STATIC_DOMAIN"
      ngrok http "$PORT" --url="https://$STATIC_DOMAIN" --log=stdout >.logs/ngrok.log 2>&1 &
    else
      ngrok http "$PORT" --log=stdout >.logs/ngrok.log 2>&1 &
    fi
    TUNNEL_PID=$!
    trap 'kill $TUNNEL_PID 2>/dev/null' EXIT

    PUBLIC=""
    for _ in $(seq 1 30); do
      sleep 1
      PUBLIC=$(curl -s --max-time 2 http://127.0.0.1:4040/api/tunnels 2>/dev/null |
        grep -oE 'https://[a-z0-9.-]+\.ngrok[a-z.-]*' | grep -v dashboard | head -1)
      [ -n "$PUBLIC" ] && break
    done
    if [ -z "$PUBLIC" ]; then
      say "      Gagal mendapat URL ngrok. 3 baris terakhir log:"
      grep -iE "error|ERR_NGROK" .logs/ngrok.log | tail -3
      exit 1
    fi
    ;;
  cloudflared)
    if ! have cloudflared; then say "cloudflared tidak ada di PATH."; exit 1; fi
    taskkill //F //IM ngrok.exe >/dev/null 2>&1
    taskkill //F //IM cloudflared.exe >/dev/null 2>&1
    sleep 1

    say "[2/4] Menyalakan cloudflared quick tunnel ..."
    cloudflared tunnel --no-autoupdate --url "http://127.0.0.1:$PORT" >.logs/tunnel.log 2>&1 &
    TUNNEL_PID=$!
    trap 'kill $TUNNEL_PID 2>/dev/null' EXIT

    PUBLIC=""
    for _ in $(seq 1 30); do
      sleep 1
      PUBLIC=$(grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' .logs/tunnel.log 2>/dev/null | head -1)
      [ -n "$PUBLIC" ] && break
    done
    if [ -z "$PUBLIC" ]; then
      say "      Gagal mendapat URL cloudflared."
      exit 1
    fi
    ;;
  *)
    say "Engine tidak dikenal: $ENGINE (pakai ngrok / cloudflared / auto)"
    exit 1
    ;;
esac

BASE="$PUBLIC/api/"
printf '%s\n' "$BASE" > "$URL_FILE"
say "      URL publik: $BASE"

# --------------------------------------------------- 3. tulis alamat ke HP
DEVICE=$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')
if [ -z "${DEVICE:-}" ]; then
  say "[3/4] Tidak ada HP terpasang - lewati penulisan otomatis."
  say "      Tempel manual di aplikasi: $BASE"
else
  say "[3/4] Menulis alamat server ke HP ($DEVICE) ..."
  adb shell am force-stop "$PKG" >/dev/null 2>&1

  if adb shell run-as "$PKG" true >/dev/null 2>&1; then
    CURRENT=$(adb shell run-as "$PKG" cat "/data/data/$PREFS" 2>/dev/null)
    if [ -z "$CURRENT" ]; then
      # Belum pernah masuk akun: tulis prefs minimal, sisanya diisi saat login.
      CURRENT="<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
</map>"
    fi
    NEW=$(printf '%s' "$CURRENT" | grep -v 'name="base_url"' |
      sed "s#</map>#    <string name=\"base_url\">$BASE</string>\n</map>#")
    printf '%s\n' "$NEW" > .logs/prefs_live.xml
    adb push .logs/prefs_live.xml /data/local/tmp/nd_prefs.xml >/dev/null 2>&1 &&
      adb shell run-as "$PKG" cp /data/local/tmp/nd_prefs.xml "/data/data/$PREFS" >/dev/null 2>&1
    if adb shell run-as "$PKG" cat "/data/data/$PREFS" | grep -q "$PUBLIC"; then
      say "      Alamat tersimpan di aplikasi."
    else
      say "      Gagal menulis otomatis. Tempel manual: $BASE"
    fi
  else
    say "      Build release tidak bisa ditulisi adb. Tempel manual: $BASE"
  fi
fi

# --------------------------------------------------------- 4. uji dari HP
if [ -n "${DEVICE:-}" ]; then
  say "[4/4] Menguji dari HP ke $PUBLIC ..."
  RESULT=$(adb shell "curl -s -m 20 '$PUBLIC/api/ping'" 2>/dev/null)
  case "$RESULT" in
    *'"status":"ok"'*) say "      OK: $RESULT" ;;
    *) say "      HP belum bisa menjawab. Cek jaringan HP / log tunnel." ;;
  esac

  adb shell am start -n "$PKG/.SplashActivity" >/dev/null 2>&1
  say "      Aplikasi dibuka di HP."
fi

say ""
say "Siap. URL aktif: $BASE"
say "Selama tunnel hidup, aplikasi bisa dipakai tanpa kabel."
say "Tekan Ctrl+C untuk menutup tunnel."

wait $TUNNEL_PID
