package com.nibble.pet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.hypot

/** Draws the engine's shapes on an Android canvas. */
class CanvasPen : Pen {
    lateinit var c: Canvas
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    override fun circle(x: Float, y: Float, r: Float, color: Int) { fill.color = color; c.drawCircle(x, y, r, fill) }
    override fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int) { fill.color = color; c.drawOval(x - rx, y - ry, x + rx, y + ry, fill) }
    private fun trace(p: FloatArray, n: Int) { path.rewind(); path.moveTo(p[0], p[1]); for (i in 1 until n) path.lineTo(p[i * 2], p[i * 2 + 1]) }
    override fun poly(p: FloatArray, n: Int, color: Int) { trace(p, n); path.close(); fill.color = color; c.drawPath(path, fill) }
    override fun line(p: FloatArray, n: Int, width: Float, color: Int) { trace(p, n); line.color = color; line.strokeWidth = width; c.drawPath(path, line) }
}

/** The live room: it fits the world to a screen, turns touches into actions and keeps the needs in step. */
class Stage(private val ctx: Context, private val topShare: Float = .52f) {
    val world = CatWorld((System.nanoTime() and 0xffff).toInt())
    private val pen = CanvasPen()
    private var room: Bitmap? = null
    private var roomNight = false
    private var w = 0; private var h = 0
    private var s = 1f; private var ox = 0f; private var oy = 0f
    private var winX = 0f; private var winY = 0f; private var plantX = 0f; private var horizon = 0f; private var k = 1f
    private var moodAt = 0L
    /** Called when Nibble gets care, so the screen refreshes its bars. */
    var onCare: (() -> Unit)? = null

    fun layout(nw: Int, nh: Int) {
        if (nw <= 0 || nh <= 0 || (nw == w && nh == h)) return
        val first = w == 0
        w = nw; h = nh
        val tall = h > w
        s = if (tall) w / 270f else minOf(h / 235f, w / 360f)
        val half = w / s / 2; ox = w / 2f; oy = h * (if (tall) topShare else .60f)
        val top = -oy / s; val bottom = (h - oy) / s
        horizon = -46f
        val low = minOf(bottom - 26f, if (tall) 96f else 60f) / CatWorld.SE   // the lowest spot Nibble walks to
        val c = world
        c.bedX = 0f; c.bedY = 0f
        c.minX = -half + 34f; c.maxX = half - 34f; c.minY = -45f; c.maxY = low
        c.bowlX = -minOf(half - 32f, 130f); c.milkX = -c.bowlX; c.bowlY = low * .55f; c.milkY = c.bowlY
        k = if (tall) 1f else .8f
        winX = -half * .48f; winY = maxOf(top + 75f * k, horizon - 100f * k); plantX = half * .74f
        if (first) { c.yarnX = half * .42f; c.yarnY = low * .85f; c.place(0f, 0f, .95f); c.start(if (Pet.isAsleep(ctx)) Act.SLEEP else Act.SIT); c.asleepWanted = Pet.isAsleep(ctx); mood(); c.snap() }
        else c.place(c.rig.x.coerceIn(c.minX, c.maxX), c.rig.y.coerceIn(c.minY, c.maxY), c.rig.heading)
        c.yarnX = c.yarnX.coerceIn(c.minX, c.maxX); c.yarnY = c.yarnY.coerceIn(c.minY, c.maxY)
        room = null
    }

    /** Reads the needs again: a low one droops the ears, and night or the window sends Nibble to bed. */
    fun mood() {
        moodAt = System.currentTimeMillis()
        val low = Pet.NEEDS.minOf { Pet.level(ctx, it) }
        world.gloom = (1.2 - low).coerceIn(0.0, 1.0).toFloat()
        val sleepy = Pet.isAsleep(ctx)
        if (sleepy && !world.asleepWanted && !world.busy) world.sleep()
        if (!sleepy && world.asleepWanted) world.wake()
        if (Pet.night() != roomNight) room = null
    }

