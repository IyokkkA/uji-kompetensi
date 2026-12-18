<?php

/*
|--------------------------------------------------------------------------
| Pesan Validasi (Bahasa Indonesia)
|--------------------------------------------------------------------------
|
| Tanpa berkas ini, seluruh pesan kesalahan di panel admin tampil dalam bahasa
| Inggris ("The email has already been taken.") di tengah antarmuka berbahasa
| Indonesia. Hanya kunci yang benar-benar dipakai formulir panel ini yang
| diterjemahkan, plus nama atribut di bagian bawah supaya pesannya enak dibaca
| ("Nama makanan wajib diisi." bukan "The name field is required.").
|
*/

return [

    'accepted' => ':attribute harus disetujui.',
    'boolean' => 'Kolom :attribute harus berupa ya atau tidak.',
    'confirmed' => 'Konfirmasi :attribute tidak cocok.',
    'date' => 'Kolom :attribute bukan tanggal yang valid.',
    'email' => 'Kolom :attribute harus berupa alamat email yang valid.',
    'exists' => ':attribute yang dipilih tidak tersedia.',
    'in' => ':attribute yang dipilih tidak valid.',
    'integer' => 'Kolom :attribute harus berupa bilangan bulat.',
    'max' => [
        'array' => 'Kolom :attribute tidak boleh lebih dari :max item.',
        'file' => 'Ukuran :attribute tidak boleh lebih dari :max kilobyte.',
        'numeric' => 'Kolom :attribute tidak boleh lebih dari :max.',
        'string' => 'Kolom :attribute tidak boleh lebih dari :max karakter.',
    ],
    'min' => [
        'array' => 'Kolom :attribute harus punya minimal :min item.',
        'file' => 'Ukuran :attribute minimal :min kilobyte.',
        'numeric' => 'Kolom :attribute minimal :min.',
        'string' => 'Kolom :attribute minimal :min karakter.',
    ],
    'numeric' => 'Kolom :attribute harus berupa angka.',
    'required' => 'Kolom :attribute wajib diisi.',
    'string' => 'Kolom :attribute harus berupa teks.',
    'unique' => ':attribute sudah dipakai.',

    /*
    |--------------------------------------------------------------------------
    | Nama Atribut
    |--------------------------------------------------------------------------
    */

    'attributes' => [
        'name' => 'nama',
        'email' => 'email',
        'password' => 'kata sandi',
        'phone' => 'nomor HP',
        'goal' => 'target',
        'status' => 'status',
        'category' => 'kategori',
        'calories' => 'kalori',
        'protein_g' => 'protein',
        'carbs_g' => 'karbohidrat',
        'fat_g' => 'lemak',
        'fiber_g' => 'serat',
        'serving_size_ml' => 'ukuran sajian',
        'basis_grams' => 'basis gram',
        'is_packaged' => 'status kemasan',
        'package_label' => 'label kemasan',
        'package_code' => 'nomor izin',
        'package_code_type' => 'jenis nomor izin',
        'description' => 'deskripsi',
        'is_active' => 'status aktif',
        'height_cm' => 'tinggi badan',
        'weight_kg' => 'berat badan',
        'target_weight' => 'berat target',
        'target_calories' => 'target kalori',
        'water_target' => 'target air',
        'rate_kg_per_week' => 'kecepatan penurunan berat',
        'log_date' => 'tanggal',
        'meal_type' => 'waktu makan',
        'food_name' => 'nama makanan',
        'water_ml' => 'air',
        'activity_type' => 'jenis aktivitas',
        'duration_min' => 'durasi',
        'calories_burned' => 'kalori terbakar',
        'steps' => 'langkah',
        'notes' => 'catatan',
        'days' => 'jumlah hari',
        'food_id' => 'makanan',
        'plan_code' => 'paket',
        'note' => 'catatan',
    ],

];
