package com.example.nutridiet

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nutridiet.ApiResult
import org.json.JSONArray

class FoodSearchActivity : AppCompatActivity() {

    private lateinit var etSearch: EditText
    private lateinit var btnBack: ImageButton
    private lateinit var rvFoods: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var tvEmpty: TextView

    private val adapter = FoodAdapter { food ->
        // Klik makanan -> isikan ke DailyStore + backend
        val name = food.optString("name", "Makanan")
        val calories = food.optInt("calories", 0)
        DailyStore.addFood(
            this@FoodSearchActivity,
            name,
            calories,
            food.optInt("protein_g", 0),
            food.optInt("carbs_g", 0),
            food.optInt("fat_g", 0),
            DailyStore.today()
        )
        Toast.makeText(this@FoodSearchActivity, "$name dicatat (+$calories kkal)", Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_food_search)

        etSearch = findViewById(R.id.etSearch)
        btnBack = findViewById(R.id.btnBack)
        rvFoods = findViewById(R.id.rvFoods)
        pbLoading = findViewById(R.id.pbLoading)
        tvEmpty = findViewById(R.id.tvEmpty)

        rvFoods.layoutManager = LinearLayoutManager(this)
        rvFoods.adapter = adapter

        btnBack.setOnClickListener { finish() }

        etSearch.addTextChangedListener(object : TextWatcher {
            private var handler: Handler? = null
            private var runnable: Runnable? = null

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                runnable?.let { handler?.removeCallbacks(it) }
                val r = Runnable { searchFoods(s?.toString()?.trim() ?: "") }
                runnable = r
                handler = Handler(Looper.getMainLooper())
                handler?.postDelayed(r, 500)
            }
        })
    }

    private fun searchFoods(query: String) {
        if (query.isEmpty()) {
            adapter.submitList(emptyList())
            tvEmpty.visibility = android.view.View.GONE
            return
        }
        pbLoading.visibility = android.view.View.VISIBLE
        tvEmpty.visibility = android.view.View.GONE

        Thread {
            val result: ApiResult = ApiService.get(this@FoodSearchActivity).searchFoods(query)
            Handler(Looper.getMainLooper()).post {
                pbLoading.visibility = android.view.View.GONE
                if (result.success && result.data != null) {
                    val arr = result.data!!.optJSONArray("foods")
                    val list = mutableListOf<org.json.JSONObject>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            list.add(arr.getJSONObject(i))
                        }
                    }
                    adapter.submitList(list)
                    tvEmpty.visibility = if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                } else {
                    Toast.makeText(this@FoodSearchActivity, result.message.ifEmpty { "Gagal mencari makanan" }, Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private inner class FoodAdapter(private val onClick: (org.json.JSONObject) -> Unit) :
        RecyclerView.Adapter<FoodAdapter.ViewHolder>() {

        private var foods = mutableListOf<org.json.JSONObject>()

        fun submitList(newList: List<org.json.JSONObject>) {
            foods = newList.toMutableList()
            notifyDataSetChanged()
        }

        inner class ViewHolder(view: android.view.View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvFoodName)
            val tvCategory: TextView = view.findViewById(R.id.tvFoodCategory)
            val tvCalories: TextView = view.findViewById(R.id.tvFoodCalories)
            val btnAdd: Button = view.findViewById(R.id.btnAddFood)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_food_search, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val food = foods[position]
            holder.tvName.text = food.optString("name", "Makanan")
            holder.tvCategory.text = food.optString("category", "")
                .replace('_', ' ')
                .capitalize()
            holder.tvCalories.text = "${food.optInt("calories", 0)} kkal"
            holder.btnAdd.setOnClickListener { onClick(food) }
        }

        override fun getItemCount(): Int = foods.size
    }

    companion object {
        fun start(context: android.content.Context) {
            context.startActivity(Intent(context, FoodSearchActivity::class.java))
        }
    }
}
