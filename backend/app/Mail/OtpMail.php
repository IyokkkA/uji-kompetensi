<?php

namespace App\Mail;

use Illuminate\Bus\Queueable;
use Illuminate\Mail\Mailable;
use Illuminate\Mail\Mailables\Content;
use Illuminate\Mail\Mailables\Envelope;
use Illuminate\Queue\SerializesModels;

/**
 * Email kode verifikasi 6 digit.
 *
 * Dikirim sebagai HTML + teks biasa. Versi teks penting: email yang hanya punya
 * HTML lebih sering dianggap spam oleh Gmail.
 */
class OtpMail extends Mailable
{
    use Queueable, SerializesModels;

    public function __construct(
        public string $code,
        public string $purpose,
        public string $name = 'Sahabat Nutridiet',
        public ?string $email = null,
    ) {}

    public function envelope(): Envelope
    {
        return new Envelope(
            subject: match ($this->purpose) {
                'reset' => 'Kode Atur Ulang Kata Sandi Nutridiet',
                'profile' => 'Kode Verifikasi Perubahan Data Pribadi Nutridiet',
                default => 'Kode Verifikasi Pendaftaran Nutridiet',
            },
        );
    }

    public function content(): Content
    {
        return new Content(
            view: 'emails.otp',
            text: 'emails.otp-text',
            with: [
                'code' => $this->code,
                'purpose' => $this->purpose,
                'name' => $this->name,
                'email' => $this->email,
            ],
        );
    }
}
