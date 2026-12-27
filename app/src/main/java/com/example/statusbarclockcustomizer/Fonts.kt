package com.example.statusbarclockcustomizer

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import java.util.concurrent.ConcurrentHashMap

/** Loads weights from the bundled variable fonts (Outfit + JetBrains Mono). */
object Fonts {
    private val cache = ConcurrentHashMap<Long, Typeface>()

    fun outfit(context: Context, weight: Int = 400): Typeface =
        load(context, R.font.outfit_variable, weight)

    fun mono(context: Context, weight: Int = 500): Typeface =
        load(context, R.font.jetbrains_mono_variable, weight)

    private fun load(context: Context, fontRes: Int, weight: Int): Typeface {
        val key = (fontRes.toLong() shl 16) or weight.toLong()
        cache[key]?.let { return it }
        val base = context.resources.getFont(fontRes)
        val typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, weight, false)
        } else {
            Typeface.create(base, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        }
        cache[key] = typeface
        return typeface
    }
}
