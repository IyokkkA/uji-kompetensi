package com.example.nutridietapp

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nutridietapp.data.FoodCatalog
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.api.SyncQueue

/**
 * Food catalogue backed by the database.
 *
 * The whole active catalogue is downloaded once (about 500 rows), then searched and
 * filtered on the device, so tapping a chip or typing reacts instantly instead of
 * round-tripping to the server. If the backend cannot be reached the local
 * [FoodCatalog] is shown instead, and every row still works offline.
 */
class FoodsActivity : BaseActivity() {

    /** Chip id -> which database categories it accepts (empty = all). */
    private val chipCategories = linkedMapOf(
        R.id.chipAll to emptySet(),
        R.id.chipStaple to setOf("makanan_pokok"),
        R.id.chipProtein to setOf("lauk_pauk"),
        R.id.chipVegetable to setOf("sayur"),
        R.id.chipFruit to setOf("buah"),
        R.id.chipDrink to setOf("minuman"),
        R.id.chipSnack to setOf("camilan"),
        R.id.chipFast to setOf(
            "junkfood", "fastfood_mcdonalds", "fastfood_kfc", "fastfood_burgerking",
            "fastfood_starbucks", "fastfood_pizzahut", "fastfood_aw", "fastfood_dunkin",
            "fastfood_dominos", "fastfood_popeyes", "fastfood_wendys",
            "fastfood_texaschicken"
        ),
        R.id.chipAsian to setOf("japanese", "korean", "chinese"),
        R.id.chipWestern to setOf("western")
    )

    /** Category key -> section title. Drives both grouping and sort order. */
    private val groupOrder = listOf(
        "makanan_pokok" to "Makanan Pokok",
        "lauk_pauk" to "Lauk Pauk",
        "sayur" to "Sayuran",
        "buah" to "Buah-buahan",
        "minuman" to "Minuman",
        "camilan" to "Camilan",
        "japanese" to "Masakan Jepang",
        "korean" to "Masakan Korea",
        "chinese" to "Masakan Cina",
        "western" to "Masakan Barat",
        "junkfood" to "Cepat Saji",
        "fastfood_mcdonalds" to "Cepat Saji",
        "fastfood_kfc" to "Cepat Saji",
        "fastfood_burgerking" to "Cepat Saji",
        "fastfood_starbucks" to "Cepat Saji",
        "fastfood_pizzahut" to "Cepat Saji",
        "fastfood_aw" to "Cepat Saji",
        "fastfood_dunkin" to "Cepat Saji",
        "fastfood_dominos" to "Cepat Saji",
        "fastfood_popeyes" to "Cepat Saji",
        "fastfood_wendys" to "Cepat Saji",
        "fastfood_texaschicken" to "Cepat Saji",
        "bumbu" to "Bumbu & Saus"
    )

    private lateinit var repo: LogRepository
    private lateinit var adapter: FoodAdapter
    private lateinit var searchInput: EditText
    private lateinit var clearBtn: ImageButton
    private lateinit var loading: ProgressBar
    private lateinit var emptyState: View
    private lateinit var emptyMessage: TextView
    private lateinit var retryButton: Button
    private lateinit var status: TextView

    private val mainHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null

