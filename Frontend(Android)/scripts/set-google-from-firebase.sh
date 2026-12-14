#!/usr/bin/env bash
# Jalur Firebase: membaca google-services.json lalu mengambil Web Client ID
# (client_type = 3) yang dibuat Firebase untuk login Google.
#
# Client ID itu SAMA jenisnya dengan "OAuth client ID → Web application" di Google Cloud —
# jadi aplikasi tidak butuh SDK Firebase dan tidak perlu build ulang.
#
# Pakai:
#   bash scripts/set-google-from-firebase.sh ~/Downloads/google-services.json
set -u

FILE="${1:-}"
if [ -z "$FILE" ] || [ ! -f "$FILE" ]; then
  echo "Pemakaian: bash scripts/set-google-from-firebase.sh path/google-services.json" >&2
  echo "Unduh dari Firebase Console → Project settings → Your apps → google-services.json" >&2
  exit 1
fi

CID=$(python - "$FILE" <<'PY'
import json, sys
try:
    data = json.load(open(sys.argv[1], encoding='utf-8'))
except Exception as exc:
    print('ERROR|file bukan JSON yang sah: %s' % exc)
    raise SystemExit(0)

project = data.get('project_info', {}).get('project_id', '?')
wanted = 'com.example.nutridietapp'
found_app = None
web_cid = None

for client in data.get('client', []):
    pkg = client.get('client_info', {}).get('android_client_info', {}).get('package_name')
    if pkg != wanted:
        continue
    found_app = pkg
    for oc in client.get('oauth_client', []):
        if oc.get('client_type') == 3:
            web_cid = oc.get('client_id')
            break

if found_app is None:
    print('ERROR|google-services.json tidak berisi app dengan package %s' % wanted)
elif not web_cid:
    print('ERROR|project %s belum mengaktifkan Google di Authentication > Sign-in method' % project)
else:
    print('OK|%s|%s' % (project, web_cid))
PY
)

case "$CID" in
  OK\|*) ;;
  *)
    echo "${CID#ERROR|}" >&2
    echo >&2
    echo "Di Firebase Console: Authentication → Sign-in method → Google → Enable." >&2
    echo "Lalu unduh ulang google-services.json dan jalankan skrip ini sekali lagi." >&2
    exit 1
    ;;
esac

PROJECT="${CID#OK|}"
PROJECT="${PROJECT%%|*}"
WEB="${CID##*|}"

echo "Project Firebase : $PROJECT"
echo "Web Client ID    : $WEB"
echo

HERE="$(cd "$(dirname "$0")" && pwd)"
bash "$HERE/set-google-client.sh" "$WEB"
