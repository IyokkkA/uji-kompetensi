@extends('layouts.admin')
@section('title','Dashboard')
@section('subtitle','Ringkasan statistik aplikasi NutriDiet')

@section('content')
<div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5 mb-8">
  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Total Pengguna</p>
        <p class="text-3xl font-bold text-slate-800">{{ $totalUsers }}</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-blue-50 flex items-center justify-center text-blue-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197M13 7a4 4 0 11-8 0 4 4 0 018 0z"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">{{ $activeUsers }} aktif &bull; {{ $inactiveUsers }} nonaktif</p>
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Target Tercapai</p>
        <p class="text-3xl font-bold text-green-600">{{ $targetReached }}</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-green-50 flex items-center justify-center text-green-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 12l2 2 4-4m6 2a9 9 0 11-18 0 9 9 0 0118 0z"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">Pengguna telah mencapai target berat badan</p>
  </div>

  <!-- Dulu kartu ini berisi "Uptime Sistem 99.9%" yang ditulis mati di view.
       Sekarang menampilkan pesanan premium yang benar-benar menunggu konfirmasi. -->
  <a href="/admin/plans?status=pending" class="block bg-white rounded-xl p-6 shadow-sm border border-slate-200 hover:border-green-400 transition">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Belum Dibayar</p>
        <p class="text-3xl font-bold {{ $pendingPlans > 0 ? 'text-amber-600' : 'text-slate-800' }}">{{ $pendingPlans }}</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-indigo-50 flex items-center justify-center text-indigo-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 8c-1.657 0-3 .895-3 2s1.343 2 3 2 3 .895 3 2-1.343 2-3 2m0-8V6m0 12v-2"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">Pesanan premium yang pembayarannya belum selesai</p>
  </a>

  {{-- Kartu ini dulu menampilkan "Uptime Sistem 99.9%" yang ditulis mati, lalu sempat
       berisi pemakaian memori PHP yang tidak berguna bagi admin. Sekarang isinya angka
       yang benar-benar dipakai: pengguna yang sedang premium. --}}
  <a href="/admin/plans" class="block bg-white rounded-xl p-6 shadow-sm border border-slate-200 hover:border-green-400 transition">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Pengguna Premium</p>
        <p class="text-3xl font-bold text-slate-800">{{ $premiumUsers }}</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-amber-50 flex items-center justify-center text-amber-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" stroke-width="1.8" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" d="M11.48 3.5a.56.56 0 011.04 0l2.13 5.11 5.52.44a.56.56 0 01.32.99l-4.2 3.6 1.28 5.39a.56.56 0 01-.84.61L12 16.55l-4.73 2.88a.56.56 0 01-.84-.61l1.28-5.39-4.2-3.6a.56.56 0 01.32-.99l5.52-.44 2.13-5.11z"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">Langganan aktif saat ini</p>
  </a>
</div>

