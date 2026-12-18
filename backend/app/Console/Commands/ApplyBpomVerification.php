<?php

namespace App\Console\Commands;

use App\Models\Food;
use Illuminate\Console\Command;
use Illuminate\Support\Carbon;

/**
 * Menempelkan hasil pencocokan BPOM ke tabel `foods`.
 *
 * Hanya status "terverifikasi" yang dipakai: artinya nomor izin yang kita punya
 * **sama persis** dengan nomor di database resmi BPOM. Hasil "dikoreksi" sengaja
 * tidak dipakai karena pencocokan nama bisa mengambil produk lain yang mirip.
 */
class ApplyBpomVerification extends Command
{
    protected $signature = 'foods:apply-bpom {file=storage/app/bpom-verified.json}';
    protected $description = 'Tandai produk yang nomor izinnya cocok dengan database resmi BPOM';

    public function handle(): int
    {
        $path = $this->argument('file');
        if (! is_file($path)) {
            $this->error("Berkas tidak ditemukan: {$path}");

            return self::FAILURE;
        }

        $items = json_decode(file_get_contents($path), true) ?: [];
        $applied = 0;

        foreach ($items as $item) {
            if (($item['bpom_status'] ?? '') !== 'terverifikasi') {
                continue;
            }

            $name = html_entity_decode(trim($item['name'] ?? ''), ENT_QUOTES, 'UTF-8');
            $food = Food::whereRaw('LOWER(name) = ?', [mb_strtolower($name)])->first();
            if (! $food) {
                continue;
            }

            $register = $item['bpom_register'] ?? null;
            if (! $register) {
                continue;
            }

            $expired = $item['bpom_valid_until'] ?? null;

            // Kalau BPOM mencantumkan isi kemasan, pakai angka itu untuk porsi kemasan.
            $packageLabel = $food->package_label;
            $pkg = (string) ($item['bpom_package'] ?? '');
            if (preg_match('/\((\d+(?:[.,]\d+)?)\s*(g|ml|mL|kg|l)/i', $pkg, $m)) {
                $value = (float) str_replace(',', '.', $m[1]);
                $unit = strtolower($m[2]);
                if ($unit === 'kg') { $value *= 1000; $unit = 'g'; }
                if ($unit === 'l') { $value *= 1000; $unit = 'ml'; }
                $word = $food->package_label
                    ? preg_replace('/^1\s+(\S+).*$/u', '$1', $food->package_label)
                    : 'bungkus';
                if ($value >= 1) {
                    $packageLabel = sprintf('1 %s (%s %s)', $word, rtrim(rtrim(number_format($value, 1, ',', ''), '0'), ','), $unit);
                }
            }

            $food->forceFill([
                'package_label' => $packageLabel,
                'package_code' => 'BPOM RI ' . $register,
                'package_code_type' => 'bpom',
                'package_registrar' => mb_substr((string) ($item['bpom_registrar'] ?? ''), 0, 160) ?: null,
                'package_valid_until' => $expired ? Carbon::parse($expired)->toDateString() : null,
                'package_verified_at' => now(),
                'description' => trim(($food->description ? $food->description . ' | ' : '')
                    . 'Nomor izin cocok dengan database resmi BPOM'
                    . (! empty($item['bpom_name']) ? ' (nama terdaftar: ' . $item['bpom_name'] . ')' : '')),
            ])->saveQuietly();

            $applied++;
            $this->line('  OK ' . str_pad($register, 18) . $food->name);
        }

        $this->info("Produk dengan nomor izin terverifikasi BPOM: {$applied}");
        $this->info('Total kemasan: ' . Food::where('is_packaged', true)->count()
            . ' · terverifikasi: ' . Food::whereNotNull('package_verified_at')->count());

        return self::SUCCESS;
    }
}
