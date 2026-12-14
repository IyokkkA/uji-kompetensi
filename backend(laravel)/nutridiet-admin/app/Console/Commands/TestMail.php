<?php

namespace App\Console\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\Mail;
use Throwable;

/**
 * Menguji pengiriman email sungguhan lewat konfigurasi SMTP di .env.
 *
 *   php artisan mail:test orang@contoh.com
 *
 * Menampilkan pengaturan yang dipakai (kata sandi hanya jumlah karakternya),
 * lalu menerjemahkan error SMTP yang umum (Gmail) menjadi langkah perbaikan.
 */
class TestMail extends Command
{
    protected $signature = 'mail:test {to : Alamat tujuan percobaan}';

    protected $description = 'Kirim email percobaan dan jelaskan bila SMTP gagal';

    public function handle(): int
    {
        $cfg = config('mail.mailers.smtp');
        $from = config('mail.from');

        $this->line('<info>Konfigurasi SMTP</info>');
        $this->line('  mailer   : '.config('mail.default'));
        $this->line('  host     : '.($cfg['host'] ?? '-').':'.($cfg['port'] ?? '-'));
        $this->line('  scheme   : '.($cfg['scheme'] ?? '(kosong)'));
        $this->line('  username : '.($cfg['username'] ?? '(kosong)'));
        $this->line('  password : '.(empty($cfg['password'])
            ? '<error>KOSONG</error>'
            : strlen((string) $cfg['password']).' karakter'));
        $this->line('  from     : '.($from['address'] ?? '-').' ('.($from['name'] ?? '-').')');
        $this->newLine();

        if (empty($cfg['username']) || empty($cfg['password'])) {
            $this->error('MAIL_USERNAME atau MAIL_PASSWORD masih kosong - Gmail menolak kirim tanpa keduanya.');
            $this->line('Isi dulu: bash docs/tools/set-mail.sh   (atau tempel App Password ke .env)');

            return self::FAILURE;
        }

        try {
            Mail::raw(
                "Ini email percobaan dari Nutridiet.\n\nKalau kamu menerima pesan ini, pengiriman OTP sudah bekerja.",
                function ($message) {
                    $message->to($this->argument('to'))
                        ->subject('Percobaan Email Nutridiet');
                }
            );
        } catch (Throwable $e) {
            $this->error('Gagal mengirim: '.$e->getMessage());
            $this->newLine();
            $this->explain($e->getMessage());

            return self::FAILURE;
        }

        $this->info('Berhasil dikirim ke '.$this->argument('to').'. Periksa kotak masuk (dan folder Spam).');

        return self::SUCCESS;
    }

    /** Petunjuk untuk error SMTP yang paling sering muncul dengan Gmail. */
    private function explain(string $message): void
    {
        $lower = strtolower($message);

        $hints = match (true) {
            str_contains($lower, 'username and password not accepted'),
            str_contains($lower, '535'),
            str_contains($lower, 'authentication') => [
                'Kata sandi ditolak Gmail.',
                'Gmail tidak menerima kata sandi akun biasa untuk SMTP. Butuh App Password:',
                '  1. Aktifkan verifikasi 2 langkah di akun nutridiet.official@gmail.com',
                '  2. Buka https://myaccount.google.com/apppasswords',
                '  3. Buat App Password (16 huruf), lalu jalankan: bash docs/tools/set-mail.sh',
            ],
            str_contains($lower, 'from address'),
            str_contains($lower, '550'),
            str_contains($lower, '553') => [
                'Alamat pengirim ditolak server.',
                'MAIL_FROM_ADDRESS harus sama dengan akun Gmail yang dipakai login, atau alias',
                'yang sudah diverifikasi di Gmail (Settings > Accounts > Send mail as).',
            ],
            str_contains($lower, 'timed out'),
            str_contains($lower, 'connection'),
            str_contains($lower, 'refused') => [
                'Tidak bisa menyambung ke server SMTP.',
                'Cek koneksi/port: 587 dengan MAIL_SCHEME=smtp, atau 465 dengan MAIL_SCHEME=smtps.',
                'Jaringan kampus/kantor kadang memblokir port 587.',
            ],
            default => [
                'Periksa MAIL_HOST, MAIL_PORT, MAIL_SCHEME, MAIL_USERNAME, MAIL_PASSWORD di .env',
                'lalu jalankan: php artisan config:clear',
            ],
        };

        foreach ($hints as $line) {
            $this->line('  '.$line);
        }
    }
}
