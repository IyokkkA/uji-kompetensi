@extends('layouts.admin')
@section('title','Kelola Makanan')
@section('subtitle','Database makanan dan minuman yang dapat dipilih user di aplikasi Android')

@section('content')
<div class="bg-white rounded-xl shadow-sm border p-5 mb-4">
  <form class="flex flex-wrap gap-3" method="GET">
    <input name="search" value="{{ $search }}" placeholder="Cari nama makanan..." class="border rounded-xl px-4 py-2 text-sm flex-1 min-w-[250px] outline-none focus:ring-2 focus:ring-green-500">
    <select name="category" class="border rounded-xl px-3 py-2 text-sm">
      <option value="">Semua kategori</option>
      @foreach($categories as $cat)
        <option value="{{ $cat }}" @selected($category===$cat)>{{ ucfirst(str_replace('_', ' ', $cat)) }}</option>
      @endforeach
    </select>
    <select name="packaged" class="border rounded-xl px-3 py-2 text-sm">
      <option value="">Semua jenis produk</option>
      <option value="yes" @selected($packaged==='yes')>Produk kemasan</option>
      <option value="no" @selected($packaged==='no')>Bukan kemasan</option>
    </select>
    <label class="flex items-center gap-2 text-xs text-slate-600 border rounded-xl px-3 py-2">
      <input type="checkbox" name="no_code" value="1" @checked($noCode) class="rounded text-green-600">
      Belum ada nomor izin
    </label>
    <button class="bg-green-600 hover:bg-green-700 text-white text-sm font-bold px-5 py-2 rounded-xl">Cari</button>
    <a href="/admin/foods/create" class="ml-auto shrink-0 bg-slate-900 hover:bg-slate-800 text-white text-sm font-bold px-5 py-2 rounded-xl whitespace-nowrap">+ Tambah makanan</a>
  </form>
</div>

{{-- Enam kolom saja (dulu 9): makro digabung dalam satu sel dan informasi kemasan
     dipindah ke baris kecil di bawah nama. Tabel jadi bisa dibaca di layar sempit dan
     HTML-nya jauh lebih ringkas. --}}
<div class="bg-white rounded-xl shadow-sm border overflow-x-auto">
  <table class="w-full text-sm">
    <thead>
      <tr class="bg-slate-50 text-left text-xs uppercase text-slate-400">
        <th class="px-5 py-3">Makanan</th>
        <th class="px-5 py-3">Kategori</th>
        <th class="px-5 py-3 text-right">Kalori</th>
        <th class="px-5 py-3 text-right whitespace-nowrap" title="Protein / Karbohidrat / Lemak per sajian (gram)">Gizi (P/K/L)</th>
        <th class="px-5 py-3 text-center">Status</th>
        <th class="px-5 py-3 text-right whitespace-nowrap">Aksi</th>
      </tr>
    </thead>
    <tbody>
    @forelse($foods as $f)
      <tr class="border-t hover:bg-slate-50 align-top">
        <td class="px-5 py-3">
          <div class="font-medium text-slate-800">{{ $f->name }}</div>
          @if($f->is_packaged)
            <div class="mt-0.5 text-[11px] text-slate-500">
              <span class="font-semibold text-emerald-700">Kemasan</span>
              &middot; {{ $f->package_label ?: 'tanpa label' }}
              @if($f->package_code)
                &middot; <span class="font-mono">{{ $f->package_code }}</span>
                @if($f->package_verified_at)
                  <span class="text-emerald-700">&check; BPOM</span>
                @else
                  <span class="text-amber-600">belum dicek</span>
                @endif
              @else
                &middot; <span class="text-amber-600">nomor izin belum ada</span>
              @endif
            </div>
          @endif
        </td>
        <td class="px-5 py-3">
          <span class="px-2.5 py-1 rounded-full bg-slate-100 text-slate-600 text-xs">{{ ucfirst(str_replace('_', ' ', $f->category)) }}</span>
        </td>
        <td class="px-5 py-3 text-right font-medium text-orange-600 whitespace-nowrap">{{ number_format($f->calories) }} kkal</td>
        <td class="px-5 py-3 text-right text-xs text-slate-600 whitespace-nowrap">
          {{ number_format($f->protein_g, 1) }} / {{ number_format($f->carbs_g, 1) }} / {{ number_format($f->fat_g, 1) }} g
        </td>
        <td class="px-5 py-3 text-center">
          <span class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-bold
            {{ $f->is_active ? 'bg-green-50 text-green-700' : 'bg-slate-100 text-slate-600' }}">
            {{ $f->is_active ? 'Aktif' : 'Nonaktif' }}
          </span>
        </td>
        <td class="px-5 py-3 text-right whitespace-nowrap">
          <div class="inline-flex items-center gap-2">
          <a href="/admin/foods/{{ $f->id }}/edit"
             class="px-2.5 py-1.5 rounded-lg border border-slate-200 text-slate-600 text-xs font-semibold hover:bg-slate-50 transition">Edit</a>
          <form action="/admin/foods/{{ $f->id }}/toggle-status" method="POST"
                onsubmit="return confirm('{{ $f->is_active ? 'Nonaktifkan' : 'Aktifkan kembali' }} makanan ini?')">
            @csrf @method('POST')
            <button type="submit" class="px-2.5 py-1.5 rounded-lg border text-xs font-semibold transition {{ $f->is_active ? 'border-slate-200 text-slate-600 hover:bg-slate-50' : 'border-green-200 text-green-700 hover:bg-green-50' }}">
              {{ $f->is_active ? 'Nonaktifkan' : 'Aktifkan' }}
            </button>
          </form>
          <form action="/admin/foods/{{ $f->id }}" method="POST" class="inline" onsubmit="return confirm('Hapus makanan ini?')">
            @csrf @method('DELETE')
            <button type="submit" title="Hapus makanan"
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
        <td colspan="6" class="px-5 py-10 text-center text-slate-400">Tidak ada makanan ditemukan.</td>
      </tr>
    @endforelse
    </tbody>
  </table>
  <div class="p-4">{{ $foods->onEachSide(1)->links() }}</div>
</div>
@endsection
