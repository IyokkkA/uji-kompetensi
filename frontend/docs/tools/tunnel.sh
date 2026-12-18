#!/usr/bin/env bash
# Membuka backend Laravel di laptop ke internet lewat tunnel HTTPS, supaya HP
# bisa memakai aplikasi tanpa kabel USB dan tanpa satu jaringan Wi-Fi.
#
#   bash docs/tools/tunnel.sh          # cloudflared kalau ada, kalau tidak ngrok
#   bash docs/tools/tunnel.sh ngrok    # paksa pakai ngrok
#
# Alasan pakai tunnel:
#   • `adb reverse` hanya hidup selama kabel terpasang dan adb tidak restart.
#   • IP LAN (192.168.x.x) berubah-ubah dan sering diblokir Wi-Fi kampus/kantor.
#   • Tunnel memberi URL HTTPS, jadi tidak perlu melonggarkan cleartext di
#     build release (network_security_config tetap ketat).
#
# Setelah skrip menampilkan URL, buka aplikasi:
#   Profil → SERVER & KONEKSI → Alamat Server → tempel "<url>/api/" → Uji & Simpan
#
# Catatan keamanan: selama tunnel hidup, API terbuka untuk siapa pun yang tahu
# URL-nya. Karena itu route login/register/OTP di routes/api.php sudah dibatasi
# lajunya (throttle). Matikan tunnel (Ctrl+C) setelah selesai.

set -uo pipefail

PORT="${API_PORT:-8000}"
SDK="${ANDROID_SDK_ROOT:-/c/Users/${USER:-$USERNAME}/AppData/Local/Android/Sdk}"
export PATH="$PATH:$SDK/platform-tools:/c/Program Files (x86)/cloudflared:/c/Program Files/cloudflared"
export PATH="$PATH:/c/Users/${USER:-$USERNAME}/AppData/Local/Microsoft/WinGet/Packages/Ngrok.Ngrok_Microsoft.Winget.Source_8wekyb3d8bbwe"

echo "Menunggu backend di port $PORT ..."
if ! curl -s --max-time 5 "http://127.0.0.1:$PORT/api/ping" >/dev/null; then
  echo "Backend belum jalan. Jalankan dulu:"
  echo "  cd 'D:/uji kompetensi/backend(laravel)/nutridiet-admin' && php artisan serve --port=$PORT"
  exit 1
fi
echo "Backend OK: $(curl -s "http://127.0.0.1:$PORT/api/ping")"
echo

ENGINE="${1:-auto}"

if [ "$ENGINE" = "ngrok" ] || { [ "$ENGINE" = "auto" ] && ! command -v cloudflared >/dev/null 2>&1 && command -v ngrok >/dev/null 2>&1; }; then
  if ! command -v ngrok >/dev/null 2>&1; then
    echo "ngrok tidak ditemukan di PATH."
    exit 1
  fi
  echo "Memakai ngrok (URL berubah setiap dijalankan; tempel ulang di aplikasi)."
  ngrok http "$PORT" --log=stdout >/tmp/nutridiet_ngrok.log 2>&1 &
  NGROK_PID=$!
  trap 'kill $NGROK_PID 2>/dev/null' EXIT
  echo "Tekan Ctrl+C untuk menutup tunnel."
  echo

  for _ in $(seq 1 25); do
    sleep 1
    url=$(curl -s --max-time 2 http://127.0.0.1:4040/api/tunnels 2>/dev/null |
      grep -oE 'https://[a-z0-9.-]+\.ngrok[a-z.-]*' | grep -v dashboard | head -1)
    [ -n "${url:-}" ] && break
  done

  if [ -z "${url:-}" ]; then
    echo "Gagal membaca URL ngrok. Cek /tmp/nutridiet_ngrok.log"
    exit 1
  fi
  printf '
>>> Tempel alamat ini di aplikasi: %s/api/

' "$url"
  wait $NGROK_PID
  exit 0
fi

if command -v cloudflared >/dev/null 2>&1; then
  echo "Memakai cloudflared (quick tunnel, tanpa akun)..."
  echo "Tekan Ctrl+C untuk menutup tunnel."
  echo
  cloudflared tunnel --no-autoupdate --url "http://127.0.0.1:$PORT" 2>&1 | while IFS= read -r line; do
    printf '%s\n' "$line"
    case "$line" in
      *trycloudflare.com*)
        url=$(printf '%s' "$line" | grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' | head -1)
        if [ -n "${url:-}" ] && [ "${shown:-}" != "$url" ]; then
          shown="$url"
          printf '\n>>> Tempel alamat ini di aplikasi: %s/api/\n\n' "$url"
        fi
        ;;
    esac
  done
  exit 0
fi

if command -v ngrok >/dev/null 2>&1; then
  echo "cloudflared tidak ada, memakai ngrok..."
  ngrok http "$PORT" >/tmp/nutridiet_ngrok.log 2>&1 &
  NGROK_PID=$!
  trap 'kill $NGROK_PID 2>/dev/null' EXIT

  for _ in $(seq 1 20); do
    sleep 1
    url=$(curl -s --max-time 2 http://127.0.0.1:4040/api/tunnels 2>/dev/null |
      grep -oE 'https://[a-z0-9.-]+\.ngrok(-free)?\.(app|io)' | head -1)
    [ -n "${url:-}" ] && break
  done

  if [ -z "${url:-}" ]; then
    echo "Gagal membaca URL ngrok. Cek /tmp/nutridiet_ngrok.log"
    exit 1
  fi
  echo
  echo ">>> Tempel alamat ini di aplikasi: $url/api/"
  echo ">>> Tekan Ctrl+C untuk menutup."
  wait $NGROK_PID
  exit 0
fi

cat <<'EOF'
Belum ada cloudflared atau ngrok di komputer ini.

cloudflared (gratis, tanpa akun, HTTPS):
  winget install --id Cloudflare.cloudflared
  # atau unduh: https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/

ngrok (perlu akun gratis + authtoken):
  winget install --id Ngrok.Ngrok
  ngrok config add-authtoken <token>

Sesudah terpasang, jalankan lagi: bash docs/tools/tunnel.sh
EOF
