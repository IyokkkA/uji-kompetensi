NUTRIDIET

{{ $purpose === 'reset' ? 'Atur ulang kata sandi' : ($purpose === 'profile' ? 'Perubahan data pribadi' : 'Verifikasi pendaftaran') }}

Halo {{ $name }},

@if ($purpose === 'reset')
Kami menerima permintaan untuk mengatur ulang kata sandi akun Nutridiet kamu.
Masukkan kode berikut pada aplikasi:
@else
Terima kasih sudah mendaftar di Nutridiet. Masukkan kode berikut pada aplikasi
untuk menyelesaikan pendaftaran:
@endif

    KODE VERIFIKASI: {{ $code }}

Kode ini berlaku 5 menit dan hanya bisa dipakai satu kali.
Demi keamanan, jangan bagikan kode ini kepada siapa pun.

Kalau kamu tidak meminta kode ini, abaikan saja email ini - akunmu tetap aman.

--
Email otomatis dari Nutridiet.
