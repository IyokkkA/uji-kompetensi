<?php

return [

    /*
    |--------------------------------------------------------------------------
    | Third Party Services
    |--------------------------------------------------------------------------
    |
    | This file is for storing the credentials for third party services such
    | as Mailgun, Postmark, AWS and more. This file provides the de facto
    | location for this type of information, allowing packages to have
    | a conventional file to locate the various service credentials.
    |
    */

    'google' => [
        'web_client_id' => env('GOOGLE_WEB_CLIENT_ID'),
        'android_client_id' => env('GOOGLE_ANDROID_CLIENT_ID'),
    ],

    'postmark' => [
        'key' => env('POSTMARK_API_KEY'),
    ],

    'resend' => [
        'key' => env('RESEND_API_KEY'),
    ],

    'ses' => [
        'key' => env('AWS_ACCESS_KEY_ID'),
        'secret' => env('AWS_SECRET_ACCESS_KEY'),
        'region' => env('AWS_DEFAULT_REGION', 'us-east-1'),
    ],

    'slack' => [
        'notifications' => [
            'bot_user_oauth_token' => env('SLACK_BOT_USER_OAUTH_TOKEN'),
            'channel' => env('SLACK_BOT_USER_DEFAULT_CHANNEL'),
        ],
    ],

    /*
    | Platform aktivitas. Client id/secret dibuat di dashboard masing-masing platform
    | dan HANYA disimpan di server (jangan pernah ditaruh di aplikasi Android).
    | Isi lewat docs/tools/set-integrations.sh.
    */
    'strava' => [
        'client_id' => env('STRAVA_CLIENT_ID'),
        'client_secret' => env('STRAVA_CLIENT_SECRET'),
        'redirect' => env('STRAVA_REDIRECT_URI'),
    ],

    'googlefit' => [
        'client_id' => env('GOOGLEFIT_CLIENT_ID'),
        'client_secret' => env('GOOGLEFIT_CLIENT_SECRET'),
        'redirect' => env('GOOGLEFIT_REDIRECT_URI'),
    ],

    //
    // Xendit Invoice. Secret key dan callback token HANYA ada di .env; keduanya tidak
    // pernah dikirim ke aplikasi (aplikasi cukup membuka `invoice_url`).
    //
    // Sandbox dan production memakai host yang sama (api.xendit.co); kuncinya yang
    // menentukan mode. Secret key sandbox berakhiran `_development_...`.
    //
    //
    // Mode CAPTCHA aktif: puzzle (bawaan) | turnstile | recaptcha.
    'captcha' => [
        'mode' => env('CAPTCHA_MODE', 'puzzle'),
    ],

    // Cloudflare Turnstile. Secret hanya di server.
    'turnstile' => [
        'site_key' => env('TURNSTILE_SITE_KEY'),
        'secret_key' => env('TURNSTILE_SECRET_KEY'),
    ],

    // Google reCAPTCHA (opsional). Selama kunci kosong, pendaftaran memakai CAPTCHA
    // puzzle buatan server sendiri (lihat App\Support\Captcha).
    //
    'recaptcha' => [
        'site_key' => env('RECAPTCHA_SITE_KEY'),
        'secret_key' => env('RECAPTCHA_SECRET_KEY'),
    ],

    //
    // Pilihan gateway: `xendit` (sungguhan, lihat blok di bawah) atau `dummy`
    // (halaman pembayaran simulasi milik server sendiri, untuk demo tanpa callback
    // dan tanpa uang). `dummy` selalu ditolak kalau APP_ENV=production.
    //
    'payment' => [
        'driver' => env('PAYMENT_DRIVER', 'xendit'),
        // PIN yang harus diketik di halaman simulasi sebelum pembayaran dianggap lunas.
        // Hanya dipakai mode dummy; nilai bawaan 123456 supaya demo tidak pernah gagal.
        'dummy_pin' => env('PAYMENT_DUMMY_PIN', '123456'),
    ],

    'xendit' => [
        'secret_key' => env('XENDIT_SECRET_KEY'),
        // Token verifikasi webhook: dashboard Xendit -> Settings -> Webhooks -> Verification Token.
        'callback_token' => env('XENDIT_CALLBACK_TOKEN'),
        // Umur halaman pembayaran (detik). Bawaan 24 jam.
        'invoice_duration' => (int) env('XENDIT_INVOICE_DURATION', 86400),
        // Batasi kanal (mis. SHOPEEPAY,OVO,DANA). Kosong = semua kanal akun Xendit.
        'payment_methods' => env('XENDIT_PAYMENT_METHODS', ''),
    ],

];
