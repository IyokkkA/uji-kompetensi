<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>@yield('title', 'Dashboard') · NutriDiet Admin</title>
<script src="https://cdn.tailwindcss.com"></script>
<style>
  body{font-family:'Inter',ui-sans-serif,system-ui,sans-serif}
  .sidebar-item{transition:all 0.2s ease}
</style>
</head>
<body class="bg-slate-50 text-slate-800">
<div class="flex min-h-screen">
  <!-- Sidebar -->
  <aside class="w-64 bg-white border-r border-slate-200 text-slate-700 flex flex-col fixed inset-y-0 z-20">
    <div class="px-6 py-6 flex items-center gap-3 border-b border-slate-100">
      <div class="w-10 h-10 rounded-xl bg-green-600 flex items-center justify-center text-white">
        <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 6.253v13m0-13C10.832 8.088 9.246 9.761 7 11.625 4.779 13.436 2.5 15.301 2.5 17c0 1.333.749 2.664 1.912 3.624 1.122.937 2.61 1.47 4.284 1.47 1.694 0 3.31-.464 4.556-1.293 1.421-.937 2.1-2.393 2.1-4.032 0-1.334-.771-2.599-1.912-3.624a10.4 10.4 0 00-2.457-2.164c-.273-.247-.5-.522-.7-.8M9 16.2a9 9 0 019-9c0 .863-.055 1.7-.145 2.507-.113 1.094-.445 2.13-1.068 3.056-.662.986-1.6 1.88-2.782 2.563a8.974 8.974 0 00-4.993 1.61c-.663.223-1.357.393-2.017.52l-.213.053a3 3 0 00-.29.084c-.214.06-.437.091-.672.116-.343.038-.686.057-1.029.057-.343 0-.686-.02-1.029-.057-.235-.025-.458-.056-.672-.116l-.213-.053a9 9 0 00-2.017-.52 8.974 8.974 0 00-4.993-1.61c-1.182-.683-2.12-1.577-2.782-2.563C4.445 9.574 4.113 8.538 4 7.45c-.09-.807-.145-1.644-.145-2.507A9 9 0 019 16.2z"></path></svg>
      </div>
      <div>
        <p class="font-bold text-sm leading-none text-slate-800">NutriDiet</p>
        <p class="text-slate-500 text-xs mt-0.5">Admin Panel</p>
      </div>
    </div>
    <nav class="px-3 space-y-1 text-sm font-medium flex-1">
      @php $seg = request()->path(); @endphp
      <a href="/admin" class="sidebar-item flex items-center gap-3 px-4 py-3 rounded-xl {{ $seg==='admin' ? 'bg-green-50 text-green-700 font-semibold' : 'text-slate-600 hover:bg-slate-100 hover:text-green-700' }}">
        <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"></path></svg>
        Dashboard
      </a>
      <a href="/admin/users" class="sidebar-item flex items-center gap-3 px-4 py-3 rounded-xl {{ str_starts_with($seg,'admin/users') ? 'bg-green-50 text-green-700 font-semibold' : 'text-slate-600 hover:bg-slate-100 hover:text-green-700' }}">
        <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197M13 7a4 4 0 11-8 0 4 4 0 018 0z"></path></svg>
        Data Pengguna
      </a>
      <a href="/admin/foods" class="sidebar-item flex items-center gap-3 px-4 py-3 rounded-xl {{ str_starts_with($seg,'admin/foods') ? 'bg-green-50 text-green-700 font-semibold' : 'text-slate-600 hover:bg-slate-100 hover:text-green-700' }}">
        <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M20.244 12.314a8 8 0 00-17.488 0C7.116 9.766 5 11.534 5 13.686v2.361c0 2.472 2.539 4.402 5.472 4.837a8 8 0 006.056 0c2.933-.435 5.472-2.365 5.472-4.837V13.686c0-2.152-2.116-3.92-5.244-1.372zM20 13.686a8 8 0 01-17.488 0C2.116 15.836 0 17.604 0 19.754v.39c0 .767.309 1.477.842 2.018a12 12 0 002.154 2.041c1.438.946 3.27 1.478 5.26 1.478s3.822-.532 5.26-1.478a12 12 0 002.154-2.041c.533-.541.842-1.251.842-2.018v-.39c0-2.15-2.116-3.918-5.244-1.372zM13 12a1 1 0 11-2 0 1 1 0 012 0zM3.343 6.343l-.707-.707a1 1 0 00-1.414 1.414l2.5 2.5a1 1 0 001.414-1.414l.707-.707z"></path></svg>
        Kelola Makanan
      </a>
      <div class="pt-5 px-4 text-[10px] uppercase tracking-wider text-slate-400 font-semibold">API Android</div>
      <div class="mx-4 p-3 rounded-lg bg-slate-100 text-xs text-slate-600 font-mono break-all">POST /api/register<br>POST /api/login</div>
    </nav>
    <div class="p-4">
      <div class="bg-slate-50 rounded-xl p-4 border border-slate-100">
        <p class="font-bold text-sm text-slate-800">{{ auth()->user()->name ?? 'Admin' }}</p>
        <p class="text-slate-500 text-xs">{{ auth()->user()->email ?? '' }}</p>
        <form action="/admin/logout" method="POST" class="mt-4">@csrf
          <button class="w-full bg-slate-800 text-white text-sm font-medium py-2 rounded-lg hover:bg-slate-900 transition">Keluar</button>
        </form>
      </div>
    </div>
  </aside>

  <!-- Main -->
  <div class="flex-1 ml-64">
    <header class="bg-white border-b border-slate-200 sticky top-0 z-10">
      <div class="px-8 py-4 flex items-center justify-between">
        <div>
          <h1 class="text-lg font-bold text-slate-800">@yield('title', 'Dashboard')</h1>
          <p class="text-xs text-slate-500">@yield('subtitle', 'Kelola semua data user aplikasi NutriDiet')</p>
        </div>
        <div class="flex items-center gap-4">
          <span class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-green-100 text-green-700 text-xs font-semibold">
            <span class="relative flex h-1.5 w-1.5"><span class="animate-ping absolute inline-flex h-full w-full rounded-full bg-green-400 opacity-75"></span><span class="relative inline-flex rounded-full h-1.5 w-1.5 bg-green-500"></span></span>
            Sistem Online
          </span>
          <span class="text-xs text-slate-500">{{ now()->format('d M Y') }}</span>
        </div>
      </div>
    </header>
    <main class="p-8">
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
      @yield('content')
    </main>
  </div>
</div>
@yield('scripts')
</body>
</html>
