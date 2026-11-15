package com.example.nutridiet

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.FileOutputStream

object AppDialogs {

    private fun pad(ctx: Context, view: android.view.View, dp: Int = 20): LinearLayout {
        val p = (dp * ctx.resources.displayMetrics.density).toInt()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, p / 2, p, p / 2)
            addView(view)
        }
    }

    private fun input(ctx: Context, hint: String, numberOnly: Boolean = false): EditText =
        EditText(ctx).apply {
            this.hint = hint
            if (numberOnly) inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            val d = (12 * resources.displayMetrics.density).toInt()
            setPadding(d, d, d, d)
        }

    // ---------- 1. Input makanan -> kalori bertambah ----------
    fun showAddFood(context: Context, date: String = DailyStore.today(), onAdded: (() -> Unit)? = null) {
        val etName = input(context, "Nama makanan (misal: Nasi + Ayam)")
        val etCal = input(context, "Kalori (kkal, misal: 450)", numberOnly = true)
        val etProtein = input(context, "Protein (g, opsional)", numberOnly = true)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p / 2, p, p / 2)
            addView(etName)
            addView(etCal)
            addView(etProtein)
            addView(TextView(context).apply {
                text = "Protein opsional. Karbo & lemak diestimasi otomatis bila kosong."
                textSize = 11f
                setPadding(0, 8, 0, 0)
            })
        }
        AlertDialog.Builder(context)
            .setTitle("Catat Makanan")
            .setMessage("Untuk ${DailyStore.prettyDate(date)} • ${DailyStore.userId(context)}")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val name = etName.text.toString().trim().ifEmpty { "Makanan" }
                val cal = etCal.text.toString().trim().toIntOrNull()
                if (cal == null || cal <= 0 || cal > 5000) {
                    Toast.makeText(context, "Isi kalori 1–5000 kkal", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val protein = etProtein.text.toString().trim().toIntOrNull()
                DailyStore.addFood(context, name, cal, protein = protein, date = date)
                Toast.makeText(context, "$name dicatat (+$cal kkal)", Toast.LENGTH_SHORT).show()
                onAdded?.invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- 2. Riwayat makan hari ini (lihat + hapus) ----------
    fun showHistory(context: Context, date: String = DailyStore.today(), onChanged: (() -> Unit)? = null) {
        fun load(): MutableList<FoodEntry> = DailyStore.getFoods(context, date).toMutableList()
        var items = load()
        fun labels(): Array<String> =
            if (items.isEmpty()) arrayOf("Belum ada makanan dicatat")
            else items.mapIndexed { i, f -> "${i + 1}. ${f.name} — ${f.calories} kkal (${f.time})" }.toTypedArray()

        var checked = 0
        val dlg = AlertDialog.Builder(context)
            .setTitle("Riwayat Makan")
            .setMessage("${DailyStore.prettyDate(date)}\nTotal: ${DailyStore.getConsumed(context, date)} / ${DailyStore.getTarget(context)} kkal")
            .setSingleChoiceItems(labels(), -1) { _, which -> checked = which }
            .setPositiveButton("Hapus item") { _, _ ->
                if (items.isEmpty()) return@setPositiveButton
                if (DailyStore.removeFoodAt(context, checked, date)) {
                    Toast.makeText(context, "Item dihapus, kalori dikurangi", Toast.LENGTH_SHORT).show()
                    onChanged?.invoke()
                }
            }
            .setNeutralButton("Tambah") { _, _ -> showAddFood(context, date) { onChanged?.invoke() } }
            .setNegativeButton("Tutup", null)
            .show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = items.isNotEmpty()
    }

    // ---------- 3. Notifikasi (fungsional: daftar + tandai dibaca) ----------
    fun showNotifications(context: Context) {
        val p = context.getSharedPreferences("nutridiet_settings", Context.MODE_PRIVATE)
        val waterOn = p.getBoolean("reminder_water", true)
        val foodOn = p.getBoolean("reminder_food", true)
        val reportOn = p.getBoolean("report_weekly", true)
        val remaining = (DailyStore.getTarget(context) - DailyStore.getConsumed(context)).coerceAtLeast(0)
        val list = mutableListOf<String>()
        if (foodOn) list.add("Pengingat makan: sisa $remaining kkal hari ini — catat makan malammu.")
        if (waterOn) {
            val w = DailyStore.getWater(context)
            val t = DailyStore.getWaterTarget(context)
            list.add("Hidrasi: $w / $t ml — ${if (w >= t) "target tercapai!" else "tambah ${t - w} ml lagi."}")
        }
        if (reportOn) list.add("Laporan mingguan siap setiap Minggu sore di menu Profil.")
        if (list.isEmpty()) list.add("Semua pengingat dimatikan. Aktifkan di Pengaturan.")
        AlertDialog.Builder(context)
            .setTitle("Notifikasi")
            .setItems(list.toTypedArray(), null)
            .setPositiveButton("OK", null)
            .show()
    }

    // ---------- 4. Detail resep / tips ----------
    fun showRecipeDetail(context: Context, title: String, info: String, desc: String, calories: Int) {
        val tv = TextView(context).apply {
            text = "$info\n\n$desc"
            textSize = 13f
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(pad(context, tv))
            .setPositiveButton("Catat +$calories kkal") { _, _ ->
                DailyStore.addFood(context, title, calories)
                Toast.makeText(context, "$title dicatat (+$calories kkal)", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    fun showTipsDetail(context: Context) {
        val tv = TextView(context).apply {
            text = "Serat larut (oat, apel, sayur) memperlambat penyerapan glukosa dan menjaga energi stabil.\n\n" +
                "• Target serat: 30 g/hari\n• Minum 250 ml air tiap 2 jam\n• Kombinasikan protein di tiap jam makan"
            textSize = 13f
        }
        AlertDialog.Builder(context)
            .setTitle("5 Manfaat Serat Tinggi")
            .setView(pad(context, tv))
            .setPositiveButton("Mengerti", null)
            .show()
    }

    // ---------- 5. Pindai makanan (fallback manual agar berfungsi offline) ----------
    fun showScan(context: Context, onAdded: (() -> Unit)? = null) {
        val etName = input(context, "Nama makanan hasil pindai")
        val etCal = input(context, "Kalori kemasan (kkal)", numberOnly = true)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p / 2, p, p / 2)
            addView(TextView(context).apply {
                text = "Mode demo: kamera AI belum tersedia, isi manual dari label kemasan."
                textSize = 12f
            })
            addView(etName)
            addView(etCal)
        }
        AlertDialog.Builder(context)
            .setTitle("Pindai Makanan")
            .setView(layout)
            .setPositiveButton("Simpan hasil pindai") { _, _ ->
                val cal = etCal.text.toString().trim().toIntOrNull()
                if (cal == null || cal <= 0) {
                    Toast.makeText(context, "Isi kalori yang valid", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                DailyStore.addFood(context, etName.text.toString().trim().ifEmpty { "Hasil pindai" }, cal)
                Toast.makeText(context, "Hasil pindai dicatat (+$cal kkal)", Toast.LENGTH_SHORT).show()
                onAdded?.invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- 6. Aktivitas manual ----------
    fun showManualActivity(context: Context, onLogged: (() -> Unit)? = null) {
        val etName = input(context, "Nama aktivitas (misal: Lari 30 mnt)")
        val etCal = input(context, "Kalori terbakar (kkal)", numberOnly = true)
        val etSteps = input(context, "Langkah (opsional)", numberOnly = true)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p / 2, p, p / 2)
            addView(etName); addView(etCal); addView(etSteps)
        }
        AlertDialog.Builder(context)
            .setTitle("Catat Aktivitas Manual")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val cal = etCal.text.toString().trim().toIntOrNull()
                if (cal == null || cal <= 0) {
                    Toast.makeText(context, "Isi kalori terbakar yang valid", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val name = etName.text.toString().trim().ifEmpty { "Aktivitas manual" }
                DailyStore.logActivity(context, name, cal)
                etSteps.text.toString().trim().toIntOrNull()?.let {
                    if (it > 0) DailyStore.addSteps(context, it)
                }
                Toast.makeText(context, "$name dicatat (-$cal kkal)", Toast.LENGTH_SHORT).show()
                onLogged?.invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showTimerWorkout(context: Context, onDone: ((minutes: Int, kcal: Int) -> Unit)? = null) {
        val options = arrayOf("10 menit • ~80 kkal", "15 menit • ~120 kkal", "30 menit • ~250 kkal")
        val kcalMap = intArrayOf(80, 120, 250)
        val minMap = intArrayOf(10, 15, 30)
        AlertDialog.Builder(context)
            .setTitle("Mulai Latihan Baru")
            .setItems(options) { _, which ->
                DailyStore.logActivity(context, "Latihan timer ${minMap[which]} mnt", kcalMap[which])
                DailyStore.addSteps(context, minMap[which] * 120)
                Toast.makeText(context, "Latihan ${minMap[which]} menit selesai (+${kcalMap[which]} kkal terbakar)", Toast.LENGTH_LONG).show()
                onDone?.invoke(minMap[which], kcalMap[which])
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- 7. Edit profil (nama, BB, TB) ----------
    fun showEditProfile(context: Context, onSaved: (() -> Unit)? = null) {
        val a = context.getSharedPreferences("nutridiet_auth", Context.MODE_PRIVATE)
        val etName = input(context, "Nama lengkap").apply { setText(a.getString("name", "") ?: "") }
        val etWeight = input(context, "Berat badan (kg, misal: 58.5)").apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(a.getFloat("weight_kg", 58.5f).toString())
        }
        val etHeight = input(context, "Tinggi badan (cm, misal: 165)", numberOnly = true).apply {
            setText(a.getInt("height_cm", 165).toString())
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p / 2, p, p / 2)
            addView(etName); addView(etWeight); addView(etHeight)
        }
        AlertDialog.Builder(context)
            .setTitle("Edit Profil & Ukuran Tubuh")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val name = etName.text.toString().trim()
                val w = etWeight.text.toString().trim().toFloatOrNull()
                val h = etHeight.text.toString().trim().toIntOrNull()
                if (name.isEmpty() || w == null || w < 25 || w > 300 || h == null || h < 100 || h > 250) {
                    Toast.makeText(context, "Periksa nama/BB/TB (BB 25–300, TB 100–250)", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                a.edit().putString("name", name).putFloat("weight_kg", w).putInt("height_cm", h).apply()
                Toast.makeText(context, "Profil diperbarui", Toast.LENGTH_SHORT).show()
                onSaved?.invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- 8. Laporan PDF mingguan ----------
    fun generateWeeklyReport(context: Context): String? {
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val title = Paint().apply { textSize = 22f; isFakeBoldText = true }
            val body = Paint().apply { textSize = 12f }
            val small = Paint().apply { textSize = 10f }
            var y = 60f
            val a = context.getSharedPreferences("nutridiet_auth", Context.MODE_PRIVATE)
            c.drawText("Laporan Diet Mingguan — NutriDiet", 40f, y, title); y += 30
            c.drawText("Pengguna: ${a.getString("name", "-")} (${DailyStore.userId(context)})", 40f, y, body); y += 22
            c.drawText("Target harian: ${DailyStore.getTarget(context)} kkal", 40f, y, body); y += 30
            for (off in 6 downTo 0) {
                // 6 hari lalu s/d hari ini
                val real = DailyStore.dateForOffset(-off)
                val cons = DailyStore.getConsumed(context, real)
                val water = DailyStore.getWater(context, real)
                val steps = DailyStore.getSteps(context, real)
                val burn = DailyStore.getBurned(context, real)
                val nFood = DailyStore.getFoods(context, real).size
                c.drawText("$real : $cons kkal | $nFood makanan | air ${water}ml | langkah $steps | bakar ${burn}kkal", 40f, y, small)
                y += 18
                if (y > 780) break
            }
            y += 10
            c.drawText("Hari ini (${DailyStore.today()}): ${DailyStore.getConsumed(context)} kkal dikonsumsi.", 40f, y, body)
            doc.finishPage(page)
            val fileName = "NutriDiet-Laporan-${DailyStore.today()}.pdf"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }
                doc.close()
                "Tersimpan di folder Download sebagai $fileName"
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val f = File(dir, fileName)
                FileOutputStream(f).use { doc.writeTo(it) }
                doc.close()
                "Tersimpan: ${f.absolutePath}"
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal buat PDF: ${e.message}", Toast.LENGTH_LONG).show()
            null
        }
    }

    // ---------- 9. Auth sosial / lupa sandi (demo fungsional) ----------
    fun showSocialDemo(context: Context, provider: String, onContinue: (() -> Unit)? = null) {
        AlertDialog.Builder(context)
            .setTitle("$provider segera hadir")
            .setMessage("Login $provider belum tersambung ke backend. Lanjut sebagai tamu demo agar bisa menjelajah aplikasi?")
            .setPositiveButton("Lanjut demo") { _, _ -> onContinue?.invoke() }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showForgot(context: Context) {
        val et = input(context, "Email terdaftar")
        AlertDialog.Builder(context)
            .setTitle("Lupa Kata Sandi")
            .setMessage("Masukkan email, kami kirim tautan reset (demo lokal).")
            .setView(pad(context, et))
            .setPositiveButton("Kirim tautan") { _, _ ->
                val e = et.text.toString().trim()
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
                    Toast.makeText(context, "Format email tidak valid", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                Toast.makeText(context, "Tautan reset dikirim ke $e (demo)", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- 10. Pengaturan fungsional ----------
    fun showDietType(context: Context, onSaved: (() -> Unit)? = null) {
        val opts = arrayOf("Rendah Kalori Seimbang (1850)", "Maintenance (2200)", "Bulking Sehat (2600)", "Kustom…")
        AlertDialog.Builder(context)
            .setTitle("Tipe Diet & Target Kalori")
            .setItems(opts) { _, w ->
                when (w) {
                    0 -> { DailyStore.setTarget(context, 1850); saveGoal(context, "weight_loss") }
                    1 -> { DailyStore.setTarget(context, 2200); saveGoal(context, "maintenance") }
                    2 -> { DailyStore.setTarget(context, 2600); saveGoal(context, "healthy_bulk") }
                    3 -> showCustomTarget(context, onSaved)
                }
                if (w != 3) {
                    Toast.makeText(context, "Target diperbarui: ${DailyStore.getTarget(context)} kkal", Toast.LENGTH_SHORT).show()
                    onSaved?.invoke()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun saveGoal(context: Context, goal: String) {
        context.getSharedPreferences("nutridiet_auth", Context.MODE_PRIVATE)
            .edit().putString("goal", goal).apply()
    }

    private fun showCustomTarget(context: Context, onSaved: (() -> Unit)?) {
        val et = input(context, "Target kkal (1200–4000)", numberOnly = true)
        AlertDialog.Builder(context)
            .setTitle("Target Kustom")
            .setView(pad(context, et))
            .setPositiveButton("Simpan") { _, _ ->
                val v = et.text.toString().trim().toIntOrNull()
                if (v == null || v < 1200 || v > 4000) {
                    Toast.makeText(context, "Isi 1200–4000 kkal", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                DailyStore.setTarget(context, v)
                Toast.makeText(context, "Target: $v kkal", Toast.LENGTH_SHORT).show()
                onSaved?.invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showAllergy(context: Context) {
        val items = arrayOf("Kacang", "Laktosa", "Gluten", "Seafood", "Telur")
        val p = context.getSharedPreferences("nutridiet_settings", Context.MODE_PRIVATE)
        val checked = BooleanArray(items.size) { i -> p.getBoolean("allergy_$i", i < 3) }
        AlertDialog.Builder(context)
            .setTitle("Alergi & Pantangan")
            .setMultiChoiceItems(items, checked) { _, w, c -> checked[w] = c }
            .setPositiveButton("Simpan") { _, _ ->
                p.edit().apply {
                    checked.forEachIndexed { i, v -> putBoolean("allergy_$i", v) }
                }.apply()
                val sel = items.filterIndexed { i, _ -> checked[i] }
                Toast.makeText(context, if (sel.isEmpty()) "Tidak ada alergi" else "Pantangan: ${sel.joinToString(", ")}", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showSchedule(context: Context) {
        val p = context.getSharedPreferences("nutridiet_settings", Context.MODE_PRIVATE)
        val e1 = input(context, "Sarapan (misal: 07:30)").apply { setText(p.getString("meal_1", "07:30")) }
        val e2 = input(context, "Makan siang (misal: 12:30)").apply { setText(p.getString("meal_2", "12:30")) }
        val e3 = input(context, "Makan malam (misal: 19:00)").apply { setText(p.getString("meal_3", "19:00")) }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val dp = (20 * resources.displayMetrics.density).toInt()
            setPadding(dp, dp / 2, dp, dp / 2)
            addView(e1); addView(e2); addView(e3)
        }
        AlertDialog.Builder(context)
            .setTitle("Jadwal Jam Makan")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                fun ok(s: String) = Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(s.trim())
                val a = e1.text.toString().trim(); val b = e2.text.toString().trim(); val c = e3.text.toString().trim()
                if (!ok(a) || !ok(b) || !ok(c)) {
                    Toast.makeText(context, "Format harus HH:mm (misal 07:30)", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                p.edit().putString("meal_1", a).putString("meal_2", b).putString("meal_3", c).apply()
                Toast.makeText(context, "Jadwal: $a • $b • $c", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showDeviceInfo(context: Context, title: String, msg: String) {
        val p = context.getSharedPreferences("nutridiet_settings", Context.MODE_PRIVATE)
        val connected = p.getBoolean("device_connected", true)
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(msg + "\n\nStatus: " + if (connected) "Tersambung" else "Terputus")
            .setPositiveButton(if (connected) "Putuskan" else "Sambungkan") { _, _ ->
                p.edit().putBoolean("device_connected", !connected).apply()
                Toast.makeText(context, if (!connected) "Perangkat tersambung" else "Perangkat diputus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    fun showHelp(context: Context) {
        val topics = arrayOf("Cara mencatat makanan", "Cara reset harian", "Hubungi ahli gizi", "Tentang target kalori")
        val answers = arrayOf(
            "Buka Beranda/Nutrisi → tombol + Tambah Makanan → isi nama & kalori → Simpan. Kalori langsung bertambah dan tersimpan per akun per hari.",
            "Kalori otomatis kembali ke 0 setiap ganti hari (berdasar tanggal) dan terpisah tiap akun (email). Tidak perlu reset manual.",
            "Demo lokal: konsultasi interaktif belum tersedia. Jaga pola 3x makan + 2L air, dan pantau ring kalori harian.",
            "Target default: defisit 1850, maintenance 2200, bulking 2600. Ubah di Pengaturan → Tipe Diet."
        )
        AlertDialog.Builder(context)
            .setTitle("Pusat Bantuan")
            .setItems(topics) { _, w ->
                AlertDialog.Builder(context).setTitle(topics[w]).setMessage(answers[w])
                    .setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }
}
