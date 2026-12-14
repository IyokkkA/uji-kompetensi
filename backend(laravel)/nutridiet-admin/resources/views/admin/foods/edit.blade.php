@extends('layouts.admin')
@section('title','Edit Makanan')
@section('subtitle','Ubah data nutrisi makanan: {{ $food->name }}')

@section('content')
<div class="bg-white rounded-xl shadow-sm border p-5 max-w-2xl">
  <form action="/admin/foods/{{ $food->id }}" method="POST" class="space-y-4">
    @csrf @method('PUT')

    <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Nama Makanan</label>
        <input name="name" value="{{ old('name', $food->name) }}" required
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Kategori</label>
        <select name="category" required class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
          <option value="makanan_pokok" {{ old('category', $food->category)==='makanan_pokok'?'selected':'' }}>Makanan Pokok</option>
          <option value="lauk_pauk" {{ old('category', $food->category)==='lauk_pauk'?'selected':'' }}>Lauk Pauk</option>
          <option value="sayur" {{ old('category', $food->category)==='sayur'?'selected':'' }}>Sayur</option>
          <option value="buah" {{ old('category', $food->category)==='buah'?'selected':'' }}>Buah</option>
          <option value="minuman" {{ old('category', $food->category)==='minuman'?'selected':'' }}>Minuman</option>
          <option value="camilan" {{ old('category', $food->category)==='camilan'?'selected':'' }}>Camilan</option>
        </select>
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Kalori (kkal)</label>
        <input name="calories" type="number" value="{{ old('calories', $food->calories) }}" required min="0" max="2000"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Ukuran Porsi (ml)</label>
        <input name="serving_size_ml" type="number" value="{{ old('serving_size_ml', $food->serving_size_ml) }}" required min="1" max="1000"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Protein (g)</label>
        <input name="protein_g" type="number" step="0.1" value="{{ old('protein_g', $food->protein_g) }}" required min="0" max="100"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Karbohidrat (g)</label>
        <input name="carbs_g" type="number" step="0.1" value="{{ old('carbs_g', $food->carbs_g) }}" required min="0" max="200"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Lemak (g)</label>
        <input name="fat_g" type="number" step="0.1" value="{{ old('fat_g', $food->fat_g) }}" required min="0" max="100"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Serat (g)</label>
        <input name="fiber_g" type="number" step="0.1" value="{{ old('fiber_g', $food->fiber_g) }}" min="0" max="50"
          class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      </div>

      <div class="md:col-span-2">
        <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Deskripsi</label>
        <textarea name="description" rows="2">{{ old('description', $food->description) }}</textarea>
      </div>

      @include('admin.foods._packaged')

      <div class="md:col-span-2 flex items-center gap-2">
        <input name="is_active" type="checkbox" value="1" {{ old('is_active', $food->is_active) ? 'checked' : '' }}
          class="rounded text-green-600 focus:ring-green-500">
        <label class="text-sm text-slate-700">Aktif untuk user</label>
      </div>
    </div>

    <div class="flex justify-end pt-4 border-t border-slate-100">
      <a href="/admin/foods" class="text-slate-600 font-bold text-sm mr-4">Batal</a>
      <button type="submit" class="bg-green-600 text-white text-sm font-bold px-6 py-2 rounded-xl hover:bg-green-700">Update Makanan</button>
    </div>
  </form>
</div>
@endsection
