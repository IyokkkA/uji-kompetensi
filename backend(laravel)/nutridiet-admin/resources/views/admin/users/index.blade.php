@extends('layouts.admin')
@section('title','Data Pengguna')
@section('subtitle','Semua user yang terdaftar dari aplikasi Android')

@section('content')
<div class="bg-white rounded-xl shadow-sm border p-5 mb-4">
  <form class="flex flex-wrap gap-3" method="GET">
    <input name="q" value="{{ $q }}" placeholder="Cari nama / email / HP..." class="border rounded-xl px-4 py-2 text-sm flex-1 min-w-[250px] outline-none focus:ring-2 focus:ring-green-500">
    <select name="goal" class="border rounded-xl px-3 py-2 text-sm">
      <option value="">Semua tujuan</option>
      <option value="weight_loss" @selected($goal==='weight_loss')>Turun berat badan</option>
      <option value="maintenance" @selected($goal==='maintenance')>Jaga berat badan</option>
      <option value="healthy_bulk" @selected($goal==='healthy_bulk')>Naik berat badan</option>
    </select>
    <select name="status" class="border rounded-xl px-3 py-2 text-sm">
      <option value="">Semua status</option>
      <option value="active" @selected($status==='active')>Aktif</option>
      <option value="inactive" @selected($status==='inactive')>Nonaktif</option>
    </select>
    <button class="bg-green-600 hover:bg-green-700 text-white text-sm font-bold px-5 py-2 rounded-xl">Terapkan</button>
    <a href="/admin/users/create" class="ml-auto shrink-0 bg-slate-900 hover:bg-slate-800 text-white text-sm font-bold px-5 py-2 rounded-xl whitespace-nowrap">+ Tambah pengguna</a>
  </form>
</div>

<div class="bg-white rounded-xl shadow-sm border overflow-x-auto">
  <table class="w-full text-sm table-fixed">
    <colgroup>
      <col class="w-[32%]"><col class="w-[20%]"><col class="w-[14%]"><col class="w-[14%]"><col class="w-[20%]">
    </colgroup>
    <thead>
      <tr class="bg-slate-50 text-left text-xs uppercase tracking-wide text-slate-400">
        <th class="px-5 py-3 font-semibold">Pengguna</th>
        <th class="px-5 py-3 font-semibold">Tujuan</th>
        <th class="px-5 py-3 font-semibold text-right">Target</th>
        <th class="px-5 py-3 font-semibold">Status</th>
        <th class="px-5 py-3 font-semibold text-right">Aksi</th>
      </tr>
    </thead>
    <tbody>
    @forelse($users as $u)
      <tr class="border-t hover:bg-slate-50">
        <td class="px-5 py-3">
          <div class="flex items-center gap-3">
            <div class="w-9 h-9 rounded-full bg-green-100 text-green-700 font-extrabold flex items-center justify-center">{{ strtoupper(substr($u->name,0,1)) }}</div>
            <div class="min-w-0">
              <p class="font-bold truncate">{{ $u->name }}</p>
              <p class="text-xs text-slate-500 truncate">{{ $u->email }}</p>
            </div>
          </div>
        </td>
        <td class="px-5 py-3">
          <span class="text-xs font-bold px-2.5 py-1 rounded-full {{ $u->goal==='weight_loss'?'bg-red-100 text-red-600':($u->goal==='healthy_bulk'?'bg-green-100 text-green-700':'bg-blue-100 text-blue-700') }}">{{ $u->goalLabel() }}</span>
        </td>
        <td class="px-5 py-3 text-xs text-right tabular-nums">{{ number_format((int) $u->target_calories, 0, ',', '.') }} kkal</td>
        <td class="px-5 py-3">
          <span class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-bold
            {{ $u->status === 'active' ? 'bg-green-50 text-green-700' : 'bg-slate-100 text-slate-600' }}">
            {{ $u->status === 'active' ? 'Aktif' : 'Nonaktif' }}
          </span>
        </td>
        <td class="px-5 py-3 text-right whitespace-nowrap">
          <div class="inline-flex items-center gap-2">
            @if($u->status === 'active')
              <form action="/admin/users/{{ $u->id }}/ban" method="POST" onsubmit="return confirm('Nonaktifkan akun {{ $u->name }}?')">
                @csrf
                <button type="submit" class="px-3 py-1.5 rounded-lg border border-slate-200 text-slate-600 text-xs font-semibold hover:border-slate-300 hover:bg-slate-50 transition">Nonaktifkan</button>
              </form>
            @else
              <form action="/admin/users/{{ $u->id }}/ban" method="POST" onsubmit="return confirm('Aktifkan kembali akun {{ $u->name }}?')">
                @csrf
                <button type="submit" class="px-3 py-1.5 rounded-lg border border-green-200 text-green-700 text-xs font-semibold hover:bg-green-50 transition">Aktifkan</button>
              </form>
            @endif
            <form action="/admin/users/{{ $u->id }}" method="POST" onsubmit="return confirm('Hapus akun {{ $u->name }}? Tindakan ini tidak bisa dibatalkan.')">
              @csrf @method('DELETE')
              <button type="submit" title="Hapus akun"
                      class="px-2.5 py-1.5 rounded-lg border border-rose-200 text-rose-600 hover:bg-rose-50 transition">
                <svg class="w-4 h-4" fill="none" stroke="currentColor" stroke-width="1.8" viewBox="0 0 24 24" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" d="M14.74 9l-.346 9m-4.788 0L9.26 9m9.968-3.21c.342.052.682.107 1.022.166m-1.022-.165L18.16 19.673A2.25 2.25 0 0115.916 21.75H8.084A2.25 2.25 0 015.84 19.673L4.772 5.79m14.456 0a48.108 48.108 0 00-3.478-.397m-12 .562c.34-.059.68-.114 1.022-.165m0 0a48.11 48.11 0 013.478-.397m7.5 0v-.916c0-1.18-.91-2.164-2.09-2.201a51.964 51.964 0 00-3.32 0c-1.18.037-2.09 1.022-2.09 2.201v.916m7.5 0a48.667 48.667 0 00-7.5 0"></path></svg>
                <span class="sr-only">Hapus</span>
              </button>
            </form>
          </div>
        </td>
      </tr>
    @empty
      <tr>
        <td colspan="5" class="px-5 py-10 text-center text-slate-400">Tidak ada user ditemukan.</td>
      </tr>
    @endforelse
    </tbody>
  </table>
  <div class="p-4">{{ $users->onEachSide(1)->links() }}</div>
</div>
@endsection