{{-- Pendapatan premium: hanya pesanan berstatus approved (uang benar-benar diterima). --}}
<div class="bg-white rounded-xl shadow-sm border border-slate-200 p-6 mb-8">
  <div class="flex flex-wrap items-start justify-between gap-4 mb-5">
    <div>
      <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Total Pendapatan Premium</p>
      <p class="text-4xl font-bold text-emerald-600 mt-1">
        Rp{{ number_format($revenueTotal, 0, ',', '.') }}
      </p>
      <p class="text-xs text-slate-500 mt-1">
        {{ $revenueOrders }} pembelian lunas &bull; {{ $revenueBuyers }} pembeli &bull; rata-rata
        Rp{{ number_format($revenueAverage, 0, ',', '.') }} per transaksi
      </p>
    </div>
    <div class="text-right">
      <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Bulan Ini</p>
      <p class="text-2xl font-bold text-slate-800 mt-1">
        Rp{{ number_format($revenueMonth, 0, ',', '.') }}
      </p>
      <p class="text-xs text-slate-500 mt-1">{{ $revenueMonthOrders }} transaksi</p>
    </div>
  </div>

  <div class="grid grid-cols-1 lg:grid-cols-2 gap-5">
    <div>
      <p class="text-xs font-bold text-slate-700 mb-2">Per paket</p>
      <table class="w-full text-sm">
        <thead>
          <tr class="text-[11px] uppercase tracking-wider text-slate-400">
            <th class="text-left font-semibold pb-2">Paket</th>
            <th class="text-right font-semibold pb-2">Lunas</th>
            <th class="text-right font-semibold pb-2">Pendapatan</th>
          </tr>
        </thead>
        <tbody>
        @forelse ($revenueByPlan as $row)
          <tr class="border-t border-slate-100">
            <td class="py-2 text-slate-700">
              {{ \App\Support\Plans::find($row->plan_code)['name'] ?? $row->plan_code }}
            </td>
            <td class="py-2 text-right text-slate-500">{{ $row->orders }}</td>
            <td class="py-2 text-right font-semibold text-slate-800">
              Rp{{ number_format((int) $row->rupiah, 0, ',', '.') }}
            </td>
          </tr>
        @empty
          <tr><td colspan="3" class="py-3 text-slate-500 text-xs">Belum ada pembelian premium.</td></tr>
        @endforelse
        </tbody>
      </table>
    </div>

    <div>
      <p class="text-xs font-bold text-slate-700 mb-2">Pembelian terakhir</p>
      <ul class="divide-y divide-slate-100">
        @forelse ($recentPaid as $order)
          <li class="py-2 flex items-center justify-between gap-3 text-sm">
            <div class="min-w-0">
              <p class="font-medium text-slate-800 truncate">{{ $order->user->name ?? 'Pengguna dihapus' }}</p>
              <p class="text-[11px] text-slate-500">
                {{ $order->paid_at?->timezone('Asia/Jakarta')->format('d M Y H:i') }} WIB
                &bull; {{ $order->gateway ? ucfirst($order->gateway) : 'manual' }}@if ($order->payment_channel) · {{ $order->payment_channel }}@endif
              </p>
            </div>
            <span class="font-semibold text-slate-800 whitespace-nowrap">
              Rp{{ number_format($order->amount, 0, ',', '.') }}
            </span>
          </li>
        @empty
          <li class="py-3 text-slate-500 text-xs">Belum ada transaksi lunas.</li>
        @endforelse
      </ul>
    </div>
  </div>
</div>

{{-- Panel tindakan: satu tempat untuk melihat apa yang menunggu admin. --}}
<div class="bg-white rounded-xl shadow-sm border border-slate-200 p-5 mb-8">
  <div class="flex items-center justify-between mb-4">
    <h2 class="text-sm font-bold text-slate-800">Perlu tindakan</h2>
    <span class="text-xs text-slate-500">{{ $logsToday }} catatan makanan masuk hari ini</span>
  </div>
  <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
    <a href="/admin/plans?status=pending" class="flex items-center justify-between rounded-lg border border-slate-200 px-4 py-3 hover:border-green-400 transition">
      <div>
        <p class="text-xs text-slate-500">Pesanan premium</p>
        <p class="text-lg font-bold {{ $pendingPlans > 0 ? 'text-amber-600' : 'text-slate-700' }}">{{ $pendingPlans }}</p>
      </div>
      <span class="text-xs font-semibold {{ $pendingPlans > 0 ? 'text-green-700' : 'text-slate-400' }}">Lihat &rarr;</span>
    </a>
    <a href="/admin/community?status=open" class="flex items-center justify-between rounded-lg border border-slate-200 px-4 py-3 hover:border-green-400 transition">
      <div>
        <p class="text-xs text-slate-500">Laporan chat terbuka</p>
        <p class="text-lg font-bold {{ $openReports > 0 ? 'text-red-600' : 'text-slate-700' }}">{{ $openReports }}</p>
      </div>
      <span class="text-xs font-semibold {{ $openReports > 0 ? 'text-green-700' : 'text-slate-400' }}">Tinjau &rarr;</span>
    </a>
    <div class="flex items-center justify-between rounded-lg border border-slate-200 px-4 py-3">
      <div>
        <p class="text-xs text-slate-500">Dibatasi di chat</p>
        <p class="text-lg font-bold text-slate-700">{{ $restrictedChatUsers }}</p>
      </div>
      <span class="text-[11px] text-slate-500 bg-slate-100 rounded-md px-2 py-1">dibisukan / diblokir</span>
    </div>
  </div>
