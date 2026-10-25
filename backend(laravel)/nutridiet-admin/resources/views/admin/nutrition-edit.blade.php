@extends('layouts.admin')
@section('title','Edit Nutrisi')
@section('subtitle','Perbarui log nutrisi user')

@section('content')
<div class="bg-white rounded-2xl border shadow-sm p-6 max-w-2xl">
<form method="POST" action="/admin/nutrition/{{ $log->id }}" class="grid grid-cols-2 gap-4">@csrf @method('PUT')
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Tanggal</label><input name="log_date" type="date" required value="{{ old('log_date', $log->log_date->format('Y-m-d')) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Tipe Makanan</label><input name="meal_type" required value="{{ old('meal_type', $log->meal_type) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Nama Makanan</label><input name="food_name" required value="{{ old('food_name', $log->food_name) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Kalori</label><input name="calories" type="number" required value="{{ old('calories', $log->calories) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div><label class="text-sm font-bold">Protein (g)</label><input name="protein_g" type="number" step="0.1" value="{{ old('protein_g', $log->protein_g) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div><label class="text-sm font-bold">Karbohidrat (g)</label><input name="carbs_g" type="number" step="0.1" value="{{ old('carbs_g', $log->carbs_g) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div><label class="text-sm font-bold">Lemak (g)</label><input name="fat_g" type="number" step="0.1" value="{{ old('fat_g', $log->fat_g) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div><label class="text-sm font-bold">Air (ml)</label><input name="water_ml" type="number" value="{{ old('water_ml', $log->water_ml) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><p class="text-xs text-slate-400">User: <b>{{ $log->user->name ?? '-' }}</b> ({{ $log->user->email ?? '-' }})</p></div>
  @if($errors->any())<div class="col-span-2 bg-red-50 border border-red-200 text-red-600 text-sm rounded-xl p-3">@foreach($errors->all() as $e)<p>• {{ $e }}</p>@endforeach</div>@endif
  <div class="col-span-2 flex gap-2"><button class="bg-green-600 text-white font-bold px-6 py-2.5 rounded-xl text-sm">Simpan</button>
  <a href="/admin/nutrition" class="bg-slate-100 font-bold px-6 py-2.5 rounded-xl text-sm">Batal</a></div>
</form>
</div>
@endsection
