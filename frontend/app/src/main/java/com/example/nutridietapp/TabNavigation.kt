package com.example.nutridietapp

import android.content.Intent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView

/**
 * Wires the shared bottom navigation bar on every main tab screen and keeps
 * the selected tab in sync with the screen that is currently visible.
 */
object TabNavigation {

    fun setup(activity: AppCompatActivity, selectedItemId: Int) {
        val root = activity.findViewById<View>(R.id.root) ?: return
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation) ?: return

        val initialNavPaddingBottom = bottomNav.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            bottomNav.setPadding(
                bottomNav.paddingLeft,
                bottomNav.paddingTop,
                bottomNav.paddingRight,
                initialNavPaddingBottom + systemBars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)

        bottomNav.selectedItemId = selectedItemId
        bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == selectedItemId) {
                return@setOnItemSelectedListener true
            }

            val target = when (item.itemId) {
                R.id.nav_home -> MainActivity::class.java
                R.id.nav_foods -> FoodsActivity::class.java
                R.id.nav_activities -> ActivitiesActivity::class.java
                R.id.nav_profile -> ProfileActivity::class.java
                else -> return@setOnItemSelectedListener false
            }

            val intent = Intent(activity, target).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }

            activity.startActivity(intent)
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)

            // The home screen stays in the back stack; every other tab is
            // replaced so tabs never pile up on top of each other.
            if (activity !is MainActivity) {
                activity.finish()
            }
            true
        }

        installAiFab(activity, bottomNav)

        animateTabContent(activity)
    }

    /**
     * Tombol AI Camera ditempel di lapisan paling atas layar, tepat di atas bilah navigasi.
     *
     * Dipasang dari kode (bukan di dalam layout tab) karena bilah navigasi tingginya
     * berbeda-beda mengikuti inset sistem; cara ini menjamin tombolnya selalu utuh dan
     * tidak menutupi ikon tab di bawahnya.
     */
    private fun installAiFab(activity: AppCompatActivity, nav: View) {
        if (activity.findViewById<View>(R.id.btnAiFab) != null) return

        val container = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val fab = activity.layoutInflater.inflate(R.layout.view_ai_fab, container, false)
        container.addView(fab)

        fab.setOnClickListener {
            activity.startActivity(Intent(activity, AiCameraActivity::class.java))
        }

        nav.post {
            val params = fab.layoutParams as android.widget.FrameLayout.LayoutParams
            val density = activity.resources.displayMetrics.density
            params.bottomMargin = nav.height + (12 * density).toInt()
            params.rightMargin = (18 * density).toInt()
            fab.layoutParams = params

            // Ruang kosong di bawah isi tab supaya baris/kartu terakhir tidak tertutup FAB.
            // Dulu kartu cincin di Beranda dan baris menu terakhir di Profil tertutup tombol ini.
            activity.findViewById<View>(R.id.tabContent)?.let { content ->
                if (content.paddingBottom < nav.height + (64 * density).toInt()) {
                    (content as? android.view.ViewGroup)?.clipToPadding = false
                    content.setPadding(
                        content.paddingLeft,
                        content.paddingTop,
                        content.paddingRight,
                        nav.height + (64 * density).toInt()
                    )
                }
            }
        }
    }


    /**
     * Membungkus isi tab dengan tarik-untuk-muat-ulang.
     *
     * Dipasang dari kode supaya layout tab tidak perlu diubah satu per satu, dan supaya
     * perilakunya sama di Beranda, Aktivitas, Profil, dan Makanan.
     */
    fun installPullToRefresh(
        activity: AppCompatActivity,
        contentId: Int = R.id.tabContent,
        onRefresh: () -> Unit
    ) {
        val content = activity.findViewById<View>(contentId) ?: return
        val parent = content.parent as? android.view.ViewGroup ?: return
        if (parent is PullRefreshLayout) {
            parent.onRefresh = onRefresh
            return
        }
        val index = parent.indexOfChild(content)
        val params = content.layoutParams
        parent.removeView(content)

        val pull = PullRefreshLayout(activity)
        pull.layoutParams = params
        pull.onRefresh = onRefresh
        content.layoutParams = android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
        pull.addView(content)
        parent.addView(pull, index)
    }

    fun animateTabContent(activity: AppCompatActivity) {
        val content = activity.findViewById<View>(R.id.tabContent) ?: return
        content.animate().cancel()
        content.alpha = 0f
        content.animate()
            .alpha(1f)
            .setDuration(220L)
            .start()
    }

    fun selectCurrentTab(activity: AppCompatActivity, itemId: Int) {
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)
            ?.selectedItemId = itemId
    }
}
