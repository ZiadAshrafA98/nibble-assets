package com.nibble.pet

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** A small screen: it shows the cat and offers to place the widget. */
class MainActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#FFF6E8"))
        }
        box.addView(ImageView(this).apply {
            setImageResource(R.drawable.nib_happy_1)
            adjustViewBounds = true
            contentDescription = "Nibble the cat"
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(TextView(this).apply {
            text = "Nibble the cat lives in a cozy room on your home screen. Tap the bowl, the milk, the yarn or Nibble to care for it. Tap the window to tuck it in. Long-press the home screen, open Widgets, and add Nibble. Or tap the button."
            textSize = 16f
            setTextColor(Color.parseColor("#3A2A1E"))
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, pad)
        })
        box.addView(Button(this).apply {
            text = "Add to home screen"
            setOnClickListener {
                val mgr = AppWidgetManager.getInstance(this@MainActivity)
                if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(this@MainActivity, NibbleWidget::class.java), null, null)
                else text = "Add it from the Widgets list"
            }
        })
        setContentView(box)
    }
}
