package com.nibble.pet

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/** The home screen widget: a ViewFlipper loops the pixel frames, so the cat moves on its own. */
class NibbleWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { draw(ctx, mgr, it) }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        draw(ctx, mgr, id)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        val act = intent.action
        // Any tap wakes a sleeping cat. Only the window tucks it in.
        if (act in listOf(FEED, WATER, PET, PLAY) && Pet.isAsleep(ctx)) {
            Pet.toggleSleep(ctx); refreshAll(ctx); settleLater(ctx); return
        }
        when (act) {
            FEED -> Pet.care(ctx, "food")
            WATER -> Pet.care(ctx, "water")
            PET -> Pet.care(ctx, "love")
            PLAY -> Pet.care(ctx, "fun")
            SLEEP -> Pet.toggleSleep(ctx)
            SETTLE -> {}
            else -> return
        }
        refreshAll(ctx)
        if (act != SETTLE) settleLater(ctx)
    }

    companion object {
        const val FEED = "com.nibble.pet.FEED"
        const val WATER = "com.nibble.pet.WATER"
        const val PET = "com.nibble.pet.PET"
        const val SLEEP = "com.nibble.pet.SLEEP"
        const val PLAY = "com.nibble.pet.PLAY"
        private val PACE = mapOf("idle" to 145, "happy" to 129, "hungry" to 154, "thirsty" to 154, "lonely" to 154, "bored" to 158, "eat" to 129, "drink" to 129, "love" to 141, "play" to 154, "groom" to 145, "curious" to 125, "yawn" to 133, "sleep" to 145, "nap" to 145, "stretch" to 100, "walk" to 116)
        const val SETTLE = "com.nibble.pet.SETTLE"

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            mgr.getAppWidgetIds(ComponentName(ctx, NibbleWidget::class.java)).forEach { draw(ctx, mgr, it) }
        }

        private fun pending(ctx: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(ctx, code, Intent(ctx, NibbleWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** After a reaction (eating, drinking, purring) the cat goes back to its mood. */
        private fun settleLater(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.set(AlarmManager.RTC, System.currentTimeMillis() + Pet.REACT_MS + 500, pending(ctx, SETTLE, 9))
        }

        fun draw(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val v = Pet.view(ctx)
            val rv = RemoteViews(ctx.packageName, R.layout.widget)
            rv.setTextViewText(R.id.mood, v.word)
            rv.setTextViewText(R.id.hint, v.hint)

            rv.removeAllViews(R.id.flipper)
            for (t in 0 until 20) {
                val res = ctx.resources.getIdentifier("nib_${v.anim}_$t", "drawable", ctx.packageName)
                if (res == 0) break
                val frame = RemoteViews(ctx.packageName, R.layout.frame)
                frame.setImageViewResource(R.id.img, res)
                frame.setContentDescription(R.id.img, "Nibble the cat, ${v.word}")
                rv.addView(R.id.flipper, frame)
            }

            // Each loop plays at the pace of the video it was traced from.
            rv.setInt(R.id.flipper, "setFlipInterval", PACE[v.anim] ?: 140)

            val bars = listOf(R.id.barFood to "food", R.id.barWater to "water", R.id.barLove to "love", R.id.barFun to "fun")
            for ((bar, need) in bars) rv.setProgressBar(bar, 100, (v.levels.getValue(need) * 25).toInt(), false)

            // In a short cell the bars go, so the room keeps its space.
            val h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250)
            rv.setViewVisibility(R.id.bars, if (h in 1..199) View.GONE else View.VISIBLE)

            // The room is the controls: tap the window, the bowl, the cat, the yarn or the milk.
            rv.setContentDescription(R.id.zWindow, if (v.asleep) "Window: wake Nibble" else "Window: tuck Nibble in")
            rv.setOnClickPendingIntent(R.id.zWindow, pending(ctx, SLEEP, 4))
            rv.setOnClickPendingIntent(R.id.zBowl, pending(ctx, FEED, 1))
            rv.setOnClickPendingIntent(R.id.zMilk, pending(ctx, WATER, 2))
            rv.setOnClickPendingIntent(R.id.zCat, pending(ctx, PET, 3))
            rv.setOnClickPendingIntent(R.id.zYarn, pending(ctx, PLAY, 5))
            mgr.updateAppWidget(id, rv)
        }
    }
}
