package com.example.nutridietapp

/**
 * Teks keterangan produk kemasan di kartu detail.
 *
 * Dipisah dari UI supaya bisa diuji: nomor BPOM/SNI tidak boleh muncul dua kali
 * ("BPOM BPOM RI MD ...") dan nomor yang belum ada tidak ditampilkan sebagai baris kosong.
 */
object PackageBadge {

    fun kindLabel(codeType: String?): String = when (codeType) {
        "bpom" -> "BPOM"
        "sni" -> "SNI"
        "halal" -> "Halal"
        else -> "Izin edar"
    }

    /**
     * @param label teks porsi, mis. "1 bungkus (139 g)"
     * @param code  nomor izin edar; null/kosong kalau belum terbaca dari kemasan
     */
    fun text(label: String?, code: String?, codeType: String?): String {
        val portion = label?.takeIf { it.isNotBlank() } ?: "produk kemasan"
        if (code.isNullOrBlank()) return "Produk kemasan · " + portion

        val kind = kindLabel(codeType)
        val codeText = if (code.startsWith("BPOM", true) || code.startsWith("SNI", true)) {
            code
        } else {
            kind + " " + code
        }
        return "Produk kemasan · " + portion + " · " + codeText
    }
}
