package com.nibble.pet

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View

/** The app's room. It redraws on every display refresh while it is on screen. */
class CatView(ctx: Context) : View(ctx) {
    val stage = Stage(ctx)
    private var last = 0L
    var running = false
        set(v) { field = v; last = 0L; if (v) { stage.mood(); postInvalidateOnAnimation() } }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = stage.layout(w, h)

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); val dt = if (last == 0L) 1f / 60 else (now - last) / 1e9f; last = now
        stage.draw(c, dt)
        if (running) postInvalidateOnAnimation()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { stage.touch(e); return true }
}
