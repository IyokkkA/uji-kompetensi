@extends('layouts.admin')

@section('title', 'Paket Premium')

@section('content')
<div class="max-w-6xl mx-auto">
  {{-- Judul tidak diulang: layout sudah menampilkan "Paket Premium". --}}
  <div class="flex flex-wrap items-center gap-2 mb-5">
    @foreach (['pending' => 'Belum dibayar', 'approved' => 'Lunas', 'failed' => 'Kedaluwarsa', 'rejected' => 'Ditolak', 'all' => 'Semua'] as $key => $label)
      <a href="{{ route('admin.plans.index', ['status' => $key]) }}"
         class="px-3 py-1.5 rounded-lg text-xs font-semibold {{ $status === $key ? 'bg-green-600 text-white' : 'bg-slate-100 text-slate-600' }}">
        {{ $label }}
      </a>
    @endforeach
  </div>


  <p class="text-xs text-slate-500 mb-4">
    Paket premium <strong>aktif otomatis</strong> setelah pembayaran diterima. Halaman ini
    untuk memantau; tidak ada tombol persetujuan manual.
  </p>

  <div class="bg-white rounded-2xl border border-slate-100 overflow-x-auto">
    <table class="w-full text-sm">
      <thead class="bg-slate-50 text-slate-500 text-xs uppercase">
        <tr>
          <th class="text-left px-4 py-3">Pengguna</th>
          <th class="text-left px-4 py-3">Paket</th>
          <th class="text-left px-4 py-3">Nominal</th>
          <th class="text-left px-4 py-3">Status</th>
          <th class="text-left px-4 py-3">Masuk</th>
          <th class="text-right px-4 py-3">Tindakan</th>
        </tr>
      </thead>
      <tbody>
      @forelse ($orders as $order)
        <tr class="border-t border-slate-100">
          <td class="px-4 py-3">
            <p class="font-semibold text-slate-800">{{ $order->user->name ?? '—' }}</p>
            <p class="text-xs text-slate-500">{{ $order->user->email ?? '' }}</p>
            <p class="text-[11px] text-slate-400">
              Premium s.d. {{ $order->user?->premium_until?->format('d M Y') ?? 'belum aktif' }}
            </p>
          </td>
          <td class="px-4 py-3 text-slate-700">
            {{ $order->note ?: (\App\Support\Plans::find($order->plan_code)['name'] ?? $order->plan_code) }}
            <p class="text-[11px] text-slate-400">
              {{ $order->gateway ? ucfirst($order->gateway) : 'tanpa gateway' }}@if ($order->payment_channel) · {{ $order->payment_channel }}@endif
            </p>
          </td>
          <td class="px-4 py-3 text-slate-700">Rp{{ number_format($order->amount, 0, ',', '.') }}</td>
          <td class="px-4 py-3">
            <span class="px-2 py-1 rounded-md text-[11px] font-semibold
              {{ $order->status === 'approved' ? 'bg-green-50 text-green-700' : ($order->status === 'rejected' ? 'bg-rose-50 text-rose-600' : 'bg-amber-50 text-amber-700') }}">
              {{ ucfirst($order->status) }}
            </span>
            @if ($order->payment_locked_until && $order->payment_locked_until->isFuture())
              <p class="text-[11px] text-amber-600 mt-1">
                PIN ditahan s.d. {{ $order->payment_locked_until->timezone('Asia/Jakarta')->format('d M H:i') }} WIB
              </p>
            @endif
          </td>
          <td class="px-4 py-3 text-xs text-slate-500">{{ $order->created_at?->format('d M Y H:i') }}</td>
          <td class="px-4 py-3 text-right">
            {{-- Tidak ada lagi tombol "Aktifkan/Tolak": premium aktif otomatis setelah
                 pembayaran diterima (webhook Xendit atau PIN benar di halaman simulasi).
                 Halaman ini hanya memantau; yang tersisa cuma kuasa mencabut premium. --}}
            @if ($order->status === 'pending')
              <span class="text-xs text-slate-400">Menunggu pembayaran</span>
            @else
              <span class="text-xs text-slate-400">{{ $order->decided_at?->format('d M Y') }}</span>
            @endif

            {{-- Kuasa admin: cabut premium pengguna (mis. pembayaran dibatalkan). --}}
            @if ($order->user && \App\Support\Plans::isPremium($order->user))
              <form method="POST" action="{{ route('admin.plans.cancel', $order->user) }}" class="inline"
                    onsubmit="return confirm('Cabut premium {{ $order->user->name }}? Akun kembali ke paket gratis dan pesanan yang menunggu akan ditolak.')">
                @csrf
                <button class="px-2 py-1 rounded-lg border border-rose-200 text-rose-600 text-[11px] font-semibold">Cabut premium</button>
              </form>
            @endif
          </td>
        </tr>
      @empty
        <tr><td colspan="6" class="px-4 py-8 text-center text-slate-400">Belum ada pesanan.</td></tr>
      @endforelse
      </tbody>
    </table>
  </div>

  <div class="mt-4">{{ $orders->onEachSide(1)->links() }}</div>
</div>
@endsection
