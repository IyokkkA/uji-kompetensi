<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>@yield('title', 'Dashboard') · NutriDiet Admin</title>
{{--
  Tailwind disajikan dari server sendiri (public/vendor/tailwind.js) supaya panel tetap
  tampil rapi saat laptop demo tanpa internet. Kalau berkas itu tidak ada (mis. hasil
  deploy yang lupa menyalin), baris kedua memuat versi CDN sebagai cadangan.
--}}
<script src="{{ asset('vendor/tailwind.js') }}"></script>
<script>if (!window.tailwind) { document.write('<script src="https://cdn.tailwindcss.com"><\/script>'); }</script>
<style>
  body{font-family:'Inter',ui-sans-serif,system-ui,sans-serif}
  .sidebar-item{transition:all 0.2s ease}
</style>
</head>
<body class="bg-slate-50 text-slate-800">
@php
  $seg = request()->path();

  /*
   | Menu sidebar.
   |
   | `exact` dipakai Dashboard: sebelumnya menu ini memakai pencocokan awalan
   | ("admin"), sehingga SEMUA halaman admin ikut menyalakannya dan Dashboard
   | terlihat selalu terpilih.
   |
   | Halaman lain memakai awalan supaya sub-halaman (mis. admin/users/create)
   | tetap menyorot menu induknya.
   */
  $menu = [
    ['href' => '/admin', 'label' => 'Dashboard', 'exact' => true, 'match' => 'admin',
     'icon' => 'M2.25 12l8.954-8.955c.44-.439 1.152-.439 1.591 0L21.75 12M4.5 9.75v10.125c0 .621.504 1.125 1.125 1.125H9.75v-4.875c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125V21h4.125c.621 0 1.125-.504 1.125-1.125V9.75'],

    ['href' => '/admin/users', 'label' => 'Data Pengguna', 'match' => 'admin/users',
     'icon' => 'M15 19.128a9.38 9.38 0 002.625.372 9.337 9.337 0 004.121-.952 4.125 4.125 0 00-7.533-2.493M15 19.128v-.003c0-1.113-.285-2.16-.786-3.07M15 19.128v.106A12.318 12.318 0 018.624 21c-2.331 0-4.512-.645-6.374-1.766l-.001-.109a6.375 6.375 0 0111.964-3.07M12 6.375a3.375 3.375 0 11-6.75 0 3.375 3.375 0 016.75 0zm8.25 2.25a2.625 2.625 0 11-5.25 0 2.625 2.625 0 015.25 0z'],

    ['href' => '/admin/nutrition', 'label' => 'Data Nutrisi', 'match' => 'admin/nutrition',
     'icon' => 'M9 12h3.75M9 15h3.75M9 18h3.75m3 .75H18a2.25 2.25 0 002.25-2.25V6.108c0-1.135-.845-2.098-1.976-2.192a48.424 48.424 0 00-1.123-.08m-5.801 0c-.065.21-.1.433-.1.664 0 .414.336.75.75.75h4.5a.75.75 0 00.75-.75 2.25 2.25 0 00-.1-.664m-5.8 0A2.251 2.251 0 0113.5 2.25H15c1.012 0 1.867.668 2.15 1.586m-5.8 0c-.376.023-.75.05-1.124.08C9.095 4.01 8.25 4.973 8.25 6.108V8.25m0 0H4.875c-.621 0-1.125.504-1.125 1.125v11.25c0 .621.504 1.125 1.125 1.125h9.75c.621 0 1.125-.504 1.125-1.125V9.375c0-.621-.504-1.125-1.125-1.125H8.25z'],

    ['href' => '/admin/foods', 'label' => 'Kelola Makanan', 'match' => 'admin/foods',
     'icon' => 'M6 6.878V6a2.25 2.25 0 012.25-2.25h7.5A2.25 2.25 0 0118 6v.878m-12 0c.235-.083.487-.128.75-.128h10.5c.263 0 .515.045.75.128m-12 0A2.25 2.25 0 004.5 9v.878m13.5-3A2.25 2.25 0 0119.5 9v.878m0 0a2.246 2.246 0 00-.75-.128H5.25c-.263 0-.515.045-.75.128m15 0A2.25 2.25 0 0121 12v6a2.25 2.25 0 01-2.25 2.25H5.25A2.25 2.25 0 013 18v-6c0-.98.626-1.813 1.5-2.122'],

    ['href' => '/admin/bpom', 'label' => 'Katalog BPOM', 'match' => 'admin/bpom',
     'icon' => 'M9 12.75L11.25 15 15 9.75M21 12c0 1.268-.63 2.39-1.593 3.068a3.745 3.745 0 01-1.043 3.296 3.745 3.745 0 01-3.296 1.043A3.745 3.745 0 0112 21c-1.268 0-2.39-.63-3.068-1.593a3.746 3.746 0 01-3.296-1.043 3.745 3.745 0 01-1.043-3.296A3.745 3.745 0 013 12c0-1.268.63-2.39 1.593-3.068a3.745 3.745 0 011.043-3.296 3.746 3.746 0 013.296-1.043A3.746 3.746 0 0112 3c1.268 0 2.39.63 3.068 1.593a3.746 3.746 0 013.296 1.043 3.746 3.746 0 011.043 3.296A3.745 3.745 0 0121 12z'],

    ['href' => '/admin/plans', 'label' => 'Paket Premium', 'match' => 'admin/plans',
     'icon' => 'M2.25 8.25h19.5M2.25 9h19.5m-16.5 5.25h6m-6 2.25h3m-3.75 3h15a2.25 2.25 0 002.25-2.25V6.75A2.25 2.25 0 0019.5 4.5h-15a2.25 2.25 0 00-2.25 2.25v10.5A2.25 2.25 0 004.5 19.5z'],

    ['href' => '/admin/community', 'label' => 'Laporan Chat', 'match' => 'admin/community',
     'icon' => 'M8.625 12a.375.375 0 11-.75 0 .375.375 0 01.75 0zm0 0H8.25m4.125 0a.375.375 0 11-.75 0 .375.375 0 01.75 0zm0 0H12m4.125 0a.375.375 0 11-.75 0 .375.375 0 01.75 0zm0 0h-.375M21 12c0 4.556-4.03 8.25-9 8.25a9.764 9.764 0 01-2.555-.337A5.972 5.972 0 015.41 20.97a5.969 5.969 0 01-.474-.065 4.48 4.48 0 00.978-2.025c.09-.457-.133-.901-.467-1.226C3.93 16.178 3 14.189 3 12c0-4.556 4.03-8.25 9-8.25s9 3.694 9 8.25z'],

    ['href' => '/admin/logout-hint', 'label' => 'Keluar', 'exclude' => true, 'match' => '', 'icon' => ''],
  ];
  // Menu "Keluar" bukan tautan: tombolnya ada di kartu akun bawah sidebar.
  $menu = array_values(array_filter($menu, fn ($item) => empty($item['exclude'])));

  $isActive = function (array $item) use ($seg): bool {
      if (! empty($item['exact'])) {
          return $seg === $item['match'];
      }
      return $seg === $item['match'] || str_starts_with($seg, $item['match'] . '/');
  };
