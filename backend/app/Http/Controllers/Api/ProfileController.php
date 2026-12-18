<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Support\NutritionPlanner;
use App\Mail\OtpMail;
use App\Models\OtpCode;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Mail;
use Illuminate\Validation\Rule;

/**
 * Menyimpan jawaban onboarding (data pribadi) dan hasil perhitungan program.
 *
 * Hitungannya dilakukan di server lewat NutritionPlanner, jadi angka di aplikasi,
 * di panel admin, dan di laporan selalu sama.
 */
class ProfileController extends Controller
{
    private const GOALS = ['weight_loss', 'maintenance', 'healthy_bulk'];

    private const PROFESSIONS = [
        'student', 'office', 'wfh', 'teacher', 'sales', 'physical', 'driver', 'shift', 'homemaker', 'other',
    ];

    public function store(Request $request)
    {
        $data = $request->validate([
            'name' => 'nullable|string|max:255',
            'phone' => 'nullable|string|max:30',
            'gender' => ['required', Rule::in(['male', 'female'])],
            'age' => 'required|integer|min:13|max:100',
            'height_cm' => 'required|numeric|min:100|max:250',
            'weight_kg' => 'required|numeric|min:25|max:300',
            'target_weight' => 'required|numeric|min:25|max:300',
            'rate_kg_per_week' => 'nullable|numeric|min:0.1|max:1.5',
            'goal' => ['required', Rule::in(self::GOALS)],
            'profession' => ['required', Rule::in(self::PROFESSIONS)],
            'exercise_days' => 'required|integer|min:0|max:7',
            'exercise_minutes' => 'required|integer|min:0|max:180',
            'diet_preference' => ['required', Rule::in([
                'normal', 'high_protein', 'low_carb', 'vegetarian',
                // tambahan: pola makan yang lebih spesifik
                'tidak_seimbang', 'tinggi_serat', 'vegan', 'bebas',
            ])],
            'meals_per_day' => 'required|integer|min:3|max:5',
            'sleep_hours' => 'required|numeric|min:3|max:12',
        ]);

        $plan = NutritionPlanner::build($data);

        $user = $request->user();
        $user->fill([
            'gender' => $data['gender'],
            'age' => $data['age'],
            'height_cm' => $data['height_cm'],
            'weight_kg' => $data['weight_kg'],
            'target_weight' => $data['target_weight'],
            'rate_kg_per_week' => $data['rate_kg_per_week'] ?? 0.5,
            'goal' => $data['goal'],
            'profession' => $data['profession'],
            'exercise_days' => $data['exercise_days'],
            'exercise_minutes' => $data['exercise_minutes'],
            'diet_preference' => $data['diet_preference'],
            'meals_per_day' => $data['meals_per_day'],
            'sleep_hours' => $data['sleep_hours'],
            'target_calories' => $plan['calories'],
            'protein_target' => $plan['protein_g'],
            'carbs_target' => $plan['carbs_g'],
            'fat_target' => $plan['fat_g'],
            'water_target' => $plan['water_ml'],
            'step_target' => $plan['step_target'],
            'program_plan' => $plan,
            'onboarded_at' => now(),
        ]);

        if (! empty($data['name'])) {
            $user->name = $data['name'];
        }
        if (array_key_exists('phone', $data)) {
            $user->phone = $data['phone'];
        }

        $user->save();

        return response()->json([
            'message' => 'Program berhasil dibuat',
            'plan' => $plan,
            'user' => $user->fresh(),
        ]);
    }

    /** GET /api/profile/plan - hasil perhitungan tersimpan. */
    public function show(Request $request)
    {
        $user = $request->user();

        if (! $user->program_plan) {
            return response()->json(['message' => 'Program belum dibuat.'], 404);
        }

        return response()->json([
            'plan' => $user->program_plan,
            'user' => $user,
        ]);
    }

    /**
     * PATCH /api/profile - ubah data akun yang terlihat di layar Profil.
     *
     * Berbeda dari store() yang menghitung ulang program, endpoint ini hanya menyimpan
     * identitas (nama, telepon, email) dan bersifat parsial: field yang tidak dikirim
     * tidak diubah.
     */
    public function update(Request $request)
    {
        $user = $request->user();

        $data = $request->validate([
            'name' => 'sometimes|required|string|max:255',
            'phone' => 'sometimes|nullable|string|max:30|unique:users,phone,' . $user->id,
            'email' => 'sometimes|required|email|max:255|unique:users,email,' . $user->id,
        ]);

        $user->fill($data);
        $user->save();

        return response()->json([
            'message' => 'Profil diperbarui',
            'user' => $user->fresh(),
        ]);
    }

    /**
     * POST /api/profile/avatar - unggah foto profil (multipart, field `avatar`).
     *
     * File disimpan di disk `public` (storage/app/public/avatars) dan kolom
     * `users.avatar` menyimpan path relatifnya, mis. `avatars/AbC123.jpg`.
     * Aplikasi membentuk URL lengkapnya sendiri dari base URL yang sedang dipakai,
     * jadi alamat ini tetap benar walau backend pindah dari 127.0.0.1 ke domain lain.
     */
    // ------------------------------------------------------------------ privat

