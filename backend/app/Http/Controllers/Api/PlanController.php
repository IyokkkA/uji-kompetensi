<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\PlanOrder;
use App\Support\Payment;
use App\Support\Plans;
use App\Support\Xendit;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Log;

/**
 * Status langganan akun dan pengajuan paket premium.
 *
 * Alurnya sengaja jujur: aplikasi membuat PESANAN (pending), lalu gateway yang
 * memverifikasi pembayaran (webhook Xendit atau PIN di halaman simulasi) dan paket
 * langsung aktif. Tidak ada tombol "sudah bayar" yang bisa dipanggil aplikasi, karena
 * itu sama saja dengan premium gratis.
 */
class PlanController extends Controller
{
    /**
     * POST /api/plan/orders/{order}/pay
     *
     * DITUTUP untuk pengguna. Dulu endpoint ini menandai pesanan lunas dan langsung
     * mengaktifkan Premium tanpa uang berpindah sama sekali — artinya siapa pun yang
     * punya akun bisa menjadi Premium gratis. Pengaktifan paket sekarang HANYA bisa
     * dilakukan lewat webhook Xendit yang tokennya sah
     * (Api\XenditController::callback) atau admin (Admin\AdminPlanOrderController::approve).
     */
    public function pay(Request $request, PlanOrder $order)
    {
        $user = $request->user();

        if ($order->user_id !== $user->id) {
            return response()->json(['message' => 'Pesanan ini bukan milik akunmu.'], 403);
        }
        if ($order->status === 'approved') {
            return response()->json(['message' => 'Paket ini sudah aktif.'], 409);
        }
        if ($order->status !== 'pending') {
            return response()->json([
                'message' => 'Pesanan ini sudah diproses. Ajukan paket baru kalau mau berlangganan lagi.',
            ], 409);
        }

        return response()->json([
            'message' => 'Pesanan menunggu pembayaran. Paket aktif otomatis begitu pembayaran '
                . 'diterima — aplikasi tidak bisa mengaktifkannya sendiri.',
            'order_id' => $order->id,
            'status' => 'pending',
        ], 403);
    }

    /** GET /api/plan */
    public function show(Request $request)
    {
        $user = $request->user();
        $pending = $user->planOrders()->where('status', 'pending')->latest()->first();

        // Jaring pengaman kalau webhook Xendit tidak sampai ke server ini (PC di balik
        // NAT, tunnel mati): status invoice ditanyakan langsung ke Xendit saat aplikasi
        // memeriksa paket. Dibatasi 5 detik sekali supaya polling aplikasi tetap ringan.
        if ($pending && $pending->gateway === 'xendit' && filled($pending->gateway_ref)) {
            // Null = pesanan sudah tidak pending lagi (lunas/kedaluwarsa).
            $pending = $this->syncInvoice($pending);
            $user = $user->fresh() ?? $user;
        }

        return response()->json([
            'plan' => $user->plan,
            'premium_until' => $user->premium_until?->toDateString(),
            'is_premium' => Plans::isPremium($user),
            'benefits' => Plans::benefits(),
            'offers' => Plans::all(),
            'gateway_ready' => Payment::ready(),
            'payment_driver' => Payment::driver(),
            'pending_order' => $pending ? [
                'id' => $pending->id,
                'plan_code' => $pending->plan_code,
                'amount' => $pending->amount,
                'created_at' => $pending->created_at?->toIso8601String(),
                'gateway' => $pending->gateway,
                'redirect_url' => $pending->gateway_url,
            ] : null,
        ]);
    }

    /** POST /api/plan/orders { plan_code } */
    public function order(Request $request)
    {
        $data = $request->validate([
            'plan_code' => 'required|string|max:24',
        ]);

        $plan = Plans::find($data['plan_code']);
        if (! $plan) {
            return response()->json(['message' => 'Paket tidak dikenal.'], 422);
        }

        $user = $request->user();
        if (Plans::isPremium($user)) {
            return response()->json(['message' => 'Akun ini sudah premium.'], 409);
        }

        $pending = $user->planOrders()->where('status', 'pending')->exists();
        if ($pending) {
            return response()->json([
                'message' => 'Masih ada pesanan yang menunggu pembayaran.',
            ], 409);
        }

        $order = $user->planOrders()->create([
            'plan_code' => $plan['code'],
            'amount' => $plan['amount'],
            'status' => 'pending',
            'note' => $plan['name'],
        ]);

        // Halaman pembayaran dibuat sekarang (invoice Xendit, atau halaman simulasi
        // kalau PAYMENT_DRIVER=dummy): aplikasi hanya perlu membukanya.
        $payment = Payment::start($order, $user);

        return response()->json([
            'message' => $payment
                ? 'Pembayaran dibuat. Selesaikan pembayaran untuk mengaktifkan paket.'
                : 'Pesanan dibuat. Selesaikan pembayaran untuk mengaktifkan paket.',
            'order' => [
                'id' => $order->id,
                'plan_code' => $order->plan_code,
                'amount' => $order->amount,
            ],
            'gateway_ready' => Payment::ready(),
            'payment' => $payment ? [
                'provider' => Payment::driver(),
                'invoice_id' => $payment['id'],
                'order_id' => $order->gateway_order_id,
                // Nama kunci dipertahankan (`redirect_url`) supaya versi aplikasi yang
                // sudah beredar tetap bisa membukanya.
                'redirect_url' => $payment['url'],
            ] : null,
        ], 201);
    }

    /**
     * Menanyakan status invoice ke Xendit lalu menyamakan pesanan lokal.
     *
     * @return PlanOrder|null pesanan terbaru (null kalau ternyata sudah tidak pending)
     */
    private function syncInvoice(PlanOrder $order): ?PlanOrder
    {
        if (! Xendit::isConfigured()) {
            return $order;
        }

        // Satu permintaan per 5 detik per pesanan; aplikasi memanggil /api/plan berulang
        // kali setelah halaman pembayaran ditutup.
        if (! Cache::add('xendit-sync-' . $order->id, 1, 5)) {
            return $order;
        }

        $invoice = Xendit::fetchInvoice((string) $order->gateway_ref);
        if (! $invoice) {
            return $order;
        }

        $status = strtoupper((string) $invoice['status']);
        if ($status !== '' && $status !== $order->gateway_status) {
            $order->forceFill(['gateway_status' => $status])->save();
        }

        $mapped = Xendit::mapStatus($status);
        if ($mapped === 'approved' && (int) $invoice['amount'] === (int) $order->amount) {
            if ($order->status !== 'approved') {
                Log::info('Xendit: paket diaktifkan lewat sync status', ['order' => $order->id]);
                Plans::activate($order);
            }

            return null;
        }

        if ($mapped === 'failed' && $order->status === 'pending') {
            $order->update([
                'status' => 'failed',
                'decided_at' => now(),
                'note' => trim(($order->note ?: 'Premium') . ' · pembayaran ' . strtolower($status)),
            ]);

            return null;
        }

        return $order;
    }
}
