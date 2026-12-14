<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>{{ $purpose === 'reset' ? 'Kode Atur Ulang Kata Sandi' : 'Kode Verifikasi' }} Nutridiet</title>
</head>
<body style="margin:0; padding:0; background:#f4f6f5;">
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f4f6f5; padding:28px 12px;">
        <tr>
            <td align="center">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:520px; background:#ffffff; border-radius:16px; border:1px solid #e3e8e5; font-family: -apple-system, 'Segoe UI', Arial, sans-serif;">
                    <tr>
                        <td style="padding:28px 28px 8px;">
                            <p style="margin:0; font-size:15px; font-weight:700; color:#1f6b3a; letter-spacing:0.5px;">NUTRIDIET</p>
                        </td>
                    </tr>
                    <tr>
                        <td style="padding:8px 28px 0;">
                            <h1 style="margin:0; font-size:21px; line-height:1.3; color:#16221c;">
                                {{ $purpose === 'reset' ? 'Atur ulang kata sandi' : ($purpose === 'profile' ? 'Perubahan data pribadi' : 'Verifikasi pendaftaran') }}
                            </h1>
                        </td>
                    </tr>
                    <tr>
                        <td style="padding:12px 28px 0; font-size:15px; line-height:1.6; color:#4a5750;">
                            <p style="margin:0 0 10px;">Halo {{ $name }},</p>
                            <p style="margin:0;">
                                @if ($purpose === 'reset')
                                    Kami menerima permintaan untuk mengatur ulang kata sandi akun Nutridiet kamu. Masukkan kode di bawah pada aplikasi:
                                @else
                                    Terima kasih sudah mendaftar di Nutridiet. Masukkan kode di bawah pada aplikasi untuk menyelesaikan pendaftaran:
                                @endif
                            </p>
                        </td>
                    </tr>
                    <tr>
                        <td style="padding:22px 28px;">
                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#eef7f1; border-radius:12px; border:1px solid #cfe7d8;">
                                <tr>
                                    <td align="center" style="padding:18px 10px;">
                                        <p style="margin:0 0 6px; font-size:11px; letter-spacing:2px; color:#5b7a67; font-weight:700;">KODE VERIFIKASI</p>
                                        <p style="margin:0; font-family: 'Courier New', Courier, monospace; font-size:34px; font-weight:700; letter-spacing:9px; color:#14512c;">
                                            {{ $code }}
                                        </p>
                                    </td>
                                </tr>
                            </table>
                        </td>
                    </tr>
                    <tr>
                        <td style="padding:0 28px; font-size:14px; line-height:1.6; color:#4a5750;">
                            <p style="margin:0 0 8px;">Kode ini <strong>berlaku 5 menit</strong> dan hanya bisa dipakai satu kali.</p>
                            <p style="margin:0 0 8px;">Demi keamanan, <strong>jangan bagikan kode ini</strong> kepada siapa pun, termasuk yang mengaku dari Nutridiet.</p>
                        </td>
                    </tr>
                    <tr>
                        <td style="padding:22px 28px 26px;">
                            <hr style="border:none; border-top:1px solid #e3e8e5; margin:0 0 14px;">
                            <p style="margin:0; font-size:12px; line-height:1.6; color:#8a9791;">
                                Kalau kamu tidak meminta kode ini, abaikan saja email ini — akunmu tetap aman.
                            </p>
                            <p style="margin:8px 0 0; font-size:12px; line-height:1.6; color:#8a9791;">
                                Email otomatis dari Nutridiet. Dikirim ke {{ $email ?? '' }}
                            </p>
                        </td>
                    </tr>
                </table>
            </td>
        </tr>
    </table>
</body>
</html>
