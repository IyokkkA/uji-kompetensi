@extends('layouts.admin')
@section('title','Data Nutrisi')
@section('subtitle','Log makanan & minuman semua user')

@section('content')
{{-- Filter: kata kunci, rentang tanggal, jenis waktu makan. --}}
<form method="GET" class="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 mb-5 flex flex-wrap items-end gap-3">
  <div class="flex-1 min-w-[200px]">
    <label class="block text-xs font-semibold text-slate-500 mb-1">Cari</label>
    <input type="text" name="q" value="{{ $q }}" placeholder="Nama user, email, atau makanan"
           class="w-full rounded-lg border-slate-300 text-sm px-3 py-2">
  </div>
  <div>
    <label class="block text-xs font-semibold text-slate-500 mb-1">Dari</label>
    <input type="date" name="from" value="{{ $from }}" class="rounded-lg border-slate-300 text-sm px-3 py-2">
  </div>
  <div>
    <label class="block text-xs font-semibold text-slate-500 mb-1">Sampai</label>
    <input type="date" name="to" value="{{ $to }}" class="rounded-lg border-slate-300 text-sm px-3 py-2">
  </div>
  <div>
    <label class="block text-xs font-semibold text-slate-500 mb-1">Waktu makan</label>
    <select name="meal" class="rounded-lg border-slate-300 text-sm px-3 py-2">
      <option value="">Semua</option>
      @foreach($meals as $option)
        <option value="{{ $option }}" @selected($meal === $option)>{{ $option }}</option>
      @endforeach
    </select>
  </div>
  <button class="bg-green-600 hover:bg-green-700 text-white text-sm font-semibold px-4 py-2 rounded-lg">Terapkan</button>
  @if($q || $from || $to || $meal)
    <a href="{{ route('admin.nutrition.index') }}" class="text-sm text-slate-500 hover:text-slate-700 px-2 py-2">Reset</a>
  @endif
</form>

<div class="bg-white rounded-2xl shadow-sm border overflow-x-auto">
<table class="w-full text-sm">
<thead><tr class="bg-slate-50 text-left text-xs uppercase text-slate-400"><th class="px-5 py-3">Tanggal</th><th class="px-5 py-3">User</th><th class="px-5 py-3">Makanan</th><th class="px-5 py-3">Kalori</th><th class="px-5 py-3">Makro (P/K/L)</th><th class="px-5 py-3">Air</th><th class="px-5 py-3 text-right">Aksi</th></tr></thead>
<tbody>@forelse($logs as $l)<tr class="border-t hover:bg-slate-50">
<td class="px-5 py-3 whitespace-nowrap">{{ $l->log_date->format('d M Y') }}<br><span class="text-xs text-slate-400">{{ $l->meal_type }}</span></td>
<td class="px-5 py-3 font-bold">{{ $l->user->name ?? '-' }}</td>
<td class="px-5 py-3">{{ $l->food_name }}</td>
<td class="px-5 py-3 font-extrabold text-orange-500">{{ $l->calories }} kkal</td>
<td class="px-5 py-3 text-xs">{{ $l->protein_g }}g / {{ $l->carbs_g }}g / {{ $l->fat_g }}g</td>
<td class="px-5 py-3 text-sky-600 font-bold">💧 {{ $l->water_ml }} ml</td>
<td class="px-5 py-3 text-right whitespace-nowrap">
<a href="{{ route('admin.nutrition.edit', $l) }}" class="text-blue-600 font-bold text-xs">Edit</a> ·
<form action="{{ route('admin.nutrition.destroy', $l) }}" method="POST" class="inline" onsubmit="return confirm('Hapus log nutrisi ini?')">@csrf @method('DELETE')
<button class="text-red-600 font-bold text-xs">Hapus</button>
</form>
</td>
</tr>
@empty<tr><td colspan="7" class="p-10 text-center text-slate-400">
  @if($q || $from || $to || $meal)
    Tidak ada catatan yang cocok dengan filter ini.
  @else
    Belum ada data.
  @endif
</td></tr>@endforelse</tbody>
</table><div class="p-4">{{ $logs->onEachSide(1)->links() }}</div></div>
@endsection
