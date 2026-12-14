#!/usr/bin/env bash
# Mengatur pengiriman email OTP Nutridiet lewat Gmail SMTP.
#
# Pakai:
#   bash docs/tools/set-smtp.sh alamat@gmail.com "app-password-16-huruf"
#
# App password dibuat di https://myaccount.google.com/apppasswords
# (akun Google harus sudah mengaktifkan verifikasi 2 langkah).
set -euo pipefail

EMAIL="${1:-}"
PASS="${2:-}"
BACKEND="D:/uji kompetensi/backend(laravel)/nutridiet-admin"

if [ -z "$EMAIL" ] || [ -z "$PASS" ]; then
  echo "Pemakaian: bash docs/tools/set-smtp.sh alamat@gmail.com \"app-password\""
  exit 1
fi

# App password Gmail boleh ditulis dengan spasi; SMTP tidak menerima spasi.
PASS_CLEAN="$(printf '%s' "$PASS" | tr -d ' ')"

cd "$BACKEND"

cp .env ".env.bak.$(date +%Y%m%d%H%M%S)"

python - "$EMAIL" "$PASS_CLEAN" <<'PY'
import io, re, sys
email, password = sys.argv[1], sys.argv[2]
path = '.env'
s = io.open(path, encoding='utf-8').read()

values = {
    'MAIL_MAILER': 'smtp',
    'MAIL_SCHEME': 'null',
    'MAIL_HOST': 'smtp.gmail.com',
    'MAIL_PORT': '587',
    'MAIL_USERNAME': email,
    'MAIL_PASSWORD': '"%s"' % password,
    'MAIL_ENCRYPTION': 'tls',
    'MAIL_FROM_ADDRESS': '"%s"' % email,
    'MAIL_FROM_NAME': '"Nutridiet"',
    'APP_URL': 'http://127.0.0.1:8000',
}

for key, val in values.items():
    line = '%s=%s' % (key, val)
    if re.search(r'^%s=' % key, s, flags=re.M):
        s = re.sub(r'^%s=.*$' % key, line, s, count=1, flags=re.M)
    else:
        s = s.rstrip('\n') + '\n' + line + '\n'

io.open(path, 'w', encoding='utf-8').write(s)
print('  .env diperbarui: MAIL_MAILER=smtp, host smtp.gmail.com:587, dari %s' % email)
PY

php artisan config:clear >/dev/null
php artisan cache:clear >/dev/null 2>&1 || true

echo "  Mengirim email percobaan ke $EMAIL ..."
php artisan tinker --execute="
try {
    Illuminate\Support\Facades\Mail::raw('Tes pengaturan email Nutridiet. Kalau pesan ini masuk, OTP akan terkirim normal.', function (\$m) {
        \$m->to('$EMAIL')->subject('Tes email Nutridiet');
    });
    echo 'BERHASIL: email tes terkirim.'.PHP_EOL;
} catch (\Throwable \$e) {
    echo 'GAGAL: '.\$e->getMessage().PHP_EOL;
}
"
