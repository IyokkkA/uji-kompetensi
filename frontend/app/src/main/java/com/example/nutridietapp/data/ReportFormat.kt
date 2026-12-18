package com.example.nutridietapp.data

import java.util.Locale

/**
 * Pemformatan teks untuk laporan PDF.
 *
 * Dipisahkan dari [NutritionPdfReport] supaya bisa diuji tanpa Android (PdfDocument
 * hanya ada di perangkat). Semua angka memakai koma sebagai desimal, sesuai kebiasaan
 * penulisan Indonesia.
 */
object ReportFormat {

    /** 68.0 → "68", 68.45 → "68,5" */
    fun angka(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString()
        else String.format(Locale.US, "%.1f", v).replace('.', ',')

    /** Porsi satu porsi makanan: "1,5 piring" atau "120 g" atau "1 porsi". */
    fun porsi(f: FoodEntry): String {
        val qty = angka(f.quantity)
        val unit = f.unitLabel?.takeIf { it.isNotBlank() }
        return when {
            unit != null -> "$qty $unit"
            f.grams != null -> "${angka(f.grams)} g"
            else -> "$qty porsi"
        }
    }

    fun tujuan(goal: Goal): String = when (goal) {
        Goal.LOSE -> "Menurunkan berat badan"
        Goal.MAINTAIN -> "Menjaga berat badan"
        Goal.GAIN -> "Menaikkan berat badan"
    }

    /** Laju perubahan berat; tujuan menjaga berat tidak punya laju. */
    fun kecepatan(p: UserProfile): String = when (p.goal) {
        Goal.MAINTAIN -> "—"
        else -> String.format(Locale.US, "%.1f kg/pekan", p.rateKgPerWeek).replace('.', ',')
    }

    fun jenisKelamin(sex: Sex): String = if (sex == Sex.MALE) "laki-laki" else "perempuan"

    fun aktivitas(level: ActivityLevel): String = when (level) {
        ActivityLevel.SEDENTARY -> "Jarang bergerak"
        ActivityLevel.LIGHT -> "Ringan"
        ActivityLevel.MODERATE -> "Sedang"
        ActivityLevel.ACTIVE -> "Aktif"
        ActivityLevel.VERY_ACTIVE -> "Sangat aktif"
    }

    /** Perubahan berat dengan tanda, mis. "+1,4 kg" atau "-2,5 kg". */
    fun perubahanBerat(delta: Double): String =
        String.format(Locale.US, "%+.1f kg", delta).replace('.', ',')
}
