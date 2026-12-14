<?php

namespace App\Http\Controllers\Api;

use App\Models\Food;
use App\Support\Plans;
use App\Http\Controllers\Controller;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Http;

/**
 * NutriCoach — tanya jawab gizi berbasis data catatan pengguna.
 *
 * Dua jalur, dan keduanya jujur soal sumbernya:
 *  1. Kalau kunci model bahasa diatur di `.env` (`services.openai.key`), pertanyaan
 *     dikirim ke model dengan data hari ini sebagai konteks, lalu jawabannya
 *     ditandai `source: ai`.
 *  2. Kalau tidak, jawaban disusun dari angka nyata di database dan ditandai
 *     `source: data`. Jadi fitur ini tidak pernah mengarang angka.
 *
 * Keduanya hanya untuk akun premium (`plan = premium`).
 */
class CoachController extends Controller
{
    /** POST /api/coach/messages { message } */
    public function reply(Request $request)
    {
        $user = $request->user();
        if (! Plans::isPremium($user)) {
            return response()->json([
                'message' => 'NutriCoach khusus akun Premium. Buka Profil > Nutridiet Premium.',
            ], 403);
        }

        $data = $request->validate([
            'message' => 'required|string|max:500',
        ]);

        $facts = $this->facts($user);
        $question = trim($data['message']);

        $aiAnswer = $this->askModel($question, $facts);
        if ($aiAnswer !== null) {
            return response()->json(['answer' => $aiAnswer, 'source' => 'ai']);
        }

        return response()->json([
            'answer' => $this->answerFromData($question, $facts),
            'source' => 'data',
        ]);
    }

    /** GET /api/coach/export.csv — seluruh riwayat milik akun (premium). */
    public function exportCsv(Request $request)
    {
        $user = $request->user();
        if (! Plans::isPremium($user)) {
            return response()->json(['message' => 'Ekspor riwayat khusus akun Premium.'], 403);
        }

        $rows = $user->nutritionLogs()->orderBy('log_date')->get([
            'log_date', 'meal_type', 'food_name', 'quantity', 'unit_label',
            'grams', 'calories', 'protein_g', 'carbs_g', 'fat_g', 'water_ml',
        ]);

        $csv = "tanggal,waktu_makan,nama,jumlah,satuan,gram,kalori,protein_g,karbo_g,lemak_g,air_ml\n";
        foreach ($rows as $row) {
            $csv .= implode(',', [
                $row->log_date?->toDateString(),
                $this->csvCell($row->meal_type),
                $this->csvCell($row->food_name),
                $row->quantity,
                $this->csvCell($row->unit_label),
                $row->grams,
                $row->calories,
                $row->protein_g,
                $row->carbs_g,
                $row->fat_g,
                $row->water_ml,
            ]) . "\n";
        }

        return response($csv, 200, [
            'Content-Type' => 'text/csv; charset=UTF-8',
            'Content-Disposition' => 'attachment; filename="nutridiet-' . $user->id . '.csv"',
        ]);
    }

    private function csvCell(?string $value): string
    {
        $value = (string) $value;
        if (str_contains($value, ',') || str_contains($value, '"')) {
            return '"' . str_replace('"', '""', $value) . '"';
        }

        return $value;
    }

    /** Angka hari ini + target akun, dipakai kedua jalur jawaban. */
    private function facts($user): array
    {
        $today = now()->toDateString();
        $rows = $user->nutritionLogs()->whereDate('log_date', $today)->get();

        return [
            'nama' => $user->name,
            'tanggal' => $today,
            'target_kcal' => (int) ($user->target_calories ?: 0),
            'kalori_masuk' => (int) round($rows->sum('calories')),
            'protein' => round((float) $rows->sum('protein_g'), 1),
            'karbo' => round((float) $rows->sum('carbs_g'), 1),
            'lemak' => round((float) $rows->sum('fat_g'), 1),
            'air_ml' => (int) $rows->sum('water_ml'),
            'target_air' => (int) ($user->water_target ?: 0),
            'target_protein' => (int) ($user->protein_target ?: 0),
            'berat_kg' => $user->weight_kg !== null ? (float) $user->weight_kg : null,
            'target_berat' => $user->target_weight !== null ? (float) $user->target_weight : null,
            'jumlah_catatan' => $rows->count(),
        ];
    }

