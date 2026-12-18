<?php

namespace App\Support;

/**
 * Daftar paket langganan Nutridiet.
 *
 * Harga ditulis di satu tempat supaya aplikasi, halaman admin, dan pesanan selalu
 * memakai angka yang sama. Tidak ada pembayaran otomatis di sini: pesanan masuk
 * sebagai `pending` dan admin mengonfirmasi setelah pembayaran diterima.
 */
class Plans
{
    public const CODE_MONTHLY = 'premium_monthly';
    public const CODE_YEARLY = 'premium_yearly';

    public static function all(): array
    {
        return [
            [
                'code' => self::CODE_MONTHLY,
                'name' => 'Premium Bulanan',
                'amount' => 29000,
                'months' => 1,
                'note' => 'Ditagih setiap bulan, bisa berhenti kapan saja.',
            ],
            [
                'code' => self::CODE_YEARLY,
                'name' => 'Premium Tahunan',
                'amount' => 249000,
                'months' => 12,
                'note' => 'Lebih hemat: setara Rp20.750 per bulan.',
            ],
        ];
    }

    public static function find(string $code): ?array
    {
        foreach (self::all() as $plan) {
            if ($plan['code'] === $code) {
                return $plan;
            }
        }

        return null;
    }

    /** Fitur yang terbuka untuk akun premium. */
    public static function benefits(): array
    {
        return [
            ['title' => 'NutriCoach', 'detail' => 'Tanya jawab gizi yang menjawab pakai angka catatanmu sendiri.'],
            ['title' => 'Analisis 90 hari', 'detail' => 'Tren berat, kalori, dan air sampai tiga bulan ke belakang.'],
            ['title' => 'Ekspor riwayat', 'detail' => 'Unduh seluruh catatan makanan dan berat sebagai CSV.'],
            ['title' => 'Target makro presisi', 'detail' => 'Bagi protein/karbo/lemak sesuai jadwal latihanmu, bukan hanya persen.'],
        ];
    }

    public static function isPremium(?\App\Models\User $user): bool
    {
        if (! $user || $user->plan !== 'premium') {
            return false;
        }

        return $user->premium_until === null || $user->premium_until->isFuture();
    }

    /**
     * Mengaktifkan paket untuk pesanan yang sudah dibayar.
     *
     * Dipakai dua jalur: admin menekan "Setujui" di panel, dan webhook Xendit setelah
     * settlement. Satu implementasi supaya masa aktifnya tidak pernah berbeda.
     */
    public static function activate(\App\Models\PlanOrder $order): ?\App\Models\User
    {
        // Idempotent: webhook bisa datang lebih dari sekali (settlement + capture).
        if ($order->status === 'approved') {
            return $order->user;
        }

        $plan = self::find($order->plan_code);
        $months = $plan['months'] ?? 1;

        $user = $order->user;
        if (! $user) {
            return null;
        }

        $start = ($user->premium_until && $user->premium_until->isFuture())
            ? $user->premium_until
            : now();

        $user->update([
            'plan' => 'premium',
            'premium_until' => $start->copy()->addMonths($months),
        ]);

        $order->update([
            'status' => 'approved',
            'decided_at' => now(),
            'paid_at' => now(),
        ]);

        return $user->fresh();
    }
}