</div>

{{-- Empat grafik dalam satu kisi: sebelumnya dipecah dua baris sehingga tinggi
     kartu donat kiri/kanan tidak sama dan jarak antar-baris terlihat timpang. --}}
<div class="grid grid-cols-1 lg:grid-cols-2 gap-5 mb-8">

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200 flex flex-col">
    <div class="flex items-baseline justify-between mb-4">
      <h3 class="text-sm font-bold text-slate-800">Pengguna Baru — 30 Hari</h3>
      <span class="text-xs text-slate-500">{{ array_sum($growthValues) }} akun</span>
    </div>
    @if(array_sum($growthValues) === 0)
      <p class="text-sm text-slate-400 py-16 text-center">Belum ada pendaftaran dalam 30 hari terakhir.</p>
    @else
      <div class="relative h-56"><canvas id="userGrowthChart"></canvas></div>
    @endif
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200 flex flex-col">
    <div class="flex items-baseline justify-between mb-4">
      <h3 class="text-sm font-bold text-slate-800">Catatan Harian — 14 Hari</h3>
      <span class="text-xs text-slate-500">{{ $logsTotal14 }} catatan</span>
    </div>
    @if($logsTotal14 === 0)
      <p class="text-sm text-slate-400 py-16 text-center">Belum ada catatan makanan atau aktivitas.</p>
    @else
      <div class="relative h-56"><canvas id="dailyLogChart"></canvas></div>
    @endif
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200 flex flex-col">
    <div class="flex items-baseline justify-between mb-4">
      <h3 class="text-sm font-bold text-slate-800">Distribusi Tujuan Diet</h3>
      <span class="text-xs text-slate-500">{{ array_sum($goalStats) }} pengguna</span>
    </div>
    @if(array_sum($goalStats) === 0)
      <p class="text-sm text-slate-400 py-16 text-center">Belum ada pengguna.</p>
    @else
      <div class="relative h-56"><canvas id="goalChart"></canvas></div>
    @endif
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200 flex flex-col">
    <div class="flex items-baseline justify-between mb-4">
      <h3 class="text-sm font-bold text-slate-800">Status Pesanan Premium</h3>
      <span class="text-xs text-slate-500">{{ array_sum($planStats) }} pesanan</span>
    </div>
    @if(array_sum($planStats) === 0)
      <p class="text-sm text-slate-400 py-16 text-center">Belum ada pesanan paket premium.</p>
    @else
      <div class="relative h-56"><canvas id="planChart"></canvas></div>
    @endif
  </div>

</div>

<div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
  <div class="flex items-center justify-between mb-5">
    <h3 class="text-sm font-bold text-slate-800">Pengguna Terbaru</h3>
    <a href="/admin/users" class="text-xs font-semibold text-green-600 hover:text-green-700 underline underline-offset-4">Lihat semua</a>
  </div>
  <div class="overflow-x-auto">
    <table class="w-full text-left text-sm">
      <thead>
        <tr class="border-b border-slate-200">
          <th class="pb-3 text-xs font-semibold text-slate-400 uppercase">Nama</th>
          <th class="pb-3 text-xs font-semibold text-slate-400 uppercase">Email</th>
          <th class="pb-3 text-xs font-semibold text-slate-400 uppercase">Tujuan</th>
          <th class="pb-3 text-xs font-semibold text-slate-400 uppercase text-right">Status</th>
        </tr>
      </thead>
      <tbody class="divide-y divide-slate-100">
        @forelse($recentUsers as $u)
        <tr>
          <td class="py-3 text-slate-700 font-medium">{{ $u->name }}</td>
          <td class="py-3 text-slate-500">{{ $u->email }}</td>
          <td class="py-3 text-slate-600">{{ $u->goalLabel() }}</td>
          <td class="py-3 text-right">
            <span class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-semibold
              {{ $u->status === 'active' ? 'bg-green-50 text-green-700' : 'bg-slate-100 text-slate-600' }}">
              {{ $u->status === 'active' ? 'Aktif' : 'Nonaktif' }}
            </span>
          </td>
        </tr>
        @empty
        <tr>
          <td colspan="4" class="py-6 text-center text-slate-400">Belum ada data pengguna.</td>
        </tr>
        @endforelse
      </tbody>
    </table>
  </div>
