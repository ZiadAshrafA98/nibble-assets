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
        when (intent.action) {
            FEED -> Pet.care(ctx, "food")
            WATER -> Pet.care(ctx, "water")
            PET -> Pet.care(ctx, "love")
            SLEEP -> Pet.toggleSleep(ctx)
            SETTLE -> {}
            else -> return
        }
        refreshAll(ctx)
        if (intent.action != SETTLE) settleLater(ctx)
    }

    companion object {
        const val FEED = "com.nibble.pet.FEED"
        const val WATER = "com.nibble.pet.WATER"
        const val PET = "com.nibble.pet.PET"
        const val SLEEP = "com.nibble.pet.SLEEP"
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
            for (t in 0 until 4) {
                val frame = RemoteViews(ctx.packageName, R.layout.frame)
                val res = ctx.resources.getIdentifier("nib_${v.anim}_$t", "drawable", ctx.packageName)
                frame.setImageViewResource(R.id.img, res)
                frame.setContentDescription(R.id.img, "Nibble the cat, ${v.word}")
                rv.addView(R.id.flipper, frame)
            }

            rv.setProgressBar(R.id.barFood, 100, (v.levels.getValue("food") * 25).toInt(), false)
            rv.setProgressBar(R.id.barWater, 100, (v.levels.getValue("water") * 25).toInt(), false)
            rv.setProgressBar(R.id.barLove, 100, (v.levels.getValue("love") * 25).toInt(), false)

            // In a short cell the bars go, so the cat keeps its room.
            val h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250)
            rv.setViewVisibility(R.id.bars, if (h in 1..199) View.GONE else View.VISIBLE)

            // Care buttons: the one Nibble needs most is lit; the sleep button turns into Wake at night.
            val w = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val labels = if (w in 1..229) View.GONE else View.VISIBLE
            val keys = listOf(Triple(R.id.kFeed, R.id.tFeed, "food"), Triple(R.id.kWater, R.id.tWater, "water"), Triple(R.id.kPet, R.id.tPet, "love"), Triple(R.id.kSleep, R.id.tSleep, "sleep"))
            for ((key, label, need) in keys) {
                rv.setInt(key, "setBackgroundResource", if (need == v.need) R.drawable.key_hot else R.drawable.key)
                rv.setViewVisibility(label, labels)
            }
            rv.setImageViewResource(R.id.iSleep, if (v.asleep) R.drawable.ic_sun else R.drawable.ic_moon)
            rv.setTextViewText(R.id.tSleep, if (v.asleep) "Wake" else "Sleep")
            rv.setContentDescription(R.id.kSleep, if (v.asleep) "Wake up" else "Sleep")
            rv.setOnClickPendingIntent(R.id.kFeed, pending(ctx, FEED, 1))
            rv.setOnClickPendingIntent(R.id.kWater, pending(ctx, WATER, 2))
            rv.setOnClickPendingIntent(R.id.kPet, pending(ctx, PET, 3))
            rv.setOnClickPendingIntent(R.id.kSleep, pending(ctx, SLEEP, 4))
            mgr.updateAppWidget(id, rv)
        }
    }
}
