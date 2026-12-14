package com.example.nutridietapp

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Halaman pembayaran Xendit di dalam aplikasi.
 *
 * Memakai `invoice_url` dari Xendit (bukan SDK/kunci apa pun) supaya aplikasi tidak
 * perlu menyimpan kunci rahasia: server yang membuat invoice, aplikasi cukup membuka
 * halamannya. Setelah halaman penutup backend (`/api/payment/finish`) terbuka, dialog
 * langsung ditutup dan layar Premium memeriksa status paket.
 */
class PaymentDialog(
    context: Context,
    private val url: String,
    private val onClosed: () -> Unit
) : Dialog(context) {

    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Putih seperti halaman checkout-nya sendiri: latar gelap di sini tampak
            // seperti bezel tebal yang mengurung halaman pembayaran.
            setBackgroundColor(Color.WHITE)
            setPadding(0, dp(6), 0, 0)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(6), dp(16), dp(6))
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = context.getString(R.string.payment_title)
            setTextColor(Color.parseColor("#101828"))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(context).apply {
            text = context.getString(R.string.payment_close)
            setTextColor(Color.parseColor("#4A6CF5"))
            textSize = 14f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isClickable = true
            setOnClickListener { dismiss() }
        })
        root.addView(header)

        // Garis pemisah tipis, bukan blok gelap.
        root.addView(android.view.View(context).apply {
            setBackgroundColor(Color.parseColor("#EAECF0"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1).coerceAtLeast(1)
            )
        })

        web = WebView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    // Halaman penutup dari backend = pembayaran sudah selesai diproses.
                    if (target.contains(FINISH_PATH) || target.startsWith(RETURN_SCHEME)) {
                        dismiss()
                        return true
                    }
                    return false
                }

                @Deprecated("Dipakai pada WebView lama")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    if (url?.contains(FINISH_PATH) == true || url?.startsWith(RETURN_SCHEME) == true) {
                        dismiss()
                        return true
                    }
                    return false
                }
            }
        }
        root.addView(web)

        setContentView(root)
        window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setOnDismissListener { onClosed() }
        web.loadUrl(url)
    }

    private companion object {
        /**
         * Halaman penutup milik backend. Sengaja netral gateway: dulu berisi "midtrans",
         * sekarang tetap dikenali walau alamatnya berganti.
         */
        const val FINISH_PATH = "/payment/finish"

        /** Skema balik ke aplikasi yang dipakai halaman penutup di browser. */
        const val RETURN_SCHEME = "nutridiet://"
    }
}
