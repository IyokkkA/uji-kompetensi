package com.example.nutridietapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

/**
 * Halaman Nutridiet Premium.
 *
 * Tidak ada tombol yang bisa membuka fitur premium tanpa pembayaran diperiksa admin.
 * Aplikasi hanya bisa MENGALAMI (membuat pesanan `pending`); pengaktifan paket dilakukan
 * admin di panel setelah uang benar-benar diterima. Sebelumnya ada endpoint
 * `/plan/orders/{id}/pay` yang langsung mengaktifkan paket tanpa bayar — itu sudah
 * ditutup (lihat PlanController::pay dan tests/Feature/ApiSecurityTest.php).
 */
class PremiumActivity : BaseActivity() {

    private var selectedCode: String? = null
    private var pendingOrderId: Int? = null
    /** Halaman pembayaran Xendit yang masih bisa dibuka lagi (pesanan belum dibayar). */
    private var pendingPaymentUrl: String? = null
    private lateinit var orderButton: MaterialButton
    /** true saat halaman pembayaran sedang dibuka di browser; setelah kembali, status dicek. */
    private var awaitingBrowser = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_premium)

        findViewById<ImageButton>(R.id.btnBackPremium).setOnClickListener { finish() }
        orderButton = findViewById(R.id.btnOrder)
        orderButton.setOnClickListener { submitOrder() }

        loadPlan()

        // Datang dari tautan nutridiet://payment/done (setelah bayar di browser).
        if (intent?.getBooleanExtra(EXTRA_CHECK_PAYMENT, false) == true) {
            waitForPayment()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CHECK_PAYMENT, false)) waitForPayment()
    }

    /** Kembali dari browser: periksa status paket sekali lagi. */
    override fun onResume() {
        super.onResume()
        if (awaitingBrowser) {
            awaitingBrowser = false
            waitForPayment()
        }
    }

    private fun loadPlan() {
        Thread {
            val result = NutridietApi.plan(this)
            runOnUiThread {
                result.onSuccess { show(it) }.onFailure {
                    Notify.toast(this, it.message ?: getString(R.string.premium_load_failed), true)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun show(info: NutridietApi.PlanInfo) {
        findViewById<TextView>(R.id.tvPremiumStatus).text =
            if (info.isPremium) getString(R.string.premium_active) else getString(R.string.premium_free)

        findViewById<TextView>(R.id.tvPremiumSub).text = when {
            info.isPremium && info.premiumUntil != null ->
                getString(R.string.premium_until, info.premiumUntil)
            info.isPremium -> getString(R.string.premium_forever)
            else -> getString(R.string.premium_free_sub)
        }

        val pending = findViewById<TextView>(R.id.tvPending)
        pendingOrderId = info.pendingOrderId
        pendingPaymentUrl = info.pendingRedirectUrl

        when {
            // Sudah ada pesanan menunggu: jangan biarkan pengguna mengajukan lagi.
            info.pendingOrderId != null && info.pendingAmount != null && !info.isPremium -> {
                pending.visibility = View.VISIBLE
                pending.text = getString(R.string.premium_pending, money(info.pendingAmount))
                // Kalau Xendit sudah membuat halaman pembayaran, tombolnya boleh dipakai
                // untuk membuka pembayaran itu lagi (mis. setelah aplikasi ditutup).
                orderButton.isEnabled = info.pendingRedirectUrl != null
                orderButton.text = getString(R.string.premium_pay_now)
            }
            info.isPremium -> {
                pending.visibility = View.GONE
                orderButton.isEnabled = false
                orderButton.text = getString(R.string.premium_already)
            }
            else -> {
                pending.visibility = View.GONE
                orderButton.isEnabled = true
                orderButton.text = getString(R.string.premium_submit_order)
            }
        }

        val benefits = findViewById<LinearLayout>(R.id.listBenefits)
        benefits.removeAllViews()
        info.benefits.forEach { (title, detail) -> benefits.addView(benefitRow(title, detail)) }

        val group = findViewById<RadioGroup>(R.id.groupOffers)
        group.removeAllViews()
        group.setOnCheckedChangeListener { _, checkedId ->
            selectedCode = group.findViewById<RadioButton>(checkedId)?.tag as? String
        }
        info.offers.forEachIndexed { index, offer ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                tag = offer.code
                text = getString(R.string.premium_offer, offer.name, money(offer.amount))
                textSize = 14f
                setTextColor(ContextCompat.getColor(this@PremiumActivity, R.color.on_surface))
                setPadding(0, dp(10), 0, dp(10))
            }
            group.addView(button)
            if (index == 0) {
                button.isChecked = true
                selectedCode = offer.code
            }
            offer.note?.let { note ->
                group.addView(TextView(this).apply {
                    text = note
                    textSize = 11f
                    setTextColor(ContextCompat.getColor(this@PremiumActivity, R.color.on_surface_variant))
                    setPadding(dp(34), 0, 0, dp(8))
                })
            }
        }
    }

    private fun benefitRow(title: String, detail: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = "✓"
            textSize = 15f
            setTextColor(ContextCompat.getColor(this@PremiumActivity, R.color.primary))
        })
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@PremiumActivity, R.color.on_surface))
        })
        texts.addView(TextView(this).apply {
            text = detail
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@PremiumActivity, R.color.on_surface_variant))
        })
        row.addView(texts)
        return row
    }

    /**
     * Mengajukan paket.
     *
     * Kalau server punya kunci Xendit, jawabannya berisi halaman pembayaran yang
     * langsung dibuka di aplikasi. Tanpa kunci itu, pesanan tetap masuk sebagai `pending`
     * dan admin memverifikasi manual seperti sebelumnya.
     */
    private fun submitOrder() {
        // Sudah ada halaman pembayaran dari pesanan sebelumnya: buka lagi, jangan buat
        // pesanan baru (server akan menolak dengan 409).
        pendingPaymentUrl?.let { url ->
            openPayment(url)
            return
        }

        val code = selectedCode ?: return
        orderButton.isEnabled = false
        Thread {
            val result = NutridietApi.orderPlan(this, code)
            runOnUiThread {
                result.onSuccess { payment ->
                    val url = payment.redirectUrl
                    if (url != null) {
                        Notify.toast(this, getString(R.string.payment_opened))
                        openPayment(url)
                    } else {
                        Notify.toast(
                            this,
                            if (payment.gatewayReady) payment.message
                            else getString(R.string.payment_not_ready),
                            true
                        )
                        orderButton.isEnabled = true
                        loadPlan()
                    }
                }.onFailure { error ->
                    orderButton.isEnabled = true
                    Notify.toast(this, error.message ?: getString(R.string.premium_load_failed), true)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Membuka halaman pembayaran di browser bawaan.
     *
     * Browser dipilih supaya halaman checkout tampil penuh (tanpa header dialog dan tanpa
     * bingkai), sama seperti membuka invoice Xendit sungguhan. Setelah pembayaran, halaman
     * penutup server mengarahkan balik ke aplikasi lewat `nutridiet://payment/done`.
     *
     * Kalau perangkat tidak punya browser, WebView di dalam aplikasi dipakai sebagai
     * cadangan supaya pembayaran tidak pernah jalan buntu.
     */
    private fun openPayment(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(intent)
            awaitingBrowser = true
        } catch (e: ActivityNotFoundException) {
            PaymentDialog(this, url) { waitForPayment() }.show()
        }
    }

    /**
     * Setelah halaman pembayaran ditutup, status paket belum tentu sudah berubah: webhook
     * Xendit bisa datang beberapa detik kemudian. Karena itu status diperiksa beberapa
     * kali, bukan sekali.
     */
    private fun waitForPayment(attempt: Int = 0) {
        if (attempt == 0) Notify.toast(this, getString(R.string.payment_checking))
        Thread {
            val result = NutridietApi.plan(this)
            runOnUiThread {
                result.onSuccess { info ->
                    if (info.isPremium) {
                        com.example.nutridietapp.data.PremiumStore.save(this, info)
                        Notify.toast(this, getString(R.string.payment_paid))
                        show(info)
                        com.example.nutridietapp.data.PremiumStore.refresh(this)
                    } else if (attempt < 5) {
                        mainHandler.postDelayed({ waitForPayment(attempt + 1) }, 2000)
                    } else {
                        Notify.toast(this, getString(R.string.payment_pending), true)
                        loadPlan()
                    }
                }.onFailure {
                    if (attempt < 5) mainHandler.postDelayed({ waitForPayment(attempt + 1) }, 2000)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** "29000" -> "Rp29.000" (tanpa desimal, sesuai cara orang membaca harga di sini). */
    private fun money(amount: Int): String {
        val format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("in-ID"))
        format.maximumFractionDigits = 0
        return "Rp" + format.format(amount.toLong())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    companion object {
        /** Extra untuk meminta layar Premium memeriksa status paket begitu dibuka. */
        const val EXTRA_CHECK_PAYMENT = "check_payment"

        /** Intent menuju layar Premium; dipakai juga oleh PaymentReturnActivity (deep link). */
        fun intentFor(context: Context, checkPayment: Boolean): Intent =
            Intent(context, PremiumActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                if (checkPayment) putExtra(EXTRA_CHECK_PAYMENT, true)
            }
    }
}
