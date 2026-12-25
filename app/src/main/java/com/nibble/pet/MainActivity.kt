package com.nibble.pet

import android.app.Activity
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView

/** The live room, full screen: touch Nibble, the bowls, the yarn, the floor or the window. */
class MainActivity : Activity() {
    private lateinit var cat: CatView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        cat = CatView(this).apply { contentDescription = getString(R.string.room_desc) }
        findViewById<FrameLayout>(R.id.room).addView(cat)
        cat.stage.onCare = { refresh() }
        findViewById<View>(R.id.addWidget).setOnClickListener {
            val mgr = AppWidgetManager.getInstance(this)
            if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(this, NibbleWidget::class.java), null, null)
            else (it as TextView).text = getString(R.string.add_from_list)
        }
        findViewById<View>(R.id.addWallpaper).setOnClickListener {
            val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, NibbleWallpaper::class.java))
            try { startActivity(direct) } catch (e: ActivityNotFoundException) {
                try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (e: ActivityNotFoundException) { (it as TextView).text = getString(R.string.no_wallpaper) }
            }
        }
    }

    private fun refresh() {
        val v = Pet.view(this)
        findViewById<TextView>(R.id.mood).text = v.word
        findViewById<TextView>(R.id.hint).text = getString(if (v.asleep) R.string.hint_asleep else R.string.hint_awake)
        for ((bar, need) in listOf(R.id.barFood to "food", R.id.barWater to "water", R.id.barLove to "love", R.id.barFun to "fun"))
            findViewById<ProgressBar>(bar).setProgress((v.levels.getValue(need) * 25).toInt(), true)
    }

    override fun onResume() { super.onResume(); refresh(); cat.running = true }
    override fun onPause() { cat.running = false; NibbleWidget.refreshAll(this); super.onPause() }
}
