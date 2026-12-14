package com.example.nutridietapp

import java.util.Locale

/**
 * Satu tempat untuk mengubah angka menjadi teks.
 *
 * Sebelumnya setiap layar memformat sendiri: ada yang memakai titik desimal ("22.4"),
 * ada yang koma ("68,5"), ada yang membuang desimal sehingga 3,5 g tampil "4 g".
 * Sekarang semua memakai aturan yang sama: pemisah desimal koma, pemisah ribuan titik.
 */
object Fmt {

    /** Angka utuh dengan pemisah ribuan: 1703 -> "1.703". */
    fun thousands(value: Number): String =
        String.format(Locale.GERMANY, "%,d", value.toLong())

    /** Desimal secukupnya: 3.5 -> "3,5" ; 4.0 -> "4". */
    fun one(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(Locale.GERMANY, "%.1f", value)

    /** Satu desimal selalu ditampilkan: 68 -> "68,0". Dipakai untuk berat. */
    fun oneFixed(value: Double): String = String.format(Locale.GERMANY, "%.1f", value)

    /** Desimal dengan tanda: +0,5 / -0,5. */
    fun signedOne(value: Double): String =
        (if (value > 0) "+" else "") + String.format(Locale.GERMANY, "%.1f", value)

    /** "29000" -> "Rp29.000". */
    fun rupiah(amount: Int): String = "Rp" + thousands(amount)
}
