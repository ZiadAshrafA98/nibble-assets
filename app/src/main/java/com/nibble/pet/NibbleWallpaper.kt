package com.nibble.pet

import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder

/** The same live room behind the home screen icons. It stops drawing whenever it is hidden. */
class NibbleWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Room()

    inner class Room : Engine(), Choreographer.FrameCallback {
        private val stage = Stage(this@NibbleWallpaper, .56f)
        private var shown = false
        private var last = 0L
        private var skip = false

        override fun onCreate(holder: SurfaceHolder) { super.onCreate(holder); setTouchEventsEnabled(true) }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) { super.onSurfaceChanged(holder, format, w, h); stage.layout(w, h); paint(0f) }
        override fun onVisibilityChanged(visible: Boolean) {
            shown = visible; last = 0L
            Choreographer.getInstance().removeFrameCallback(this)
            if (visible) { stage.mood(); Choreographer.getInstance().postFrameCallback(this) } else NibbleWidget.refreshAll(this@NibbleWallpaper)
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) { shown = false; Choreographer.getInstance().removeFrameCallback(this); super.onSurfaceDestroyed(holder) }
        override fun onDestroy() { shown = false; Choreographer.getInstance().removeFrameCallback(this); stage.release(); super.onDestroy() }
        override fun onTouchEvent(e: MotionEvent) { stage.touch(e) }

        override fun doFrame(now: Long) {
            if (!shown) return
            Choreographer.getInstance().postFrameCallback(this)
            // A sleeping cat needs half the frames, which saves battery.
            if (stage.world.act == Act.SLEEP) { skip = !skip; if (skip) return }
            val dt = if (last == 0L) 1f / 60 else (now - last) / 1e9f; last = now
            paint(dt)
        }
        private fun paint(dt: Float) {
            val holder = surfaceHolder
            val c = try { holder.lockHardwareCanvas() } catch (e: IllegalStateException) { null } ?: return
            try { stage.draw(c, dt) } finally { holder.unlockCanvasAndPost(c) }
        }
    }
}
