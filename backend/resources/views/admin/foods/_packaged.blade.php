{{--
    Bagian khusus produk kemasan.

    Nomor BPOM/SNI dicetak di kemasan; kolom ini yang membuat aplikasi bisa menampilkan
    "Produk kemasan · 1 bungkus (30 g)" dan menyembunyikan pemilih satuan rumah tangga.
    Kosongkan kalau nomor belum terbaca — lebih baik kosong daripada salah.
--}}
<div class="md:col-span-2 border-t border-slate-100 pt-4">
  <h3 class="text-sm font-bold text-slate-700 mb-1">Produk kemasan (pabrik)</h3>
  <p class="text-xs text-slate-400 mb-3">
    Isi kalau produk punya kemasan dengan informasi nilai gizi. Nomor izin edar dicek dari
    kemasan — jangan dikira-kira.
  </p>

  <div class="grid md:grid-cols-2 gap-4">
    <div>
      <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Berat acuan gizi (gram)</label>
      <input name="basis_grams" type="number" min="1" max="5000"
        value="{{ old('basis_grams', $food->basis_grams ?? 100) }}"
        class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
      <p class="text-[11px] text-slate-400 mt-1">Kalori di atas berlaku untuk berapa gram (isi kemasan).</p>
    </div>

    <div>
      <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Porsi kemasan</label>
      <input name="package_label" value="{{ old('package_label', $food->package_label ?? '') }}"
        placeholder="Contoh: 1 bungkus (68 g)"
        class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
    </div>

    <div>
      <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Jenis izin edar</label>
      <select name="package_code_type" class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
        <option value="" @selected(old('package_code_type', $food->package_code_type ?? '')==='')>—</option>
        <option value="bpom" @selected(old('package_code_type', $food->package_code_type ?? '')==='bpom')>BPOM (MD/ML)</option>
        <option value="sni" @selected(old('package_code_type', $food->package_code_type ?? '')==='sni')>SNI</option>
        <option value="halal" @selected(old('package_code_type', $food->package_code_type ?? '')==='halal')>Sertifikat halal</option>
        <option value="lainnya" @selected(old('package_code_type', $food->package_code_type ?? '')==='lainnya')>Lainnya</option>
      </select>
    </div>

    <div>
      <label class="block text-xs font-semibold text-slate-400 uppercase mb-1">Nomor izin</label>
      <input name="package_code" value="{{ old('package_code', $food->package_code ?? '') }}"
        placeholder="BPOM RI MD 231509029002"
        class="w-full border rounded-xl px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-green-500">
    </div>

    @if(!empty($food) && $food->package_verified_at)
      <div class="md:col-span-2 bg-emerald-50 border border-emerald-100 rounded-xl p-3 text-xs text-emerald-800">
        <div class="font-bold mb-1">Cocok dengan database resmi BPOM</div>
        <div>Pendaftar: {{ $food->package_registrar ?: '—' }}</div>
        <div>Berlaku sampai: {{ $food->package_valid_until?->format('d/m/Y') ?: '—' }}</div>
        <div>Dicek: {{ $food->package_verified_at->format('d/m/Y H:i') }}</div>
      </div>
    @endif

    <div class="md:col-span-2 flex items-center gap-2">
      <input name="is_packaged" type="checkbox" value="1"
        {{ old('is_packaged', $food->is_packaged ?? false) ? 'checked' : '' }}
        class="rounded text-green-600 focus:ring-green-500">
      <label class="text-sm text-slate-700">Produk kemasan (satuan otomatis: bungkus/sachet/botol)</label>
    </div>
  </div>
</div>
