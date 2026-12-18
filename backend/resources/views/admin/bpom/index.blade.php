@extends('layouts.admin')
@section('title','Katalog BPOM')
@section('subtitle','Produk terdaftar BPOM yang bisa ditautkan ke data makanan')

@section('content')
<div class="max-w-7xl mx-auto">
  <div class="flex flex-wrap items-end justify-between gap-4 mb-6">
    <div class="max-w-xl">
      <p class="text-sm text-slate-500">
        Data pendaftaran resmi dari cekbpom.pom.go.id. BPOM tidak menerbitkan nilai gizi,
        jadi nilai gizi tetap diisi dari label kemasan.
      </p>
    </div>
    <div class="flex gap-2 text-xs">
      <span class="px-3 py-2 rounded-lg bg-slate-100 text-slate-700">Total <b>{{ number_format($stats['total']) }}</b></span>
      <span class="px-3 py-2 rounded-lg bg-green-50 text-green-700">Dipakai <b>{{ number_format($stats['used']) }}</b></span>
      <span class="px-3 py-2 rounded-lg bg-amber-50 text-amber-700">Punya gizi <b>{{ number_format($stats['nutrition']) }}</b></span>
    </div>
  </div>

  <form method="GET" class="flex flex-wrap gap-2 mb-4">
    <input type="text" name="search" value="{{ $search }}" placeholder="Cari nama, merek, nomor izin..."
           class="flex-1 min-w-[240px] rounded-xl border-slate-200 text-sm px-4 py-2">
    <select name="status" class="rounded-xl border-slate-200 text-sm px-3 py-2">
      <option value="">Semua</option>
      <option value="used" @selected($filter === 'used')>Sudah dipakai</option>
      <option value="nutrition" @selected($filter === 'nutrition')>Sudah punya gizi</option>
      <option value="missing" @selected($filter === 'missing')>Belum ada gizi</option>
    </select>
    <button class="rounded-xl bg-green-700 text-white text-sm px-4 py-2">Cari</button>
  </form>

  <div class="overflow-x-auto rounded-xl border border-slate-200 bg-white">
    <table class="min-w-full text-sm">
      <thead class="bg-slate-50 text-slate-500 text-xs uppercase">
        <tr>
          <th class="text-left px-4 py-3">Produk</th>
          <th class="text-left px-4 py-3">Nomor izin</th>
          <th class="text-left px-4 py-3">Berlaku s.d.</th>
          <th class="text-left px-4 py-3">Gizi</th>
          <th class="text-left px-4 py-3">Tautan makanan</th>
        </tr>
      </thead>
      <tbody class="divide-y divide-slate-100">
        @forelse ($items as $item)
          <tr class="hover:bg-slate-50">
            <td class="px-4 py-3">
              <div class="font-medium text-slate-800">{{ $item->name }}</div>
              @if ($item->brand || $item->registrar)
                <div class="text-[11px] text-slate-500">
                  {{ $item->brand ?: '—' }}@if($item->registrar) &middot; {{ \Illuminate\Support\Str::limit($item->registrar, 40) }}@endif
                </div>
              @endif
            </td>
            <td class="px-4 py-3 font-mono text-xs text-slate-700">{{ $item->package_code }}</td>
            <td class="px-4 py-3 text-slate-500 text-xs">{{ $item->valid_until ?: '—' }}</td>
            <td class="px-4 py-3">
              @if ($item->kcal_100g)
                <span class="px-2 py-1 rounded bg-green-50 text-green-700 text-xs">{{ $item->kcal_100g }} kkal/100g</span>
              @else
                <span class="px-2 py-1 rounded bg-amber-50 text-amber-700 text-xs">belum ada</span>
              @endif
            </td>
            <td class="px-4 py-3">
              @if ($item->food_id)
                <span class="text-xs text-green-700 font-semibold">terhubung &middot; makanan #{{ $item->food_id }}</span>
              @else
                {{-- Menautkan produk BPOM ke bahan makanan. Sebelumnya route-nya ada
                     tetapi tidak punya antarmuka sama sekali. --}}
                <form method="POST" action="{{ route('admin.bpom.link', $item) }}" class="flex items-center gap-1">
                  @csrf
                  <input type="number" name="food_id" min="1" placeholder="ID"
                         class="w-20 rounded border-slate-300 text-xs px-2 py-1" required>
                  <button class="rounded bg-slate-800 text-white text-xs px-2 py-1">Tautkan</button>
                </form>
                <p class="text-[10px] text-slate-400 mt-1">ID makanan dilihat di menu Kelola Makanan</p>
              @endif
            </td>
          </tr>
        @empty
          <tr><td colspan="5" class="px-4 py-6 text-center text-slate-500">Tidak ada produk yang cocok.</td></tr>
        @endforelse
      </tbody>
    </table>
  </div>

  <div class="mt-4">{{ $items->onEachSide(1)->links() }}</div>
</div>
@endsection
