<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>{{ $ok ? 'Berhasil' : 'Gagal' }} — Nutridiet</title>
    <style>
        body { font-family: system-ui, sans-serif; background: #F5FBF5; color: #14281A;
               display: flex; align-items: center; justify-content: center; height: 100vh; margin: 0; }
        .card { background: #fff; border-radius: 20px; padding: 28px 24px; max-width: 380px;
                box-shadow: 0 12px 32px rgba(13,99,27,.12); text-align: center; }
        .mark { font-size: 44px; }
        h1 { font-size: 20px; margin: 8px 0 6px; }
        p { color: #4A5A50; font-size: 14px; line-height: 1.5; margin: 0 0 18px; }
        a.btn { display: block; background: #0D631B; color: #fff; text-decoration: none;
                padding: 14px; border-radius: 14px; font-weight: 700; }
    </style>
</head>
<body>
    <div class="card">
        <div class="mark">{{ $ok ? '✅' : '⚠️' }}</div>
        <h1>{{ $ok ? 'Tersambung' : 'Tidak tersambung' }}</h1>
        <p>{{ $message }}</p>
        <a class="btn" href="nutridiet://integrations">Kembali ke Nutridiet</a>
    </div>
</body>
</html>
