<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Masuk Admin · NutriDiet</title>
{{--
  Halaman login sengaja sesederhana mungkin: hanya yang diperlukan untuk masuk.
  Ilustrasi besar, gambar latar dari Unsplash, dan email contoh yang sudah terisi
  dihapus — yang terakhir itu berbahaya karena admin bisa menekan "Masuk" dengan
  alamat email orang lain.
--}}
<script src="{{ asset('vendor/tailwind.js') }}"></script>
<script>if (!window.tailwind) { document.write('<script src="https://cdn.tailwindcss.com"><\/script>'); }</script>
<style>body{font-family:'Inter',ui-sans-serif,system-ui,sans-serif}</style>
</head>
<body class="min-h-screen bg-slate-100 text-slate-900">

  <div class="min-h-screen flex items-center justify-center p-6">
    <div class="w-full max-w-sm">

      <div class="flex items-center gap-3 mb-6">
        <div class="w-11 h-11 rounded-xl bg-green-600 flex items-center justify-center text-white font-extrabold text-lg">N</div>
        <div>
          <p class="font-extrabold text-lg leading-tight text-slate-900">NutriDiet</p>
          <p class="text-xs text-slate-500">Panel Admin</p>
        </div>
      </div>

      <div class="bg-white rounded-2xl border border-slate-200 shadow-sm p-6 sm:p-7">
        <h1 class="text-lg font-bold text-slate-900">Masuk</h1>
        <p class="text-xs text-slate-500 mt-1 mb-5">Gunakan akun admin yang terdaftar.</p>

        @if(session('error'))
          <div class="mb-4 bg-red-50 border border-red-200 text-red-800 px-4 py-3 rounded-xl text-sm">
            {{ session('error') }}
          </div>
        @endif

        @if($errors->any())
          <div class="mb-4 bg-red-50 border border-red-200 text-red-800 px-4 py-3 rounded-xl text-sm">
            <ul class="list-disc list-inside space-y-0.5">
              @foreach($errors->all() as $error)
                <li>{{ $error }}</li>
              @endforeach
            </ul>
          </div>
        @endif

        <form method="POST" action="/admin/login" class="space-y-4">
          @csrf

          <div>
            <label for="email" class="block text-xs font-semibold text-slate-600 mb-1">Email</label>
            <input id="email" name="email" type="email" required autofocus autocomplete="username"
                   value="{{ old('email') }}" placeholder="nama@email.com"
                   class="w-full border border-slate-300 rounded-xl px-3.5 py-2.5 text-sm
                          focus:ring-2 focus:ring-green-500 focus:border-green-500 outline-none transition">
          </div>

          <div>
            <label for="password" class="block text-xs font-semibold text-slate-600 mb-1">Kata sandi</label>
            <input id="password" name="password" type="password" required autocomplete="current-password"
                   placeholder="Kata sandi" class="w-full border border-slate-300 rounded-xl px-3.5 py-2.5 text-sm
                          focus:ring-2 focus:ring-green-500 focus:border-green-500 outline-none transition">
          </div>

          <label class="flex items-center gap-2 text-xs text-slate-600 cursor-pointer select-none">
            <input type="checkbox" name="remember" value="1"
                   class="accent-green-600 rounded border-slate-300">
            <span>Ingat saya di perangkat ini</span>
          </label>

          <button type="submit"
                  class="w-full bg-green-600 hover:bg-green-700 text-white text-sm font-bold py-2.5 rounded-xl transition">
            Masuk
          </button>
        </form>
      </div>

      <p class="text-[11px] text-slate-400 text-center mt-4">
        Panel internal. Setiap percobaan masuk dibatasi 5 kali per menit.
      </p>
    </div>
  </div>

</body>
</html>
