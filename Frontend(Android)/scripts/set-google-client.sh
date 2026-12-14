#!/usr/bin/env bash
# Memasang Google OAuth Web Client ID ke backend, lalu membuktikan bahwa aplikasi
# akan menerimanya lewat GET /api/config (aplikasi tidak perlu di-build ulang).
#
# Pakai:
#   bash scripts/set-google-client.sh 1234567890-abc.apps.googleusercontent.com
#   bash scripts/set-google-client.sh --check
set -u

BACKEND="$(cd "$(dirname "$0")/../../backend(laravel)/nutridiet-admin" 2>/dev/null && pwd)"
if [ -z "${BACKEND:-}" ] || [ ! -f "$BACKEND/.env" ]; then
  echo "Folder backend tidak ditemukan. Jalankan skrip ini dari folder Frontend(Android)." >&2
  exit 1
fi

ENV_FILE="$BACKEND/.env"
ID="${1:-}"

if [ "$ID" = "--check" ] || [ -z "$ID" ]; then
  echo "Client ID aktif di server:"
  curl -s -m 5 http://127.0.0.1:8000/api/config || echo "(server tidak menjawab)"
  echo
  echo "Cara mengisi: bash scripts/set-google-client.sh <CLIENT_ID>"
  exit 0
fi

case "$ID" in
  *.apps.googleusercontent.com) ;;
  *) echo "Client ID harus berakhiran .apps.googleusercontent.com" >&2; exit 1 ;;
esac

python - "$ENV_FILE" "$ID" <<'PY'
import io, re, sys
path, cid = sys.argv[1], sys.argv[2]
s = io.open(path, encoding='utf-8').read()
if re.search(r'(?m)^GOOGLE_WEB_CLIENT_ID=', s):
    s = re.sub(r'(?m)^GOOGLE_WEB_CLIENT_ID=.*$', 'GOOGLE_WEB_CLIENT_ID=' + cid, s, count=1)
else:
    s += '\nGOOGLE_WEB_CLIENT_ID=' + cid + '\n'
io.open(path, 'w', encoding='utf-8').write(s)
print('GOOGLE_WEB_CLIENT_ID ditulis ke .env')
PY

( cd "$BACKEND" && php artisan config:clear >/dev/null 2>&1 )

echo
echo "Jawaban GET /api/config sesudah diisi:"
curl -s -m 5 http://127.0.0.1:8000/api/config
echo
echo
echo "Buka aplikasi -> layar Masuk -> tombol 'Lanjutkan dengan Google' sekarang aktif."