    /** Jalur model bahasa; null kalau kunci belum diatur atau panggilan gagal. */
    private function askModel(string $question, array $facts): ?string
    {
        $key = config('services.openai.key');
        if (empty($key)) {
            return null;
        }

        $context = json_encode($facts, JSON_UNESCAPED_UNICODE);
        $prompt = "Kamu asisten gizi. Jawab singkat dalam bahasa Indonesia (maksimal 90 kata) "
            . "memakai hanya angka pada data berikut. Jangan mengarang angka baru.\n"
            . "Data hari ini: {$context}\nPertanyaan: {$question}";

        try {
            $response = Http::timeout(20)->withToken($key)->post('https://api.openai.com/v1/chat/completions', [
                'model' => config('services.openai.model', 'gpt-4o-mini'),
                'messages' => [
                    ['role' => 'system', 'content' => 'Kamu asisten gizi Nutridiet. Selalu jawab dalam bahasa Indonesia.'],
                    ['role' => 'user', 'content' => $prompt],
                ],
                'temperature' => 0.3,
            ]);
        } catch (\Throwable $e) {
            report($e);

            return null;
        }

        $answer = $response->ok() ? $response->json('choices.0.message.content') : null;

        return is_string($answer) && trim($answer) !== '' ? trim($answer) : null;
    }

    /** Jawaban dari angka database, tanpa model bahasa. */
    private function answerFromData(string $question, array $f): string
    {
        $q = mb_strtolower($question);
        $sisa = $f['target_kcal'] - $f['kalori_masuk'];

        $sisaText = $sisa >= 0
            ? "Sisa {$sisa} kkal dari target {$f['target_kcal']} kkal."
            : "Sudah lewat " . abs($sisa) . " kkal dari target {$f['target_kcal']} kkal.";

        if ($this->has($q, ['sisa', 'berapa kalori', 'kalori hari ini', 'kalori saya'])) {
            return "Hari ini kamu sudah mencatat {$f['kalori_masuk']} kkal dari "
                . "{$f['jumlah_catatan']} catatan. {$sisaText}";
        }

        if ($this->has($q, ['protein'])) {
            $target = $f['target_protein'] > 0 ? " dari target {$f['target_protein']} g" : '';

            return "Proteinmu hari ini {$f['protein']} g{$target}. "
                . "Kalau masih kurang, pilih satu sumber: telur (6 g), tempe 100 g (19 g), "
                . "atau yogurt 200 ml (7 g).";
        }

        if ($this->has($q, ['air', 'minum', 'hidrasi'])) {
            $kurang = max(0, $f['target_air'] - $f['air_ml']);

            return "Air hari ini {$f['air_ml']} ml dari target {$f['target_air']} ml. "
                . ($kurang > 0 ? "Masih kurang {$kurang} ml." : 'Target air sudah tercapai.');
        }

        if ($this->has($q, ['berat'])) {
            if ($f['berat_kg'] === null) {
                return 'Belum ada berat tercatat. Catat dulu di Profil supaya sarannya bisa dihitung.';
            }
            $selisih = $f['target_berat'] !== null ? round($f['berat_kg'] - $f['target_berat'], 1) : null;

            return "Beratmu sekarang {$f['berat_kg']} kg"
                . ($selisih !== null ? ", selisih {$selisih} kg dari target {$f['target_berat']} kg." : '.');
        }

        if ($this->has($q, ['makan apa', 'menu', 'saran', 'rekomendasi'])) {
            return $this->menuSuggestion($sisa);
        }

        if ($this->has($q, ['olahraga', 'aktivitas', 'bakar'])) {
            return 'Aktivitas di Nutridiet dibaca otomatis dari Health Connect. '
                . 'Kalau angka kalori terbakar masih 0, pastikan izin "Kalori aktif" dicentang di Health Connect.';
        }

        return "Ringkasan hari ini: {$f['kalori_masuk']} kkal masuk, {$f['protein']} g protein, "
            . "{$f['karbo']} g karbo, {$f['lemak']} g lemak, air {$f['air_ml']} ml. {$sisaText} "
            . 'Tanya juga bisa soal protein, air, berat, atau "makan apa".';
    }

    /** Saran menu dari katalog sendiri, dipilih yang muat di sisa kalori. */
    private function menuSuggestion(int $sisa): string
    {
        $limit = max(120, min($sisa, 700));
        $foods = Food::query()
            ->where('nutrition_ready', true)
            ->whereBetween('calories', [80, $limit])
            ->orderByDesc('protein_g')
            ->limit(3)
            ->get(['name', 'calories', 'protein_g']);

        if ($foods->isEmpty()) {
            return "Sisa kalorimu {$sisa} kkal. Belum ada menu katalog yang pas; pilih porsi kecil lauk berprotein.";
        }

        $list = $foods->map(fn ($food) => "{$food->name} ({$food->calories} kkal, {$food->protein_g} g protein)")
            ->implode('; ');

        return "Sisa {$sisa} kkal hari ini. Dari katalog Nutridiet, ini yang muat: {$list}.";
    }

    private function has(string $text, array $needles): bool
    {
        foreach ($needles as $needle) {
            if (str_contains($text, $needle)) {
                return true;
            }
        }

        return false;
    }
}
