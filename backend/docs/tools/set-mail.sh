#!/usr/bin/env bash
# Menyimpan App Password Gmail untuk pengirim OTP Nutridiet, lalu menguji kirim.
#
#   bash docs/tools/set-mail.sh
#
# Kenapa App Password, bukan kata sandi akun biasa?
#   Gmail mematikan "akses aplikasi kurang aman", jadi SMTP hanya menerima
#   App Password 16 huruf yang dibuat setelah verifikasi 2 langkah aktif:
#   https://myaccount.google.com/apppasswords
#
# Kata sandi diketik langsung di terminal ini (tidak ditampilkan, tidak masuk
# riwayat shell, tidak dikirim ke mana pun selain server SMTP Google).

set -uo pipefail

BACKEND="${BACKEND_DIR:-D:/uji kompetensi/backend(laravel)/nutridiet-admin}"
SENDER="${MAIL_SENDER:-nutridiet.official@gmail.com}"

cd "$BACKEND" || { echo "Folder backend tidak ditemukan: $BACKEND"; exit 1; }

echo "Pengirim OTP : $SENDER"
echo "Berkas       : $BACKEND/.env"
echo
echo "Buat App Password di https://myaccount.google.com/apppasswords"
echo "(butuh verifikasi 2 langkah aktif di akun tersebut)."
echo

printf 'Tempel App Password (16 huruf, spasi boleh): '
IFS= read -rs APP_PASS
echo
APP_PASS=$(printf '%s' "$APP_PASS" | tr -d ' \t\r\n')

if [ ${#APP_PASS} -ne 16 ]; then
  echo "Panjang yang dimasukkan ${#APP_PASS} karakter, seharusnya 16. Dibatalkan."
  exit 1
fi

# Nama backup sengaja memakai pola .env.bak* yang sudah masuk .gitignore,
# supaya salinan berisi sandi tidak pernah ikut ter-commit.
cp .env ".env.bak-$(date +%Y%m%d-%H%M%S)"

php -r '
$path = ".env";
$s = file_get_contents($path);
$set = function (string $s, string $k, string $v): string {
    $line = $k . "=" . $v;
    return preg_match("/^" . preg_quote($k, "/") . "=.*$/m", $s)
        ? preg_replace("/^" . preg_quote($k, "/") . "=.*$/m", $line, $s)
        : rtrim($s) . "\n" . $line . "\n";
};
$s = $set($s, "MAIL_MAILER", "smtp");
$s = $set($s, "MAIL_SCHEME", "smtp");
$s = $set($s, "MAIL_HOST", "smtp.gmail.com");
$s = $set($s, "MAIL_PORT", "587");
$s = $set($s, "MAIL_USERNAME", $argv[1]);
$s = $set($s, "MAIL_PASSWORD", $argv[2]);
$s = $set($s, "MAIL_FROM_ADDRESS", "\"" . $argv[1] . "\"");
$s = $set($s, "MAIL_FROM_NAME", "\"Nutridiet Official\"");
$s = $set($s, "MAIL_TIMEOUT", "20");
file_put_contents($path, $s);
' "$SENDER" "$APP_PASS"

unset APP_PASS
php artisan config:clear >/dev/null 2>&1
echo
echo "Tersimpan. Mengirim email percobaan ke $SENDER ..."
php artisan mail:test "$SENDER"
