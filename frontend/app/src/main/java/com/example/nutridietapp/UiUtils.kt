package com.example.nutridietapp

import android.widget.Button
import androidx.core.content.ContextCompat

/**
 * Small shared styling helpers used by the filter chips on the Foods and
 * Activities screens. Colours come from resources so the chips follow the
 * active light or dark theme.
 *
 * Uses setBackgroundResource() instead of setting a raw Drawable object
 * directly. On MaterialButton (API 35+ / Material 1.14+) the
 * setBackground(Drawable) override throws an exception, so we always go
 * through resource IDs to stay compatible.
 */
object UiUtils {

    fun styleChip(button: Button, active: Boolean) {
        // The Material theme tints every button with colorPrimary. That tint must
        // be cleared first, otherwise the light chip drawable below is painted
        // solid brand green and the dark chip label becomes unreadable.
        button.backgroundTintList = null
        // Load the XML shape through a resource id: setBackground(Drawable) is
        // rejected by MaterialButton on newer platform versions.
        val bgRes = if (active) R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
        button.setBackgroundResource(bgRes)
        button.setTextColor(
            ContextCompat.getColor(
                button.context,
                if (active) R.color.chip_active_text else R.color.chip_inactive_text
            )
        )
        // Terpilih = hijau penuh + huruf tebal, jadi bedanya kelihatan jelas di layar HP.
        button.setTypeface(
            button.typeface,
            if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
        )
    }
}
