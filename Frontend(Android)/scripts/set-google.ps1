# Memasang Google OAuth Client ID tanpa Git Bash (dipanggil oleh set-google.cmd).
# Menerima dua bentuk masukan:
#   - path ke google-services.json  (jalur Firebase)
#   - string Client ID  ....apps.googleusercontent.com
param(
    # Catatan: JANGAN memakai nama $Input - itu variabel otomatis PowerShell.
    [Parameter(Mandatory = $true)][string]$Source,
    [Parameter(Mandatory = $true)][string]$Backend
)

$ErrorActionPreference = 'Stop'

function Write-Step([string]$Text) { Write-Host "  $Text" }

$envFile = Join-Path $Backend '.env'
if (-not (Test-Path $envFile)) {
    Write-Host "File .env backend tidak ditemukan di: $Backend" -ForegroundColor Red
    exit 1
}

$clientId = $null

if ($Source -like '*.json') {
    if (-not (Test-Path $Source)) {
        Write-Host "File tidak ditemukan: $Source" -ForegroundColor Red
        exit 1
    }
    $json = Get-Content -Raw -Path $Source | ConvertFrom-Json
    $project = $json.project_info.project_id
    $package = 'com.example.nutridietapp'
    $appFound = $false
    $hasFingerprint = $false
    foreach ($client in $json.client) {
        if ($client.client_info.android_client_info.package_name -ne $package) { continue }
        $appFound = $true
        if ($client.client_info.android_client_info.certificate_hash) { $hasFingerprint = $true }
        foreach ($oc in $client.oauth_client) {
            if ($oc.client_type -eq 3) { $clientId = $oc.client_id; break }
        }
    }
    if (-not $hasFingerprint) {
        Write-Host "PERINGATAN: SHA-1 aplikasi belum terdaftar di project ini." -ForegroundColor Yellow
        Write-Host "  Tanpa itu, pemilih akun Google akan gagal ('Cannot find a matching credential')."
        Write-Host "  Firebase Console > Project settings > Your apps > Add fingerprint >"
        Write-Host "  E1:29:BE:8A:73:4D:4A:3F:02:34:6D:02:16:20:EE:F5:98:4B:05:6A"
        Write-Host ""
    }
    if (-not $appFound) {
        Write-Host "google-services.json tidak berisi app dengan package $package" -ForegroundColor Red
        exit 1
    }
    if (-not $clientId) {
        Write-Host "Project $project belum mengaktifkan Google." -ForegroundColor Red
        Write-Host "Langkahnya (2 menit):"
        Write-Host "  1. Firebase Console > Build > Authentication > Get started"
        Write-Host "  2. Sign-in method > Google > Enable > pilih support email > Save"
        Write-Host "  3. Project settings > Your apps > Add fingerprint > SHA-1 di bawah"
        Write-Host "     E1:29:BE:8A:73:4D:4A:3F:02:34:6D:02:16:20:EE:F5:98:4B:05:6A"
        Write-Host "  4. Unduh ulang google-services.json, lalu jalankan skrip ini lagi"
        Write-Host ""
        Write-Host "  (atau salin 'Web client (auto created by Google Service)' dari"
        Write-Host "   Google Cloud Console > Credentials, lalu: scripts\set-google.cmd <CLIENT_ID>)"
        exit 1
    }
    Write-Host "Project Firebase : $project"
} else {
    $clientId = $Source.Trim()
}

if ($clientId -notlike '*.apps.googleusercontent.com') {
    Write-Host "Client ID tidak sah: $clientId" -ForegroundColor Red
    Write-Host "Harus berakhir dengan .apps.googleusercontent.com"
    exit 1
}

# Tulis ke .env (ganti baris yang ada, atau tambahkan di akhir).
$lines = Get-Content -Path $envFile
$written = $false
$out = foreach ($line in $lines) {
    if ($line -match '^GOOGLE_WEB_CLIENT_ID=') {
        $written = $true
        "GOOGLE_WEB_CLIENT_ID=$clientId"
    } else { $line }
}
if (-not $written) { $out = @($out) + "GOOGLE_WEB_CLIENT_ID=$clientId" }
Set-Content -Path $envFile -Value $out -Encoding UTF8
Write-Step "GOOGLE_WEB_CLIENT_ID ditulis ke .env"

# Bersihkan cache konfigurasi supaya Laravel membaca .env terbaru.
$php = Get-Command php -ErrorAction SilentlyContinue
if ($php) {
    Push-Location $Backend
    & php artisan config:clear 2>&1 | Out-Null
    Pop-Location
    Write-Step "php artisan config:clear dijalankan"
} else {
    $cache = Join-Path $Backend 'bootstrap\cache\config.php'
    if (Test-Path $cache) { Remove-Item $cache -Force; Write-Step "bootstrap/cache/config.php dihapus (php tidak ada di PATH)" }
    else { Write-Step "php tidak ada di PATH, cache konfigurasi memang tidak dipakai" }
}

# Bukti: apa yang akan dibaca aplikasi.
Write-Host ""
Write-Host "Jawaban GET /api/config:" -ForegroundColor Cyan
try {
    $cfg = Invoke-RestMethod -Uri 'http://127.0.0.1:8000/api/config' -TimeoutSec 6
    $cfg | ConvertTo-Json -Compress
    if ($cfg.google_client_id -eq $clientId) {
        Write-Host ""
        Write-Host "OK. Buka aplikasi > Masuk > 'Lanjutkan dengan Google'." -ForegroundColor Green
    } else {
        Write-Host ""
        Write-Host "Server belum memakai Client ID baru. Pastikan backend jalan, lalu ulangi." -ForegroundColor Yellow
    }
} catch {
    Write-Host "(server tidak menjawab di 127.0.0.1:8000 - jalankan backend dulu: php artisan serve)" -ForegroundColor Yellow
}
