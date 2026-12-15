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

    /** What the widget shows: the mood, a short line, the loop to play, and which care button to light. */
    data class View(val word: String, val hint: String, val anim: String, val levels: Map<String, Double>, val asleep: Boolean, val need: String?)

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
        val need = if (!asleep && low.value < 2.5) low.key else null
        val wants = mapOf("food" to "Wants a fish", "water" to "Wants some milk", "love" to "Wants a cuddle")
        val could = mapOf("food" to "Could use a fish", "water" to "Could use some milk", "love" to "Could use a cuddle")
        return when {
            asleep -> View("Asleep", "Napping in its box", "sleep", levels, true, null)
            fresh && said == "food" -> View("Yum!", "Munching a fish", "eat", levels, false, null)
            fresh && said == "water" -> View("Slurp!", "Lapping up milk", "drink", levels, false, null)
            fresh && said == "love" -> View("Purr...", "Loves the attention", "love", levels, false, null)
            fresh && said == "wake" -> View("Morning!", "Stretching awake", "happy", levels, false, need)
            low.value < 1.0 -> View(mapOf("food" to "Hungry", "water" to "Thirsty", "love" to "Lonely").getValue(low.key), wants.getValue(low.key), "hungry", levels, false, need)
            low.value >= 3.0 -> View("Happy", "Cozy in its box", "happy", levels, false, null)
            need != null -> View("Content", could.getValue(need), "idle", levels, false, need)
            else -> View("Content", "Cozy in its box", "idle", levels, false, null)
        }
    }
}