    fun draw(c: Canvas, dt: Float) {
        if (w == 0) return
        if (System.currentTimeMillis() - moodAt > 5000) mood()
        world.step(dt)
        val bg = room ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            roomNight = Pet.night(); val q = Canvas(it); q.translate(ox, oy); q.scale(s, s); pen.c = q
            Room.draw(pen, -ox / s, -oy / s, (w - ox) / s, (h - oy) / s, horizon, roomNight, winX, winY, world.bedX, world.bedY, plantX, k); room = it
        }
        c.drawBitmap(bg, 0f, 0f, null)
        c.save(); c.translate(ox, oy); c.scale(s, s); pen.c = c; world.draw(pen); c.restore()
    }

    fun release() { room?.recycle(); room = null }

    // ---- touch ----
    private enum class Grab { NONE, CAT, YARN, FLOOR }
    private var grab = Grab.NONE; private var lx = 0f; private var ly = 0f; private var lt = 0L; private var vx = 0f; private var vy = 0f
    private var petted = false

    fun touch(e: MotionEvent) {
        if (w == 0) return
        val x = (e.x - ox) / s; val y = (e.y - oy) / s; val gy = y / CatWorld.SE; val c = world
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lx = x; ly = y; lt = e.eventTime; vx = 0f; vy = 0f; petted = false; grab = Grab.NONE
                val cy = c.rig.y * CatWorld.SE; val yy = c.yarnY * CatWorld.SE
                when {
                    hypot(x - c.yarnX, y - (yy - 10f)) < 22f -> { rouse(); grab = Grab.YARN }
                    abs(x - c.rig.x) < 36f && y > cy - 84f && y < cy + 10f -> grab = Grab.CAT
                    hypot(x - c.bowlX, y - (c.bowlY * CatWorld.SE - 5f)) < 34f -> { rouse(); c.feed(); care("food") }
                    hypot(x - c.milkX, y - (c.milkY * CatWorld.SE - 5f)) < 34f -> { rouse(); c.drink(); care("water") }
                    abs(x - winX) < 60f * k && abs(y - winY) < 64f * k -> { Pet.toggleSleep(ctx); if (Pet.isAsleep(ctx)) c.sleep() else c.wake(); onCare?.invoke() }
                    y > horizon -> { grab = Grab.FLOOR; if (c.act != Act.SLEEP) c.lookAt(x, gy) }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dt = ((e.eventTime - lt) / 1000f).coerceAtLeast(.004f)
                when (grab) {
                    Grab.YARN -> { vx += ((x - lx) / dt - vx) * .4f; vy += ((y - ly) / CatWorld.SE / dt - vy) * .4f; c.holdYarn(x, gy + 8f) }
                    Grab.CAT -> if (hypot(x - lx, y - ly) > 1f) { c.strokeAt((x - lx) / 5f); pet() }
                    Grab.FLOOR -> if (hypot(x - c.rig.x, (y - c.rig.y * CatWorld.SE)) > 20f && c.act != Act.SLEEP && (c.act == Act.WALK || !c.busy)) c.walkTo(x, gy)
                    else -> {}
                }
                lx = x; ly = y; lt = e.eventTime
            }
            MotionEvent.ACTION_UP -> {
                when (grab) {
                    Grab.YARN -> { val m = hypot(vx, vy).coerceAtLeast(1f); val lim = minOf(1f, 260f / m); c.throwYarn(vx * lim, vy * lim * .6f); c.play(); care("fun") }
                    Grab.CAT -> pet()
                    Grab.FLOOR -> if (c.act != Act.SLEEP) c.walkTo(x, gy)
                    else -> {}
                }
                grab = Grab.NONE
            }
            MotionEvent.ACTION_CANCEL -> grab = Grab.NONE
        }
    }

    private fun pet() {
        if (world.act == Act.SLEEP) { if (!petted) { petted = true; rouse(); world.wake() }; return }
        if (world.busy && world.act != Act.PET) return
        world.pet(); if (!petted) { petted = true; care("love") }
    }
    private fun rouse() { if (Pet.isAsleep(ctx)) Pet.toggleSleep(ctx) }
    private fun care(need: String) { Pet.care(ctx, need, false); mood(); onCare?.invoke() }
}