@endphp

<div class="min-h-screen lg:flex">

  {{-- Latar gelap saat menu dibuka di layar kecil --}}
  <div id="sidebarOverlay" class="hidden fixed inset-0 bg-slate-900/40 z-30 lg:hidden"
       onclick="toggleSidebar(false)"></div>

  {{-- Sidebar: menempel di kiri pada layar lebar, geser di layar kecil --}}
  <aside id="adminSidebar"
         class="fixed inset-y-0 left-0 z-40 w-64 bg-white border-r border-slate-200
                flex flex-col -translate-x-full lg:translate-x-0 lg:static lg:shrink-0
                transition-transform duration-200">

    <div class="h-16 px-5 flex items-center gap-3 border-b border-slate-100">
      <div class="w-9 h-9 rounded-xl bg-green-600 text-white flex items-center justify-center
                  font-extrabold">N</div>
      <div class="min-w-0">
        <p class="font-extrabold text-sm text-slate-900 leading-tight">NutriDiet</p>
        <p class="text-[11px] text-slate-500">Panel Admin</p>
      </div>
    </div>

    {{-- Menu dan kartu akun menempel di atas. Dulu nav memakai flex-1 sehingga kartu akun
         dan tombol Keluar terdorong ke dasar layar, jauh dari menu. --}}
    <nav class="px-3 py-3 space-y-1 text-sm font-medium overflow-y-auto">
      @foreach($menu as $item)
        @php $active = $isActive($item); @endphp
        <a href="{{ $item['href'] }}"
           class="sidebar-item flex items-center gap-3 px-4 py-2.5 rounded-xl {{ $active
                ? 'bg-green-50 text-green-700 font-semibold'
                : 'text-slate-600 hover:bg-slate-100 hover:text-green-700' }}">
          {{-- Ikon: garis 1,5px dengan warna mengikuti teks, supaya jelas di layar kecil --}}
          <svg class="w-5 h-5 flex-shrink-0" fill="none" stroke="currentColor" stroke-width="1.5"
               viewBox="0 0 24 24" aria-hidden="true">
            <path stroke-linecap="round" stroke-linejoin="round" d="{{ $item['icon'] }}"></path>
          </svg>
          <span class="truncate">{{ $item['label'] }}</span>
        </a>
      @endforeach
    </nav>

    <div class="p-3 border-t border-slate-100 mt-2">
      <div class="rounded-xl px-3 py-2.5 bg-slate-50">
        <p class="font-semibold text-sm text-slate-800 truncate">{{ auth()->user()->name ?? 'Admin' }}</p>
        <p class="text-slate-500 text-[11px] truncate">{{ auth()->user()->email ?? '' }}</p>
      </div>
      <form action="/admin/logout" method="POST" class="mt-2">@csrf
        <button class="w-full flex items-center justify-center gap-2 border border-slate-300 text-slate-700 hover:text-rose-600 hover:border-rose-300 hover:bg-rose-50 text-xs font-semibold py-2 rounded-lg transition">
          <svg class="w-4 h-4" fill="none" stroke="currentColor" stroke-width="1.8" viewBox="0 0 24 24" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" d="M15.75 9V5.25A2.25 2.25 0 0013.5 3h-6a2.25 2.25 0 00-2.25 2.25v13.5A2.25 2.25 0 007.5 21h6a2.25 2.25 0 002.25-2.25V15M12 9l-3 3m0 0l3 3m-3-3h12.75"></path></svg>
          Keluar
        </button>
      </form>
    </div>
  </aside>

  <div class="flex-1 min-w-0">
    <header class="bg-white border-b border-slate-200 sticky top-0 z-20">
      <div class="px-4 sm:px-8 py-4 flex items-center justify-between gap-3">
        <div class="flex items-center gap-3 min-w-0">
          <button type="button" class="lg:hidden -ml-1 p-1 text-slate-600 hover:text-slate-900"
                  onclick="toggleSidebar(true)" aria-label="Buka menu">
            <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 6h16M4 12h16M4 18h16"></path></svg>
          </button>
          <div class="min-w-0">
            <h1 class="text-lg font-bold text-slate-800 truncate">@yield('title', 'Dashboard')</h1>
            <p class="text-xs text-slate-500 truncate">@yield('subtitle', 'Kelola semua data user aplikasi NutriDiet')</p>
          </div>
        </div>
        <div class="hidden sm:flex items-center gap-4">
          <span class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-green-100 text-green-700 text-xs font-semibold">
            <span class="relative flex h-1.5 w-1.5"><span class="animate-ping absolute inline-flex h-full w-full rounded-full bg-green-400 opacity-75"></span><span class="relative inline-flex rounded-full h-1.5 w-1.5 bg-green-500"></span></span>
            Sistem Online
          </span>
          <span class="text-xs text-slate-500">{{ now()->format('d M Y') }}</span>
        </div>
      </div>
    </header>

    <main class="p-4 sm:p-8">
      @if(session('success'))
      <div class="mb-6 bg-green-50 border border-green-200 text-green-800 px-4 py-3 rounded-lg text-sm flex items-start gap-3">
        <svg class="w-4 h-4 mt-0.5 flex-shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M5 13l4 4L19 7"></path></svg>
        <span>{{ session('success') }}</span>
      </div>
      @endif
      @if(session('error'))
      <div class="mb-6 bg-red-50 border border-red-200 text-red-800 px-4 py-3 rounded-lg text-sm flex items-start gap-3">
        <svg class="w-4 h-4 mt-0.5 flex-shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12"></path></svg>
        <span>{{ session('error') }}</span>
      </div>
      @endif
      {{-- Kesalahan validasi tidak lagi hilang diam-diam: sebelumnya hanya form tertentu
           yang menampilkannya, jadi simpan data yang gagal terlihat "tidak terjadi apa-apa". --}}
      @if(isset($errors) && $errors->any())
      <div class="mb-6 bg-red-50 border border-red-200 text-red-800 px-4 py-3 rounded-lg text-sm">
        <p class="font-semibold mb-1">Periksa kembali isian berikut:</p>
        <ul class="list-disc list-inside space-y-0.5">
          @foreach($errors->all() as $error)
            <li>{{ $error }}</li>
          @endforeach
        </ul>
      </div>
      @endif

      @yield('content')
    </main>
  </div>
</div>
<script>
  function toggleSidebar(open) {
    const sidebar = document.getElementById('adminSidebar');
    const overlay = document.getElementById('sidebarOverlay');
    if (!sidebar || !overlay) return;
    sidebar.classList.toggle('-translate-x-full', !open);
    overlay.classList.toggle('hidden', !open);
  }
</script>
@yield('scripts')
</body>
</html>
