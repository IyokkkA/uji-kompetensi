package com.example.nutridietapp.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Laporan PDF rinci dari awal program sampai hari berkas dibuat.
 *
 * Sebelumnya "Ekspor Data Nutrisi" hanya menghasilkan CSV mentah tanpa keterangan:
 * pembaca harus menebak kolomnya dan tidak ada ringkasan program. Laporan ini disusun
 * seperti dokumen:
 *
 *   1. Identitas & waktu ekspor
 *   2. Program (target, berat, makro, air, langkah)
 *   3. Ringkasan seluruh periode
 *   4. Rincian tiap hari — makanan, aktivitas, air, berat
 *
 * Format halaman A4 (595 x 842 pt) dengan nomor halaman dan garis pemisah.
 */
object NutritionPdfReport {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f

    private val DATE_ID: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
    private val DAY_LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.forLanguageTag("id-ID"))

    /** Hasil ekspor: berkas PDF siap dibuka/dibagikan. */
    fun generate(
        context: Context,
        profile: UserProfile,
        repo: LogRepository,
        premium: Boolean
    ): File {
        val doc = PdfDocument()
        val painter = Painter()

        val today = LocalDate.now()
        val dayKeys = repo.loggedDayKeys().sorted()
        val firstDay = dayKeys.firstOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        // Simpan halaman yang sedang digambar supaya setiap halaman benar-benar
        // ditutup lewat finishPage(); kalau tidak, hanya halaman pertama yang tertulis.
        var pageNo = 0
        var current = doc.startPage(Painter.pageInfo(pageNo))
        pageNo++
        painter.begin(current.canvas, pageNo)

        fun newPage() {
            painter.footer()
            doc.finishPage(current)
            current = doc.startPage(Painter.pageInfo(pageNo))
            pageNo++
            painter.begin(current.canvas, pageNo)
        }

        fun ensure(space: Float) {
            if (painter.y + space > PAGE_H - MARGIN - 24f) newPage()
        }

        // ---------------------------------------------------------------- kop
        painter.title("Laporan Data Nutrisi")
        painter.subtitle("NutriDiet — riwayat lengkap program dan catatan harian")
        painter.gap(10f)
        painter.keyValue("Nama", profile.name.ifBlank { "Pengguna NutriDiet" })
        if (profile.phone.isNotBlank()) painter.keyValue("Nomor", profile.phone)
        painter.keyValue("Diekspor", today.format(DAY_LONG) + " pukul " + waktuSekarang())
        painter.keyValue("Paket", if (premium) "Premium" else "Gratis")
        painter.keyValue(
            "Periode laporan",
            if (firstDay != null) "${firstDay.format(DATE_ID)} — ${today.format(DATE_ID)}"
            else "belum ada catatan"
        )
        painter.gap(14f)

        // ------------------------------------------------------------ program
        painter.section("1. Program yang dijalankan")
        val target = NutritionMath.calorieTarget(profile)
        val macros = NutritionMath.macroTargets(profile)
        painter.keyValue("Tujuan", tujuan(profile))
        painter.keyValue("Kecepatan", kecepatan(profile))
        painter.keyValue("Berat saat program mulai", angka(beratAwal(repo, profile)) + " kg")
        painter.keyValue("Berat terakhir", angka(profile.weightKg) + " kg")
        painter.keyValue("Berat target", angka(profile.goalWeightKg) + " kg")
        painter.keyValue("Tinggi badan", angka(profile.heightCm) + " cm")
        painter.keyValue("Usia / jenis kelamin", "${profile.age} tahun / " + jenisKelamin(profile))
        painter.keyValue("Aktivitas harian", aktivitas(profile))
        painter.keyValue("Target kalori", "$target kkal/hari")
        painter.keyValue(
            "Target makro",
            "protein ${macros.proteinG} g · karbo ${macros.carbsG} g · lemak ${macros.fatG} g"
        )
        painter.keyValue("Target air", "${profile.waterGoalMl} ml/hari")
        painter.keyValue("Target langkah", "${profile.stepGoal} langkah/hari")
        painter.gap(10f)

        // ------------------------------------------------------------ ringkasan
        painter.section("2. Ringkasan seluruh periode")

        var totalFood = 0
        var totalKcal = 0
        var totalProtein = 0.0
        var totalCarbs = 0.0
        var totalFat = 0.0
        var totalWater = 0
        var totalActivityMin = 0
        var totalActivityKcal = 0
        val logDays = mutableListOf<LocalDate>()

        dayKeys.forEach { key ->
            val foods = repo.foodsFor(key)
            val acts = repo.activitiesFor(key)
            val water = repo.waterFor(key)
            if (foods.isEmpty() && acts.isEmpty() && water == 0) return@forEach
            logDays += runCatching { LocalDate.parse(key) }.getOrDefault(today)
            totalFood += foods.size
            totalKcal += foods.sumOf { it.kcal }
            totalProtein += foods.sumOf { it.proteinG }
            totalCarbs += foods.sumOf { it.carbsG }
            totalFat += foods.sumOf { it.fatG }
            totalWater += water
            totalActivityMin += acts.sumOf { it.minutes }
            totalActivityKcal += acts.sumOf { it.kcal }
        }

        val avgKcal = if (logDays.isEmpty()) 0 else totalKcal / logDays.size
        val weights = repo.weights().sortedBy { it.dayKey }

        painter.keyValue("Hari tercatat", "${logDays.size} hari")
        painter.keyValue("Makanan dicatat", "$totalFood porsi")
        painter.keyValue("Rata-rata kalori", "$avgKcal kkal/hari (target $target kkal)")
        painter.keyValue("Total asupan", "$totalKcal kkal")
        painter.keyValue(
            "Total makro",
            "protein ${angka(totalProtein)} g · karbo ${angka(totalCarbs)} g · lemak ${angka(totalFat)} g"
        )
        painter.keyValue("Total air", "$totalWater ml")
        painter.keyValue("Aktivitas", "$totalActivityMin menit · $totalActivityKcal kkal")
        if (weights.size >= 2) {
            val delta = weights.last().kg - weights.first().kg
            painter.keyValue(
                "Perubahan berat",
                ReportFormat.perubahanBerat(delta) +
                    " (${weights.size} kali timbang)"
            )
        }
        painter.gap(14f)

        // ------------------------------------------------------------ rincian
        painter.section("3. Rincian catatan per hari")
        painter.note("Hari tanpa catatan tetap ditulis supaya urutan tanggal tidak bolong.")

        val mulai = firstDay
        if (mulai == null) {
            painter.paragraph("Belum ada catatan yang bisa dilaporkan.")
        } else {
            var d: LocalDate = mulai
            while (!d.isAfter(today)) {
                val key = d.toString()
                val foods = repo.foodsFor(key)
                val acts = repo.activitiesFor(key)
                val water = repo.waterFor(key)
                val weight = weights.lastOrNull { it.dayKey == key }

                ensure(70f)
                painter.dayHeader(d, foods.sumOf { it.kcal }, water, weight?.kg)

                if (foods.isEmpty() && acts.isEmpty() && water == 0 && weight == null) {
                    painter.paragraphMuted("Tidak ada catatan pada hari ini.")
                } else {
                    if (foods.isNotEmpty()) {
                        foods.forEach { f ->
                            ensure(18f)
                            painter.foodRow(
                                name = f.name,
                                portion = porsi(f),
                                kcal = f.kcal,
                                protein = f.proteinG,
                                carbs = f.carbsG,
                                fat = f.fatG
                            )
                        }
                    }
                    if (acts.isNotEmpty()) {
                        acts.forEach { a ->
                            ensure(16f)
                            painter.paragraphMuted("• Aktivitas: ${a.type} — ${a.minutes} menit, ${a.kcal} kkal")
                        }
                    }
                    if (water > 0) {
                        ensure(16f)
                        painter.paragraphMuted("• Air minum: $water ml")
                    }
                }
                painter.gap(6f)
                d = d.plusDays(1)
            }
        }

        painter.footer()
        doc.finishPage(current)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "NutriDiet-Laporan-${today}.pdf")
        runCatching {
            java.io.FileOutputStream(file).use { doc.writeTo(it) }
        }
        doc.close()
        return file
    }

    // ------------------------------------------------------------------ teks

    private fun beratAwal(repo: LogRepository, profile: UserProfile): Double =
        repo.weights().minByOrNull { it.dayKey }?.kg ?: profile.weightKg

    private fun porsi(f: FoodEntry): String = ReportFormat.porsi(f)

    private fun tujuan(p: UserProfile): String = ReportFormat.tujuan(p.goal)

    private fun kecepatan(p: UserProfile): String = ReportFormat.kecepatan(p)

    private fun jenisKelamin(p: UserProfile): String = ReportFormat.jenisKelamin(p.sex)

    private fun aktivitas(p: UserProfile): String = ReportFormat.aktivitas(p.activity)

    private fun angka(v: Double): String = ReportFormat.angka(v)

    private fun waktuSekarang(): String {
        val now = java.util.Calendar.getInstance()
        return String.format(
            Locale.US, "%02d.%02d",
            now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE)
        )
    }

    /** Penggambar isi halaman: menyimpan posisi Y dan gaya huruf. */
    private class Painter {
        lateinit var c: Canvas
        var y: Float = MARGIN
        var pageNo: Int = 1

        private val pTitle = Paint().apply {
            color = Color.parseColor("#14532D")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        private val pSub = Paint().apply {
            color = Color.parseColor("#4B5563")
            textSize = 10f
            isAntiAlias = true
        }
        private val pSection = Paint().apply {
            color = Color.parseColor("#166534")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        private val pBody = Paint().apply {
            color = Color.parseColor("#111827")
            textSize = 10f
            isAntiAlias = true
        }
        private val pMuted = Paint().apply {
            color = Color.parseColor("#6B7280")
            textSize = 9f
            isAntiAlias = true
        }
        private val pBold = Paint().apply {
            color = Color.parseColor("#111827")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        private val pLine = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 0.8f
        }

        fun begin(canvas: Canvas, pageNo: Int) {
            c = canvas
            this.pageNo = pageNo
            y = MARGIN
        }

        fun gap(h: Float) {
            y += h
        }

        fun title(text: String) {
            c.drawText(text, MARGIN, y + 18f, pTitle)
            y += 26f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, pLine)
            y += 12f
        }

        fun subtitle(text: String) {
            c.drawText(text, MARGIN, y + 8f, pSub)
            y += 14f
        }

        fun section(text: String) {
            y += 4f
            c.drawText(text, MARGIN, y + 10f, pSection)
            y += 16f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, pLine)
            y += 10f
        }

        /** Baris "Kunci : Nilai" dengan kunci selebar tetap. */
        fun keyValue(key: String, value: String) {
            c.drawText(key, MARGIN, y + 9f, pMuted)
            c.drawText(value, MARGIN + 150f, y + 9f, pBody)
            y += 14f
        }

        fun paragraph(text: String) {
            val lines = wrap(text, pBody, PAGE_W - MARGIN * 2)
            lines.forEach { line ->
                c.drawText(line, MARGIN, y + 9f, pBody)
                y += 13f
            }
            y += 2f
        }

        fun paragraphMuted(text: String) {
            val lines = wrap(text, pMuted, PAGE_W - MARGIN * 2 - 8f)
            lines.forEach { line ->
                c.drawText(line, MARGIN + 8f, y + 8f, pMuted)
                y += 12f
            }
        }

        fun note(text: String) {
            paragraphMuted(text)
            y += 4f
        }

        /** Judul hari + ringkasannya dalam satu baris tebal. */
        fun dayHeader(day: LocalDate, kcal: Int, water: Int, weight: Double?) {
            val judul = day.format(DAY_LONG)
            c.drawText(judul, MARGIN, y + 10f, pBold)
            val ringkas = buildString {
                append("$kcal kkal")
                if (water > 0) append(" · air $water ml")
                if (weight != null) append(" · berat " + angka(weight) + " kg")
            }
            c.drawText(ringkas, PAGE_W - MARGIN - pMuted.measureText(ringkas), y + 10f, pMuted)
            y += 14f
            c.drawLine(MARGIN, y - 4f, PAGE_W - MARGIN, y - 4f, pLine)
        }

        /** Satu baris makanan: nama di kiri, angka gizi rata kanan. */
        fun foodRow(name: String, portion: String, kcal: Int, protein: Double, carbs: Double, fat: Double) {
            val angkaText = "$kcal kkal · P " + angka(protein) + " · K " + angka(carbs) + " · L " + angka(fat)
            val kananW = pMuted.measureText(angkaText) + 8f
            val namaMax = PAGE_W - MARGIN * 2 - kananW - 10f
            val label = "$name ($portion)"
            val teks = ellipsize(label, pBody, namaMax)
            c.drawText(teks, MARGIN + 8f, y + 9f, pBody)
            c.drawText(angkaText, PAGE_W - MARGIN - pMuted.measureText(angkaText), y + 9f, pMuted)
            y += 14f
        }

        /** Kaki halaman: garis + nomor halaman. */
        fun footer() {
            val footerY = PAGE_H - MARGIN + 10f
            c.drawLine(MARGIN, PAGE_H - MARGIN, PAGE_W - MARGIN, PAGE_H - MARGIN, pLine)
            c.drawText("NutriDiet · laporan dibuat otomatis dari catatan aplikasi",
                MARGIN, footerY, pMuted)
            val no = "Halaman $pageNo"
            c.drawText(no, PAGE_W - MARGIN - pMuted.measureText(no), footerY, pMuted)
        }

        private fun wrap(text: String, paint: Paint, maxW: Float): List<String> {
            val words = text.split(' ')
            val out = mutableListOf<String>()
            var line = StringBuilder()
            words.forEach { w ->
                val calon = if (line.isEmpty()) w else "$line $w"
                if (paint.measureText(calon) <= maxW) {
                    line = StringBuilder(calon)
                } else {
                    if (line.isNotEmpty()) out += line.toString()
                    line = StringBuilder(w)
                }
            }
            if (line.isNotEmpty()) out += line.toString()
            return out
        }

        private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
            if (paint.measureText(text) <= maxW) return text
            var out = text
            while (out.length > 3 && paint.measureText("$out…") > maxW) {
                out = out.dropLast(1)
            }
            return "$out…"
        }

        companion object {
            fun pageInfo(index: Int) = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create()
        }
    }
}
