@extends('layouts.admin')
@section('title','Edit Aktivitas')
@section('subtitle','Perbarui log aktivitas user')

@section('content')
<div class="bg-white rounded-2xl border shadow-sm p-6 max-w-2xl">
<form method="POST" action="/admin/activities/{{ $log->id }}" class="grid grid-cols-2 gap-4">@csrf @method('PUT')
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Tanggal</label><input name="log_date" type="date" required value="{{ old('log_date', $log->log_date->format('Y-m-d')) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Tipe Aktivitas</label><input name="activity_type" required value="{{ old('activity_type', $log->activity_type) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Durasi (menit)</label><input name="duration_min" type="number" required value="{{ old('duration_min', $log->duration_min) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Kalori Terbakar</label><input name="calories_burned" type="number" required value="{{ old('calories_burned', $log->calories_burned) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2 sm:col-span-1"><label class="text-sm font-bold">Langkah</label><input name="steps" type="number" value="{{ old('steps', $log->steps) }}" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm"></div>
  <div class="col-span-2"><label class="text-sm font-bold">Catatan</label><textarea name="notes" rows="3" class="mt-1 w-full border rounded-xl px-4 py-2.5 text-sm">{{ old('notes', $log->notes) }}</textarea></div>
  <div class="col-span-2 sm:col-span-1"><p class="text-xs text-slate-400">User: <b>{{ $log->user->name ?? '-' }}</b> ({{ $log->user->email ?? '-' }})</p></div>
  @if($errors->any())<div class="col-span-2 bg-red-50 border border-red-200 text-red-600 text-sm rounded-xl p-3">@foreach($errors->all() as $e)<p>• {{ $e }}</p>@endforeach</div>@endif
  <div class="col-span-2 flex gap-2"><button class="bg-green-600 text-white font-bold px-6 py-2.5 rounded-xl text-sm">Simpan</button>
  <a href="/admin/activities" class="bg-slate-100 font-bold px-6 py-2.5 rounded-xl text-sm">Batal</a></div>
</form>
</div>
@endsection