</div>
@endsection

@section('scripts')
{{--
  Chart.js disajikan dari server sendiri (public/vendor/chart.umd.min.js) supaya grafik
  tetap muncul saat demo tanpa internet. Kalau berkasnya hilang, baris cadangan memakai CDN.
--}}
<script src="{{ asset('vendor/chart.umd.min.js') }}"></script>
<script>
  if (!window.Chart) { document.write('<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js"><\/script>'); }
</script>
<script>
  document.addEventListener('DOMContentLoaded', function () {
    if (!window.Chart) {
      console.warn('Chart.js tidak tersedia, grafik tidak ditampilkan.');
      return;
    }

    // Warna dan gaya bersama supaya keempat grafik terlihat satu keluarga.
    Chart.defaults.font.family = "'Inter', ui-sans-serif, system-ui, sans-serif";
    Chart.defaults.font.size = 11;
    Chart.defaults.color = '#64748b';

    var grid = { color: '#f1f5f9' };
    var noGrid = { display: false };
    var baseOptions = {
      responsive: true,
      maintainAspectRatio: false,
      plugins: { legend: { display: false } },
      scales: { x: { grid: noGrid }, y: { beginAtZero: true, grid: grid, ticks: { precision: 0 } } }
    };

    function create(id, config) {
      var canvas = document.getElementById(id);
      if (canvas) { new Chart(canvas, config); }
    }

    // 1. Pengguna baru per hari (30 hari) — dari tabel users.
    @if(array_sum($growthValues) > 0)
      create('userGrowthChart', {
        type: 'line',
        data: {
          labels: @json($growthLabels),
          datasets: [{
            label: 'Pendaftar',
            data: @json($growthValues),
            borderColor: '#059669',
            backgroundColor: 'rgba(5,150,105,0.12)',
            borderWidth: 2,
            pointRadius: 2,
            fill: true,
            tension: 0.3
          }]
        },
        options: baseOptions
      });
    @endif

    // 2. Catatan makanan & aktivitas per hari (14 hari) — dari nutrition_logs/activity_logs.
    @if($logsTotal14 > 0)
      create('dailyLogChart', {
        type: 'bar',
        data: {
          labels: @json($logLabels),
          datasets: [
            {
              label: 'Catatan makanan',
              data: @json($foodValues),
              backgroundColor: 'rgba(5,150,105,0.75)',
              borderRadius: 4,
              maxBarThickness: 18
            },
            {
              label: 'Catatan aktivitas',
              data: @json($activityValues),
              backgroundColor: 'rgba(37,99,235,0.65)',
              borderRadius: 4,
              maxBarThickness: 18
            }
          ]
        },
        options: Object.assign({}, baseOptions, {
          plugins: { legend: { display: true, position: 'bottom', labels: { boxWidth: 10, boxHeight: 10 } } },
          scales: { x: { grid: noGrid, stacked: false }, y: { beginAtZero: true, grid: grid, ticks: { precision: 0 } } }
        })
      });
    @endif

    // 3. Distribusi tujuan diet — label diambil dari data, bukan daftar tetap.
    @if(array_sum($goalStats) > 0)
      create('goalChart', {
        type: 'doughnut',
        data: {
          labels: @json($goalLabels),
          datasets: [{
            data: @json($goalValues),
            backgroundColor: @json($goalColors),
            borderWidth: 0
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '62%',
          plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, boxHeight: 10, padding: 14 } } }
        }
      });
    @endif

    // 4. Status pesanan premium.
    @if(array_sum($planStats) > 0)
      create('planChart', {
        type: 'doughnut',
        data: {
          labels: @json($planLabels),
          datasets: [{
            data: @json($planValues),
            backgroundColor: @json($planColors),
            borderWidth: 0
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '62%',
          plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, boxHeight: 10, padding: 14 } } }
        }
      });
    @endif
  });
</script>
@endsection