    private var allFoods: List<FoodRow> = emptyList()
    private var activeChip: Int = R.id.chipAll
    private var lastLoggedId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_foods)
        TabNavigation.installPullToRefresh(this, R.id.foodList) {
            com.example.nutridietapp.data.FoodCache.invalidate()
            loadCatalogue()
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        repo = LogRepository.get(this)
        searchInput = findViewById(R.id.foodSearchInput)
        clearBtn = findViewById(R.id.clearSearchBtn)
        findViewById<android.view.View>(R.id.btnScanBarcode).setOnClickListener {
            startActivity(android.content.Intent(this, ScanActivity::class.java))
        }
        loading = findViewById(R.id.loadingFoods)
        emptyState = findViewById(R.id.emptyFoods)
        emptyMessage = findViewById(R.id.tvEmptyMessage)
        retryButton = findViewById(R.id.btnRetryLoad)
        status = findViewById(R.id.tvCatalogueStatus)

        TabNavigation.setup(this, R.id.nav_foods)

        adapter = FoodAdapter(onOpen = { food -> showFoodDetail(food) })
        findViewById<RecyclerView>(R.id.foodList).apply {
            layoutManager = LinearLayoutManager(this@FoodsActivity)
            adapter = this@FoodsActivity.adapter
            setHasFixedSize(false)
        }

        setupSearch()
        setupChips()
        retryButton.setOnClickListener { loadCatalogue() }
        loadCatalogue()
    }

    // ------------------------------------------------------------------ search

    private fun setupSearch() {
        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                clearBtn.visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE
                // Searching and a category filter at the same time hides too much: typing
                // switches back to "Semua" so the query searches the whole catalogue.
                if (!s.isNullOrBlank() && activeChip != R.id.chipAll) selectChip(R.id.chipAll)
                searchRunnable?.let { mainHandler.removeCallbacks(it) }
                searchRunnable = Runnable { applyFilters() }
                mainHandler.postDelayed(searchRunnable!!, 180)
            }
        })
        clearBtn.setOnClickListener {
            searchInput.setText("")
            searchInput.requestFocus()
        }
    }

    // ------------------------------------------------------------------- chips

    private fun setupChips() {
        chipCategories.keys.forEach { id ->
            val chip = findViewById<Button>(id)
            UiUtils.styleChip(chip, id == activeChip)
            chip.setOnClickListener { selectChip(id) }
        }
    }

    private fun selectChip(id: Int) {
        activeChip = id
        chipCategories.keys.forEach { other ->
            UiUtils.styleChip(findViewById(other), other == id)
        }
        applyFilters()
    }

    // ------------------------------------------------------------------- data

    private fun loadCatalogue() {
        // 1. Memori: tab Makanan sering dibuka-tutup saat membandingkan makanan.
        com.example.nutridietapp.data.FoodCache.get()?.let { cached ->
            allFoods = cached
            loading.visibility = View.GONE
            applyFilters()
            refreshInBackground()
            return
        }

        // 2. Salinan di penyimpanan: pencarian langsung jalan tanpa server, termasuk
        //    setelah aplikasi ditutup. Data baru tetap diambil di belakang layar.
        val saved = com.example.nutridietapp.data.FoodCache.disk(this)
        if (saved != null) {
            allFoods = saved
            loading.visibility = View.GONE
            applyFilters()
            status.text = getString(R.string.foods_offline_cached, saved.size)
            refreshInBackground()
            return
        }

        // 3. Belum ada salinan: unduh penuh sekali.
        loading.visibility = View.VISIBLE
        emptyState.visibility = View.GONE
        status.text = getString(R.string.foods_loading)

        Thread {
            val remote = if (ApiConfig.isSignedIn(this)) {
                // Katalog database sekarang ±2.000 item; ambil semuanya sekali di awal
                // supaya filter chip & pencarian tetap jalan lokal tanpa round-trip.
                NutridietApi.foods(this, search = null, limit = 4000)
            } else {
                Result.failure(IllegalStateException("Belum masuk akun"))
            }

            mainHandler.post {
                loading.visibility = View.GONE
                remote.onSuccess { foods ->
                    allFoods = foods.map { food ->
                        FoodRow(
                            id = "api-${food.id}",
                            name = food.name,
                            category = food.category,
                            kcal = food.calories,
                            proteinG = food.proteinG,
                            carbsG = food.carbsG,
                            fatG = food.fatG,
                            serving = food.serving,
                            source = food.source,
                            basisGrams = food.basisGrams,
                            isPackaged = food.isPackaged,
                            packageLabel = food.packageLabel,
                            packageCode = food.packageCode,
                            packageCodeType = food.packageCodeType,
                            nutritionReady = food.nutritionReady
                        )
                    }
                    com.example.nutridietapp.data.FoodCache.put(allFoods)
                    persistCatalogue(allFoods)
                    applyFilters()
                }.onFailure {
                    // Server tidak terjangkau dan belum ada salinan: tampilkan contoh
                    // bawaan supaya layar tidak kosong, dengan label yang jujur.
                    allFoods = FoodCatalog.foods.map { item ->
                        FoodRow(
                            id = item.id,
                            name = item.name,
                            category = item.category,
                            kcal = item.kcal,
                            proteinG = item.proteinG,
                            carbsG = item.carbsG,
                            fatG = item.fatG,
                            serving = item.serving
                        )
                    }
                    applyFilters()
                    status.text = getString(R.string.foods_offline)
                }
            }
        }.start()
    }

    /** Menyegarkan katalog tanpa mengganggu layar yang sudah terisi. */
    private fun refreshInBackground() {
        if (!ApiConfig.isSignedIn(this)) return
        Thread {
            NutridietApi.foods(this, search = null, limit = 4000).onSuccess { foods ->
                val rows = foods.map { food ->
                    FoodRow(
                        id = "api-${food.id}",
                        name = food.name,
                        category = food.category,
                        kcal = food.calories,
                        proteinG = food.proteinG,
                        carbsG = food.carbsG,
                        fatG = food.fatG,
                        serving = food.serving,
                        source = food.source,
                        basisGrams = food.basisGrams,
                        isPackaged = food.isPackaged,
                        packageLabel = food.packageLabel,
                        packageCode = food.packageCode,
                        packageCodeType = food.packageCodeType,
                        nutritionReady = food.nutritionReady
                    )
                }
                com.example.nutridietapp.data.FoodCache.put(rows)
                persistCatalogue(rows)
                mainHandler.post {
                    allFoods = rows
                    applyFilters()
                    status.text = getString(
                        R.string.foods_count,
                        String.format(java.util.Locale.GERMANY, "%,d", rows.size)
                    )
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Menulis salinan katalog ke penyimpanan di thread latar (ukurannya ±1 MB). */
    private fun persistCatalogue(rows: List<FoodRow>) {
        val app = applicationContext
        Thread {
            com.example.nutridietapp.data.FoodCache.persist(app, rows)
        }.apply { isDaemon = true }.start()
    }

    /** Filters by chip + search text, then groups into sections for the adapter. */
    private fun applyFilters() {
        val query = searchInput.text.toString().trim().lowercase()
        val categories = chipCategories[activeChip].orEmpty()

        val filtered = allFoods.filter { food ->
            (categories.isEmpty() || food.category in categories) &&
                (query.isEmpty() || food.name.lowercase().contains(query))
        }

        if (filtered.isEmpty()) {
            adapter.submitList(emptyList())
            emptyState.visibility = View.VISIBLE
            retryButton.visibility =
                if (allFoods.isEmpty()) View.VISIBLE else View.GONE
            emptyMessage.text = when {
                allFoods.isEmpty() -> getString(R.string.foods_catalogue_failed)
                query.isNotEmpty() -> getString(R.string.foods_no_match, query)
                else -> getString(R.string.foods_empty_category)
            }
            status.text = if (allFoods.isEmpty()) getString(R.string.foods_no_data) else getString(R.string.foods_count, "0")
            return
        }

        emptyState.visibility = View.GONE
        status.text = getString(R.string.foods_count, String.format(java.util.Locale.GERMANY, "%,d", filtered.size))
        adapter.submitList(grouped(filtered))
        findViewById<RecyclerView>(R.id.foodList).scrollToPosition(0)
    }

    private fun grouped(foods: List<FoodRow>): List<FoodListItem> {
        val order = groupOrder.toMap()
        val rank = groupOrder.mapIndexed { index, (key, _) -> key to index }.toMap()

        val groups = foods
            .groupBy { order[it.category] ?: "Lainnya" }
            .toList()
            .sortedBy { (title, items) ->
                // Keep the curated order; unknown groups go last.
                rank[items.first().category] ?: Int.MAX_VALUE
            }

        // Judul kelompok hanya berguna kalau daftar berisi beberapa kelompok.
        // Saat pengguna sudah memilih satu chip kategori, judul itu mengulang chip
        // yang sama (mis. chip "Makanan Pokok" lalu judul "MAKANAN POKOK").
        val showHeaders = groups.size > 1

        return groups.flatMap { (title, items) ->
            val sorted = items.sortedBy { it.name.lowercase() }.map { FoodListItem.Row(it) }
            if (showHeaders) listOf(FoodListItem.Header(title)) + sorted else sorted
        }
    }

    /** Rounded bottom sheet with calories, macros and a share of today's target. */
    private fun showFoodDetail(food: FoodRow) {
        val target = com.example.nutridietapp.data.NutritionMath
            .calorieTarget(repo.loadProfile())
        val sheet = FoodDetailSheet.newInstance(food, target)
        sheet.onAdd = { picked -> logFood(picked) }
        sheet.show(supportFragmentManager, "food-detail")
    }

    // ------------------------------------------------------------------ logging

    private fun logFood(pick: FoodPick) {
        val food = pick.row
        val entry = FoodEntry(
            id = LogRepository.newId(),
            dayKey = repo.todayKey(),
            foodId = food.id,
            name = food.name,
            quantity = pick.quantity,
            unitLabel = pick.unitLabel,
            grams = pick.grams,
            kcal = pick.kcal,
            proteinG = pick.proteinG,
            carbsG = pick.carbsG,
            fatG = pick.fatG,
            meal = mealForCurrentTime()
        )
        repo.addFood(entry)
        lastLoggedId = entry.id
        Thread { SyncQueue.pushFood(this, entry) }.start()

        // Konfirmasi + tombol batal sekali ketuk. Snackbar DIANGKAT ke atas bilah
        // navigasi (setAnchorView); tanpa itu tombol "Batalkan" tertutup nav bar dan
        // ketukan justru pindah tab.
        com.google.android.material.snackbar.Snackbar
            .make(
                findViewById(R.id.root),
                "${food.name} · ${pick.amountText()} · ${pick.kcal} kcal",
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAnchorView(findViewById<View>(R.id.bottomNavigation))
            .setAction("Batalkan") {
                lastLoggedId?.let { repo.removeFood(it) }
                lastLoggedId = null
            }
            .show()
    }

    private fun mealForCurrentTime(): String {
        val hour = java.time.LocalTime.now().hour
        return when {
            hour < 11 -> getString(R.string.meal_breakfast)
            hour < 15 -> getString(R.string.meal_lunch)
            hour < 19 -> getString(R.string.meal_dinner)
            else -> getString(R.string.meal_snack)
        }
    }
}
