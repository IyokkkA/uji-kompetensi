package com.example.nutridietapp

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip

/**
 * NutriCoach: tanya jawab gizi yang menjawab dengan angka catatan pengguna.
 *
 * Bersifat premium (server yang memutuskan lewat `plan`). Kalau backend punya kunci
 * model bahasa, jawabannya datang dari model (`source: ai`); kalau tidak, jawaban
 * disusun dari angka database (`source: data`). Label sumbernya selalu ditampilkan,
 * jadi pengguna tahu dari mana angkanya.
 */
class CoachActivity : BaseActivity() {

    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var sendButton: MaterialButton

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
        setContentView(R.layout.activity_coach)

        messages = findViewById(R.id.coachMessages)
        scroll = findViewById(R.id.coachScroll)
        input = findViewById(R.id.coachInput)
        sendButton = findViewById(R.id.btnCoachSend)

        findViewById<ImageButton>(R.id.btnBackCoach).setOnClickListener { finish() }
        sendButton.setOnClickListener { send(input.text.toString()) }

        // Pertanyaan yang pasti bisa dijawab: semuanya memakai angka nyata pengguna.
        val chips = findViewById<LinearLayout>(R.id.coachChips)
        listOf(
            R.string.coach_q_left, R.string.coach_q_protein, R.string.coach_q_water,
            R.string.coach_q_menu, R.string.coach_q_weight
        ).forEach { question ->
            chips.addView(Chip(this).apply {
                text = getString(question)
                isCheckable = false
                textSize = 12f
                setOnClickListener {
                    input.setText(getString(question))
                    send(getString(question))
                }
            })
        }

        addBubble(
            getString(R.string.coach_welcome),
            fromUser = false
        )
    }

    private fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return

        input.setText("")
        sendButton.isEnabled = false
        addBubble(text, fromUser = true)

        Thread {
            val result = NutridietApi.coachReply(this, text)
            runOnUiThread {
                sendButton.isEnabled = true
                result.onSuccess { (answer, source) ->
                    addBubble(answer, fromUser = false, source = source)
                }.onFailure { error ->
                    val message = error.message.orEmpty()
                    if (message.contains("Premium", ignoreCase = true)) {
                        addPremiumNotice(message)
                    } else {
                        addBubble(message.ifBlank { getString(R.string.coach_failed) }, fromUser = false)
                    }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun addBubble(text: String, fromUser: Boolean, source: String? = null) {
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(
                ContextCompat.getColor(
                    this@CoachActivity,
                    if (fromUser) R.color.on_primary else R.color.on_surface
                )
            )
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundResource(if (fromUser) R.drawable.bg_card_primary else R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                if (fromUser) {
                    gravity = android.view.Gravity.END
                    marginStart = dp(48)
                } else {
                    gravity = android.view.Gravity.START
                    marginEnd = dp(48)
                }
            }
        }
        messages.addView(bubble)

        if (!fromUser && !source.isNullOrBlank()) {
            messages.addView(TextView(this).apply {
                this.text = if (source == "ai") getString(R.string.coach_source_ai)
                else getString(R.string.coach_source_data)
                textSize = 10f
                setTextColor(ContextCompat.getColor(this@CoachActivity, R.color.outline))
                setPadding(dp(14), dp(2), 0, dp(4))
            })
        }

        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    /** Akun gratis: jelaskan apa yang premium dan beri jalan ke halamannya. */
    private fun addPremiumNotice(message: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundResource(R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        box.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@CoachActivity, R.color.on_surface))
        })
        box.addView(MaterialButton(this).apply {
            text = getString(R.string.premium_open)
            textSize = 12f
            setOnClickListener {
                startActivity(android.content.Intent(this@CoachActivity, PremiumActivity::class.java))
            }
        })
        messages.addView(box)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        Notify.toast(this, getString(R.string.coach_premium_only))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
