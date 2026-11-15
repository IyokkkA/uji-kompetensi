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

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Uptime Sistem</p>
        <p class="text-3xl font-bold text-slate-800">99.9%</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-indigo-50 flex items-center justify-center text-indigo-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">Backend server dalam kondisi normal</p>
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <div class="flex items-center justify-between mb-3">
      <div>
        <p class="text-xs font-semibold text-slate-400 uppercase tracking-wider">Penggunaan Memori</p>
        <p class="text-3xl font-bold text-slate-800">{{ $memoryUsage }} MB</p>
      </div>
      <div class="w-10 h-10 rounded-lg bg-amber-50 flex items-center justify-center text-amber-600">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"></path></svg>
      </div>
    </div>
    <p class="text-xs text-slate-500">Batas: {{ $memoryLimitFormatted }}</p>
  </div>
</div>

<div class="grid grid-cols-1 lg:grid-cols-2 gap-5 mb-8">
  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <h3 class="text-sm font-bold text-slate-800 mb-5">Pertumbuhan Pengguna — 30 Hari Terakhir</h3>
    <div class="relative">
      <canvas id="userGrowthChart" height="120"></canvas>
    </div>
  </div>

  <div class="bg-white rounded-xl p-6 shadow-sm border border-slate-200">
    <h3 class="text-sm font-bold text-slate-800 mb-5">Distribusi Tujuan Diet</h3>
    <div class="relative">
      <canvas id="goalChart" height="160"></canvas>
    </div>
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
<script>
  // Chart.js with fallback
  var ChartLoaded = false;
  var chartScript = document.createElement('script');
  chartScript.src = 'https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js';
  chartScript.onload = function() { ChartLoaded = true; initCharts(); };
  chartScript.onerror = function() {
    console.warn('Chart.js gagal dimuat dari CDN, grafik tidak akan ditampilkan.');
  };
  document.head.appendChild(chartScript);

  function initCharts() {
    if (!ChartLoaded) return;

    try {
      var growthLabels = @json($growthLabels);
      var growthValues = @json($growthValues);
      var goalLabels = ['Weight Loss', 'Maintenance', 'Healthy Bulk'];
      var goalValues = [
        {{ $goalStats['weight_loss'] ?? 0 }},
        {{ $goalStats['maintenance'] ?? 0 }},
        {{ $goalStats['healthy_bulk'] ?? 0 }}
      ];

      new Chart(document.getElementById('userGrowthChart'), {
        type: 'line',
        data: {
          labels: growthLabels,
          datasets: [{
            label: 'Pengguna Baru',
            data: growthValues,
            borderColor: '#059669',
            backgroundColor: 'rgba(5, 150, 105, 0.1)',
            borderWidth: 2,
            pointRadius: 3,
            pointBackgroundColor: '#059669',
            fill: true,
            tension: 0.3
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: { legend: { display: false } },
          scales: {
            y: { beginAtZero: true, ticks: { stepSize: 1 }, grid: { color: '#f1f5f9' } },
            x: { grid: { display: false } }
          }
        }
      });

      new Chart(document.getElementById('goalChart'), {
        type: 'doughnut',
        data: {
          labels: goalLabels,
          datasets: [{
            data: goalValues,
            backgroundColor: ['#dc2626', '#2563eb', '#059669'],
            borderWidth: 0
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '70%',
          plugins: {
            legend: { position: 'bottom', labels: { padding: 20, font: { size: 12 } } }
          }
        }
      });
    } catch (e) {
      console.error('Gagal menginisialisasi grafik:', e);
    }
  }
</script>
@endsection
