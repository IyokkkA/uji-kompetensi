package com.example.nutridietapp

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Bantuan & dukungan: layanan pelanggan, dokumen resmi, dan FAQ.
 *
 * Pertanyaan yang paling sering masuk ke dukungan dijawab langsung di layar ini, jadi
 * pengguna tidak perlu menghubungi siapa pun untuk hal-hal yang bisa dijelaskan sekali.
 * FAQ bisa dibuka-tutup; hanya jawaban yang diketuk yang tampil supaya daftar tetap pendek.
 */
class HelpActivity : BaseActivity() {

    /** Pasangan tanya-jawab. Semua jawaban menyebut letak tombol yang nyata di aplikasi. */
    private val faq = listOf(
        R.string.help_q1 to R.string.help_a1,
        R.string.help_q2 to R.string.help_a2,
        R.string.help_q3 to R.string.help_a3,
        R.string.help_q4 to R.string.help_a4,
        R.string.help_q5 to R.string.help_a5,
        R.string.help_q6 to R.string.help_a6,
        R.string.help_q7 to R.string.help_a7,
        R.string.help_q8 to R.string.help_a8,
        R.string.help_q9 to R.string.help_a9,
        R.string.help_q10 to R.string.help_a10
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help)

        findViewById<ImageButton>(R.id.btnBackHelp).setOnClickListener { finish() }
        wireContacts()
        buildFaq()

        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        findViewById<TextView>(R.id.tvHelpVersion).text =
            getString(R.string.help_version, version)
    }

    private fun wireContacts() {
        findViewById<android.view.View>(R.id.rowHelpEmail).setOnClickListener {
            sendTo(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + getString(R.string.help_support_email)))
                    .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.help_mail_subject))
            )
        }
        findViewById<android.view.View>(R.id.rowHelpWhatsapp).setOnClickListener {
            val number = getString(R.string.help_support_wa_number).replace("+", "").replace(" ", "")
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number")))
            }.onFailure { noApp() }
        }
        findViewById<android.view.View>(R.id.rowHelpPrivacy).setOnClickListener {
            startActivity(Intent(this, PrivacyActivity::class.java))
        }
        findViewById<android.view.View>(R.id.rowHelpTerms).setOnClickListener {
            showTextDialog(R.string.help_terms, R.string.help_terms_body)
        }
    }

    private fun sendTo(intent: Intent) {
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.help_contact_email)))
        } catch (e: ActivityNotFoundException) {
            noApp()
        }
    }

    private fun noApp() = Notify.toast(this, R.string.help_no_app, true)

    private fun showTextDialog(titleRes: Int, bodyRes: Int) {
        android.app.AlertDialog.Builder(this)
            .setTitle(titleRes)
            .setMessage(bodyRes)
            .setPositiveButton(R.string.common_close, null)
            .show()
    }

    /** Satu baris FAQ: pertanyaan selalu terlihat, jawaban muncul saat diketuk. */
    private fun buildFaq() {
        val list = findViewById<LinearLayout>(R.id.listFaq) ?: return
        list.removeAllViews()

        faq.forEach { (question, answer) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                isClickable = true
                isFocusable = true
            }

            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            head.addView(TextView(this).apply {
                text = getString(question)
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.on_surface))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val chevron = android.widget.ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron_right)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.on_surface_variant)
                )
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
            }
            head.addView(chevron)

            val body = TextView(this).apply {
                text = getString(answer)
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                setPadding(0, dp(8), 0, 0)
                visibility = android.view.View.GONE
            }

            row.addView(head)
            row.addView(body)
            row.setOnClickListener {
                val open = body.visibility != android.view.View.VISIBLE
                body.visibility = if (open) android.view.View.VISIBLE else android.view.View.GONE
                chevron.rotation = if (open) 90f else 0f
            }
            list.addView(row)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
