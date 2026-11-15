@extends('layouts.admin')
@section('title','Kelola Makanan')
@section('subtitle','Database makanan dan minuman yang dapat dipilih user di aplikasi Android')

@section('content')
<div class="bg-white rounded-xl shadow-sm border p-5 mb-4">
  <form class="flex flex-wrap gap-3" method="GET">
    <input name="search" value="{{ $search }}" placeholder="Cari nama makanan..." class="border rounded-xl px-4 py-2 text-sm flex-1 min-w-[250px] outline-none focus:ring-2 focus:ring-green-500">
    <select name="category" class="border rounded-xl px-3 py-2 text-sm">
      <option value="">Semua Kategori</option>
      @foreach($categories as $cat)
        <option value="{{ $cat }}" @selected($category===$cat)>{{ ucfirst(str_replace('_', ' ', $cat)) }}</option>
      @endforeach
    </select>
    <button class="bg-green-600 text-white text-sm font-bold px-5 py-2 rounded-xl">Cari</button>
    <a href="/admin/foods/create" class="bg-slate-900 text-white text-sm font-bold px-5 py-2 rounded-xl">+ Tambah Makanan</a>
  </form>
</div>

<div class="bg-white rounded-xl shadow-sm border overflow-hidden">
  <table class="w-full text-sm">
    <thead>
      <tr class="bg-slate-50 text-left text-xs uppercase text-slate-400">
        <th class="px-5 py-3">Nama Makanan</th>
        <th class="px-5 py-3">Kategori</th>
        <th class="px-5 py-3 text-right">Kalori</th>
        <th class="px-5 py-3 text-right">Protein</th>
        <th class="px-5 py-3 text-right">Karbo</th>
        <th class="px-5 py-3 text-right">Lemak</th>
        <th class="px-5 py-3 text-center">Status</th>
        <th class="px-5 py-3 text-right whitespace-nowrap">Aksi</th>
      </tr>
    </thead>
    <tbody>
    @forelse($foods as $f)
      <tr class="border-t hover:bg-slate-50">
        <td class="px-5 py-3 font-medium">{{ $f->name }}</td>
        <td class="px-5 py-3 text-xs">
          <span class="px-2.5 py-1 rounded-full bg-slate-100 text-slate-600">{{ ucfirst(str_replace('_', ' ', $f->category)) }}</span>
        </td>
        <td class="px-5 py-3 text-right font-medium text-orange-600">{{ number_format($f->calories) }} kkal</td>
        <td class="px-5 py-3 text-right">{{ number_format($f->protein_g, 1) }} g</td>
        <td class="px-5 py-3 text-right">{{ number_format($f->carbs_g, 1) }} g</td>
        <td class="px-5 py-3 text-right">{{ number_format($f->fat_g, 1) }} g</td>
        <td class="px-5 py-3 text-center">
          <span class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-bold
            {{ $f->is_active ? 'bg-green-50 text-green-700' : 'bg-slate-100 text-slate-600' }}">
            {{ $f->is_active ? 'Aktif' : 'Nonaktif' }}
          </span>
        </td>
        <td class="px-5 py-3 text-right whitespace-nowrap">
          <a href="/admin/foods/{{ $f->id }}/edit" class="text-blue-600 font-bold text-xs">Edit</a>
          @if($f->is_active)
            <form action="/admin/foods/{{ $f->id }}/toggle-status" method="POST" class="inline" onsubmit="return confirm('Nonaktifkan makanan ini?')">
              @csrf @method('POST')
              <button type="submit" class="text-red-600 font-bold text-xs">Nonaktifkan</button>
            </form>
          @else
            <form action="/admin/foods/{{ $f->id }}/toggle-status" method="POST" class="inline" onsubmit="return confirm('Aktifkan kembali makanan ini?')">
              @csrf @method('POST')
              <button type="submit" class="text-green-600 font-bold text-xs">Aktifkan</button>
            </form>
          @endif
          <form action="/admin/foods/{{ $f->id }}" method="POST" class="inline" onsubmit="return confirm('Hapus makanan ini?')">
            @csrf @method('DELETE')
            <button type="submit" class="text-red-600 font-bold text-xs ml-1">Hapus</button>
          </form>
        </td>
      </tr>
    @empty
      <tr>
        <td colspan="8" class="px-5 py-10 text-center text-slate-400">Tidak ada makanan ditemukan.</td>
      </tr>
    @endforelse
    </tbody>
  </table>
  <div class="p-4">{{ $foods->links() }}</div>
</div>
@endsection
