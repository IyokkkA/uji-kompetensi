package com.example.nutridietapp

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.Motivation
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.UserProfile
import com.example.nutridietapp.data.WaterPlan
import com.example.nutridietapp.data.integrations.HealthConnectBridge
import com.example.nutridietapp.data.integrations.IntegrationStore
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Satu kartu di banner Beranda.
 *
 * Isinya **selalu angka nyata** dari catatan pengguna (sisa kalori, air, langkah, sisa kg).
 * Tidak ada banner promosi atau angka karangan — banner yang tidak relevan malah membuat
 * orang berhenti membacanya.
 */
data class Highlight(
    val title: String,
    val body: String,
    val icon: Int,
    /** 0..100 untuk bilah progres; null bila kartu ini tidak punya progres. */
    val progress: Int? = null
)

object Highlights {

    /**
     * Urutan penting: anggaran kalori lebih dulu karena itu inti aplikasi.
     * Motivasi sengaja diletakkan paling akhir supaya tidak menutupi target harian.
     */
    fun build(context: Context, repo: LogRepository, profile: UserProfile): List<Highlight> {
        val list = mutableListOf<Highlight>()
        val today = repo.todayKey()
        val totals = repo.totals(today)
        val target = NutritionMath.calorieTarget(profile)

        // 2. Protein hari ini.
        //    Dulu kartu ini mengulang "X dari Y kkal, sisa Z kkal" — angka yang sama
        //    sudah ditulis di subjudul dan di cincin kalori. Protein memberi informasi
        //    baru dan langsung bisa ditindaklanjuti (tambah telur/tempe/ikan).
        val proteinTarget = NutritionMath.macroTargets(profile).proteinG
        val proteinIn = totals.proteinG.roundToInt()
        val proteinLeft = (proteinTarget - proteinIn).coerceAtLeast(0)
        list += Highlight(
            title = context.getString(R.string.banner_protein),
            body = if (proteinTarget > 0 && proteinLeft == 0) {
                context.getString(R.string.banner_protein_done, num(proteinIn))
            } else {
                context.getString(
                    R.string.banner_protein_body,
                    num(proteinIn),
                    num(proteinTarget),
                    num(proteinLeft)
                )
            },
            icon = R.drawable.ic_bolt,
            progress = if (proteinTarget > 0) (proteinIn * 100 / proteinTarget).coerceIn(0, 100) else 0
        )

        // 3. Hidrasi.
        val water = totals.waterMl
        val waterGoal = profile.waterGoalMl.coerceAtLeast(1)
        list += Highlight(
            title = context.getString(R.string.banner_water),
            body = if (water >= waterGoal) {
                context.getString(R.string.banner_water_done)
            } else {
                val glass = WaterPlan.sessions(waterGoal).firstOrNull()?.ml ?: 240
                val more = ((waterGoal - water) / glass).coerceAtLeast(1)
                context.getString(R.string.banner_water_body, num(water), num(waterGoal), more.toString())
            },
            icon = R.drawable.ic_water_drop,
            progress = (water * 100 / waterGoal).coerceIn(0, 100)
        )

        // 4. Langkah — hanya angka sungguhan dari Health Connect.
        val steps = IntegrationStore.stepsFor(context, today)
        if (steps != null) {
            val goal = HealthConnectBridge.DAILY_STEP_GOAL
            val missing = (goal - steps).coerceAtLeast(0)
            val minutes = (missing / 80) + 1
            list += Highlight(
                title = context.getString(R.string.banner_steps),
                body = context.getString(
                    R.string.banner_steps_body, num(steps), num(goal), num(missing), minutes
                ),
                icon = R.drawable.ic_directions_walk,
                progress = (steps * 100 / goal).coerceIn(0, 100)
            )
        } else {
            list += Highlight(
                title = context.getString(R.string.banner_steps_off),
                body = context.getString(R.string.banner_steps_off_body),
                icon = R.drawable.ic_directions_walk
            )
        }

        // 5. Program: sisa kg dan perkiraan waktu.
        val nowWeight = repo.latestWeightKg(profile.weightKg)
        val toGo = nowWeight - profile.goalWeightKg
        val weeks = if (profile.rateKgPerWeek > 0.05) {
            kotlin.math.abs(toGo / profile.rateKgPerWeek).toInt()
        } else 0
        list += Highlight(
            title = context.getString(R.string.banner_program),
            body = context.getString(
                R.string.banner_program_body,
                oneDecimal(profile.goalWeightKg), oneDecimal(nowWeight), weeks
            ),
            icon = R.drawable.ic_flag
        )

        // Motivasi paling akhir: target kalori harian lebih penting untuk dilihat lebih dulu.
        val motivation = Motivation.forToday(context, repo, profile)
        list += Highlight(
            title = context.getString(R.string.banner_motivation),
            body = motivation.body,
            icon = R.drawable.ic_eco
        )

        return list
    }

    private fun num(value: Int): String =
        String.format(Locale.GERMANY, "%,d", value).replace('.', '.')

    private fun oneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value).replace('.', ',')
}

/** Adapter banner: satu kartu per halaman, digeser dengan snap. */
class HighlightAdapter(private val onClick: (Highlight) -> Unit) :
    RecyclerView.Adapter<HighlightAdapter.Holder>() {

    private val items = mutableListOf<Highlight>()

    fun submit(list: List<Highlight>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_highlight, parent, false)
        return Holder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: ImageView = view.findViewById(R.id.ivHighlightIcon)
        private val title: TextView = view.findViewById(R.id.tvHighlightTitle)
        private val body: TextView = view.findViewById(R.id.tvHighlightBody)
        private val bar: ProgressBar = view.findViewById(R.id.pbHighlight)

        fun bind(item: Highlight) {
            icon.setImageResource(item.icon)
            title.text = item.title
            body.text = item.body
            if (item.progress == null) {
                bar.visibility = View.GONE
            } else {
                bar.visibility = View.VISIBLE
                bar.progress = item.progress
            }
            itemView.setOnClickListener { onClick(item) }
        }
    }
}