    /** POST /api/profile/otp — kirim kode ke email akun sebelum data privat diubah. */
    public function requestOtp(Request $request)
    {
        $user = $request->user();
        $code = (string) random_int(100000, 999999);

        $otp = OtpCode::create([
            'email' => $user->email,
            'purpose' => 'profile',
            'code_hash' => Hash::make($code),
            'expires_at' => now()->addMinutes(5),
        ]);

        // Lihat config/app.php → otp_log_code. Default mati.
        if (config('app.otp_log_code')) {
            \Log::warning('OTP profil untuk ' . $user->email . ': ' . $code);
        }

        try {
            Mail::to($user->email)->send(
                new OtpMail($code, 'profile', $user->name, $user->email)
            );
        } catch (\Throwable $e) {
            $otp->delete();
            report($e);

            return response()->json([
                'message' => 'Kode gagal dikirim ke email. Periksa pengaturan email server.',
                'reason' => config('app.debug') ? $e->getMessage() : null,
            ], 502);
        }

        return response()->json([
            'message' => 'Kode dikirim ke ' . self::maskEmail($user->email),
            'email' => self::maskEmail($user->email),
            'expires_in' => 300,
        ]);
    }

    /**
     * PATCH /api/profile/private — ubah data privat. Wajib menyertakan otp_token
     * hasil POST /api/otp/verify (purpose "profile").
     *
     * Field yang boleh diubah: name, phone, email, password, age, gender, profession.
     */
    public function updatePrivate(Request $request)
    {
        $user = $request->user();

        $token = $request->input('otp_token');
        if (! OtpController::consumeToken($user->email, 'profile', $token)) {
            return response()->json([
                'message' => 'Kode verifikasi tidak valid atau sudah kedaluwarsa. Minta kode baru.',
            ], 422);
        }

        $data = $request->validate([
            'name' => 'sometimes|string|min:2|max:80',
            'phone' => 'sometimes|nullable|string|min:8|max:20',
            'email' => 'sometimes|email|max:120|unique:users,email,' . $user->id,
            'password' => 'sometimes|string|min:8|max:72',
            'age' => 'sometimes|nullable|integer|min:10|max:100',
            'gender' => 'sometimes|nullable|in:male,female,other',
            'profession' => 'sometimes|nullable|string|max:80',
        ], [
            'email.unique' => 'Email itu sudah dipakai akun lain.',
            'password.min' => 'Kata sandi minimal 8 karakter.',
        ]);

        if (empty($data)) {
            return response()->json(['message' => 'Tidak ada data yang diubah.'], 422);
        }

        if (isset($data['password'])) {
            $data['password'] = Hash::make($data['password']);
        }
        if (isset($data['email'])) {
            $data['email_verified_at'] = now();
        }

        $user->fill($data)->save();
        // Token sekali pakai: hanguskan setelah dipakai.
        OtpCode::where('email', $user->email)->where('purpose', 'profile')
            ->whereNotNull('token_hash')->latest('id')->first()?->update(['token_hash' => null]);

        return response()->json([
            'message' => 'Data pribadi diperbarui',
            'user' => $user->fresh(),
        ]);
    }

    /** a***@gmail.com — email asli tidak dikirim balik ke layar. */
    private static function maskEmail(string $email): string
    {
        [$name, $domain] = array_pad(explode('@', $email, 2), 2, '');
        $head = mb_substr($name, 0, 1);
        $tail = mb_strlen($name) > 3 ? mb_substr($name, -1) : '';

        return $head . str_repeat('*', max(2, mb_strlen($name) - 1)) . $tail
            . ($domain !== '' ? '@' . $domain : '');
    }

    public function avatar(Request $request)
    {
        // Catatan: ekstensi php_fileinfo tidak aktif di server ini, jadi aturan `image`
        // bawaan Laravel gagal ("Unable to guess the MIME type"). Validasi dilakukan
        // manual: batas ukuran + ciri byte awal file (magic number) yang hanya dimiliki
        // JPEG, PNG, atau WebP.
        $file = $request->file('avatar');
        abort_if(! $file, 422, 'File foto tidak ditemukan.');
        abort_if($file->getSize() > 4 * 1024 * 1024, 422, 'Ukuran foto maksimal 4 MB.');

        $head = file_get_contents($file->getRealPath(), false, null, 0, 12) ?: '';
        $isJpeg = str_starts_with($head, "\xFF\xD8\xFF");
        $isPng = str_starts_with($head, "\x89PNG");
        $isWebp = str_starts_with($head, 'RIFF') && substr($head, 8, 4) === 'WEBP';
        abort_if(! ($isJpeg || $isPng || $isWebp), 422, 'Format harus JPG, PNG, atau WebP.');

        $extension = $isPng ? 'png' : ($isWebp ? 'webp' : 'jpg');
        $user = $request->user();

        // File ditulis manual (bukan lewat Storage/Flysystem) karena server ini tidak
        // punya ekstensi php_fileinfo, sehingga deteksi MIME Flysystem gagal.
        $directory = storage_path('app/public/avatars');
        if (! is_dir($directory)) {
            mkdir($directory, 0755, true);
        }

        $filename = 'u' . $user->id . '-' . time() . '.' . $extension;
        $file->move($directory, $filename);

        // Foto lama dihapus supaya storage tidak menumpuk file yatim.
        if ($user->avatar) {
            $old = storage_path('app/public/' . $user->avatar);
            if (is_file($old)) {
                @unlink($old);
            }
        }

        $user->avatar = 'avatars/' . $filename;
        $user->save();

        return response()->json([
            'message' => 'Foto profil diperbarui',
            'avatar' => $user->avatar,
            'avatar_url' => url('storage/' . $user->avatar),
            'user' => $user->fresh(),
        ]);
    }
}
