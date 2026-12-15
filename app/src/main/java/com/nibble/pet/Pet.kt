package com.nibble.pet

import android.content.Context
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/** Nibble's needs. Each level runs from 0 to 4 and drops by the hour; care adds 1.5. */
object Pet {
    private const val PREFS = "nibble"
    private const val HOUR = 3_600_000L
    const val REACT_MS = 6_000L

    val NEEDS = listOf("food", "water", "love")
    private val HOURS = mapOf("food" to 3.0, "water" to 2.5, "love" to 4.0)

    data class View(val word: String, val anim: String, val levels: Map<String, Double>, val asleep: Boolean)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun level(ctx: Context, need: String, now: Long = System.currentTimeMillis()): Double {
        val p = prefs(ctx)
        val at = p.getLong("${need}_at", 0L)
        if (at == 0L) return 3.0
        val v = p.getFloat("${need}_v", 3f).toDouble()
        return max(0.0, min(4.0, v - (now - at).toDouble() / (HOURS.getValue(need) * HOUR)))
    }

    fun care(ctx: Context, need: String) {
        val now = System.currentTimeMillis()
        val v = min(4.0, level(ctx, need, now) + 1.5)
        prefs(ctx).edit()
            .putFloat("${need}_v", v.toFloat()).putLong("${need}_at", now)
            .putBoolean("asleep", false)
            .putString("said", need).putLong("said_at", now)
            .apply()
    }

    fun toggleSleep(ctx: Context) {
        val p = prefs(ctx)
        val asleep = !isAsleep(ctx)
        p.edit().putBoolean("asleep", asleep).putBoolean("woke", !asleep)
            .putString("said", if (asleep) "sleep" else "wake").putLong("said_at", System.currentTimeMillis()).apply()
    }

    private fun night(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 22 || h < 7
    }

    /** Asleep when tucked in, or at night unless you woke it up tonight. */
    fun isAsleep(ctx: Context): Boolean {
        val p = prefs(ctx)
        if (p.getBoolean("asleep", false)) return true
        if (!night()) { if (p.getBoolean("woke", false)) p.edit().putBoolean("woke", false).apply(); return false }
        return !p.getBoolean("woke", false)
    }

    fun view(ctx: Context): View {
        val now = System.currentTimeMillis()
        val p = prefs(ctx)
        val levels = NEEDS.associateWith { level(ctx, it, now) }
        val said = p.getString("said", "") ?: ""
        val fresh = now - p.getLong("said_at", 0L) < REACT_MS
        val asleep = isAsleep(ctx)
        val low = levels.minByOrNull { it.value }!!
        return when {
            asleep -> View("Asleep", "sleep", levels, true)
            fresh && said == "food" -> View("Yum!", "eat", levels, false)
            fresh && said == "water" -> View("Slurp!", "drink", levels, false)
            fresh && said == "love" -> View("Purr...", "love", levels, false)
            fresh && said == "wake" -> View("Morning!", "happy", levels, false)
            low.value < 1.0 -> View(mapOf("food" to "Hungry", "water" to "Thirsty", "love" to "Lonely").getValue(low.key), "hungry", levels, false)
            low.value >= 3.0 -> View("Happy", "happy", levels, false)
            else -> View("Content", "idle", levels, false)
        }
    }
}
