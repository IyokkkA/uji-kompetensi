package com.example.nutridietapp

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Komunitas global.
 *
 * Isinya hanya pesan dari 3 hari terakhir (server yang menentukan jendelanya), supaya
 * ruang ini tetap ringan dan tidak menumpuk pesan lama. Setiap pesan milik orang lain bisa
 * dilaporkan; laporan masuk ke admin yang memutuskan mute atau blokir.
 */
class CommunityActivity : BaseActivity() {

    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: MaterialButton
    private lateinit var windowText: TextView
    private lateinit var stateText: TextView

    private val timeFormat = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Data kesehatan dan pesan pribadi tidak boleh ikut terekam screenshot atau
        // screen recorder aplikasi lain.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.activity_community)

        messages = findViewById(R.id.communityMessages)
        scroll = findViewById(R.id.communityScroll)
        input = findViewById(R.id.communityInput)
        send = findViewById(R.id.btnCommunitySend)
        windowText = findViewById(R.id.tvCommunityWindow)
        stateText = findViewById(R.id.tvCommunityState)

        // Komunitas adalah layar tersendiri: tanpa bilah navigasi tab dan tanpa tombol
        // AI Camera, supaya ruang obrolan penuh dan tidak ada tombol yang salah tekan.
        // Jalan keluar satu-satunya ada di tombol kembali pada toolbar.
        findViewById<ImageButton>(R.id.btnCommunityBack)?.setOnClickListener { finish() }

        // Karena bilah navigasi tab dilepas, inset sistem dipasang sendiri di sini:
        // judul tidak menempel ke status bar dan kolom kirim tidak tertutup gesture bar.
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)

        send.setOnClickListener { post() }
        findViewById<ImageButton>(R.id.btnCommunityRefresh).setOnClickListener { load() }

        // Tombol kirim hanya hidup kalau ada teks, dan tidak saat diblokir/dibisukan.
        input.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = refreshSendState()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        })

        load()
    }

    private var canPost = true
    private var loaded = false

    private fun refreshSendState() {
        send.isEnabled = canPost && input.text.trim().isNotEmpty()
    }

    private fun load() {
        Thread {
            val result = NutridietApi.communityMessages(this)
            runOnUiThread {
                result.onSuccess { data -> render(data) }
                    .onFailure { error ->
                        if (!loaded) {
                            stateText.visibility = View.VISIBLE
                            stateText.text = error.message ?: getString(R.string.community_load_failed)
                        }
                    }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun render(data: NutridietApi.CommunityFeed) {
        loaded = true
        canPost = data.canPost
        refreshSendState()

        windowText.text = getString(
            R.string.community_window,
            data.windowDays,
            data.windowEnds.take(10)
        )

        val notice = when {
            data.banned -> getString(R.string.community_banned)
            !data.canPost && data.mutedUntil != null ->
                getString(R.string.community_muted, data.mutedUntil.take(10))
            else -> null
        }
        if (notice != null) {
            stateText.visibility = View.VISIBLE
            stateText.text = notice
        } else {
            stateText.visibility = View.GONE
        }

        messages.removeAllViews()
        if (data.messages.isEmpty()) {
            messages.addView(TextView(this).apply {
                text = getString(R.string.community_empty)
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.on_surface_variant))
                setPadding(0, dp(18), 0, 0)
            })
            return
        }

        data.messages.forEach { message -> messages.addView(bubble(message)) }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun bubble(message: NutridietApi.CommunityMessage): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val meta = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL or
                (if (message.mine) android.view.Gravity.END else android.view.Gravity.START)
        }
        // Nama pengirim. Tetap memakai TextView yang sama supaya "Kamu" tetap terbaca.
        meta.addView(TextView(this).apply {
            text = if (message.mine) getString(R.string.community_you)
            else (message.authorName ?: getString(R.string.community_anonymous))
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.on_surface_variant))
        })
        // Tanda langganan: hanya muncul untuk pengguna premium, diputuskan server.
        if (message.authorPremium) {
            meta.addView(TextView(this).apply {
                text = getString(R.string.community_premium_tag)
                textSize = 9f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.premium_gold_text))
                setBackgroundResource(R.drawable.bg_chip_premium)
                setPadding(dp(5), dp(1), dp(5), dp(1))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(6) }
            })
        }
        wrapper.addView(meta)

        val body = TextView(this).apply {
            text = message.body
            textSize = 14f
            setTextColor(
                ContextCompat.getColor(
                    this@CommunityActivity,
                    if (message.mine) R.color.on_primary else R.color.on_surface
                )
            )
            setPadding(dp(14), dp(10), dp(14), dp(10))
            // Pesan pengguna premium diberi garis emas tipis, jadi terlihat berbeda
            // sekilas tanpa mengubah warna teks atau tata letak obrolan.
            setBackgroundResource(
                when {
                    message.mine -> R.drawable.bg_card_primary
                    message.authorPremium -> R.drawable.bg_card_premium
                    else -> R.drawable.bg_card
                }
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (message.mine) gravity = android.view.Gravity.END else gravity = android.view.Gravity.START
                marginStart = if (message.mine) dp(40) else 0
                marginEnd = if (message.mine) 0 else dp(40)
            }
        }
        wrapper.addView(body)

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (message.mine) android.view.Gravity.END else android.view.Gravity.START
            setPadding(0, dp(2), 0, 0)
        }
        footer.addView(TextView(this).apply {
            text = timeFormat.format(Date(message.createdAtMillis))
            textSize = 10f
            setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.outline))
        })

        if (!message.mine) {
            val report = TextView(this).apply {
                text = getString(R.string.community_report)
                textSize = 10f
                setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.error))
                setPadding(dp(10), 0, 0, 0)
                setOnClickListener { askReason(message) }
            }
            footer.addView(report)
        }
        wrapper.addView(footer)

        return wrapper
    }

    /** Alasan laporan dibatasi supaya admin cepat memilahnya. */
    private fun askReason(message: NutridietApi.CommunityMessage) {
        val reasons = arrayOf(
            getString(R.string.community_reason_harassment),
            getString(R.string.community_reason_hate),
            getString(R.string.community_reason_spam),
            getString(R.string.community_reason_other)
        )
        val codes = arrayOf("harassment", "hate", "spam", "other")

        AlertDialog.Builder(this)
            .setTitle(R.string.community_report_title)
            .setItems(reasons) { _, index -> sendReport(message, codes[index]) }
            .setNegativeButton(R.string.crop_cancel, null)
            .show()
    }

    private fun sendReport(message: NutridietApi.CommunityMessage, reason: String) {
        Thread {
            val result = NutridietApi.reportCommunityMessage(this, message.id, reason)
            runOnUiThread {
                Notify.toast(this, result.getOrNull() ?: result.exceptionOrNull()?.message
                        ?: getString(R.string.community_report_failed), true)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun post() {
        val body = input.text.toString().trim()
        if (body.isEmpty()) return

        send.isEnabled = false
        Thread {
            val result = NutridietApi.sendCommunityMessage(this, body)
            runOnUiThread {
                result.onSuccess {
                    input.setText("")
                    load()
                }.onFailure { error ->
                    refreshSendState()
                    Notify.toast(this, error.message ?: getString(R.string.community_send_failed), true)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
