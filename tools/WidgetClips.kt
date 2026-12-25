package com.nibble.pet

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI

/**
 * Renders the home screen widget's clips from the live rig. Every clip starts and ends on the same
 * pose (HOME, or curled up asleep), so nothing jumps when one follows another. Each frame is cropped
 * to what moved and put back in place by an <inset> drawable, which keeps launcher memory low.
 */
object WidgetClips {
    const val L = -132f; const val T = -108f; const val W = 264f; const val H = 148.5f; const val FPS = 12
    private const val CAT = CatWorld.CAT

    class Snap(w: CatWorld) { val pose = w.rig.pose.v.copyOf(); val x = w.rig.x; val y = w.rig.y; val h = w.rig.heading; val tail = w.rig.tailPhase; val yx = w.yarnX; val yy = w.yarnY }
    private fun near(a: Float, b: Float, k: Float): Float { val tau = 2 * PI.toFloat(); var d = (b - a) % tau; if (d > tau / 2) d -= tau; if (d < -tau / 2) d += tau; return a + d * k }

    class Clip(val name: String, val res: Float, val parts: Int = CAT) { val shots = ArrayList<BufferedImage>(); val seq = ArrayList<Pair<String, Int>>() }

    private var homeX = 46f; private var homeY = 68f
    private fun world(seed: Int = 5): CatWorld { val w = CatWorld(seed); w.whims = false; w.blinkSoon()
        w.bowlX = -92f; w.bowlY = 46f; w.milkX = 92f; w.milkY = 46f; w.yarnX = homeX; w.yarnY = homeY; w.minX = -112f; w.maxX = 112f; w.minY = -20f; w.maxY = 60f; w.food = .15f; w.milk = .15f
        w.place(0f, 0f, .95f); w.start(Act.SIT); w.snap(); return w }

    private fun shot(c: Clip, w: CatWorld, to: Snap?, k: Float) {
        val s = c.res; val keep = Snap(w)
        if (to != null) { val r = w.rig; for (i in 0 until Pose.N) r.pose.v[i] += (to.pose[i] - r.pose.v[i]) * k
            r.x += (to.x - r.x) * k; r.y += (to.y - r.y) * k; r.heading = near(r.heading, to.h, k); r.tailPhase = near(r.tailPhase, to.tail, k); w.yarnX += (to.yx - w.yarnX) * k; w.yarnY += (to.yy - w.yarnY) * k }
        var parts = c.parts; if (w.food < .17f) parts = parts and CatWorld.BOWL.inv(); if (w.milk < .17f) parts = parts and CatWorld.MILK.inv()
        c.shots.add(frame(Math.round(W * s), Math.round(H * s), s, -L * s, -T * s, null) { w.draw(it, parts) })
        val r = w.rig; keep.pose.copyInto(r.pose.v); r.x = keep.x; r.y = keep.y; r.heading = keep.h; r.tailPhase = keep.tail; w.yarnX = keep.yx; w.yarnY = keep.yy
    }
    private fun ease(x: Float) = x * x * (3 - 2 * x)

    /** Films [w] for [secs], then eases the last [blend] frames into [to]. */
    private fun film(c: Clip, w: CatWorld, secs: Float, to: Snap, blend: Int = 8, each: (Float) -> Unit = {}) {
        val n = Math.round(secs * FPS); val from = c.shots.size
        for (i in 0 until n) { each(i / FPS.toFloat()); val left = n - i; shot(c, w, if (left <= blend) to else null, ease((blend - left + 1f) / (blend + 1f)).coerceIn(0f, 1f)); repeat(4) { w.step(1f / FPS / 4) } }
        for (i in from until c.shots.size) c.seq.add(c.name to i)
    }

    /** Frames, distance from the ball's start to its end, paw strikes. */
    private fun game(seed: Int): Triple<Int, Double, Int> { val w = world(seed); w.brief = true; w.onDone = { if (it == Act.PLAY) w.walkTo(0f, 0f) }; w.play(); var n = 0
        while (n < 100 && !(w.act == Act.SIT && n > 10)) { repeat(4) { w.step(1f / FPS / 4) }; n++ }
        return Triple(n, Math.hypot((w.yarnX - homeX).toDouble(), (w.yarnY - homeY).toDouble()), w.hits) }

    @JvmStatic fun main(a: Array<String>) {
        val res = File(a[0]); val kt = File(a[1]); val only = a.drop(2).toSet(); val png = File(res, "drawable-nodpi"); val xml = File(res, "drawable")
        // find a game that ends with the ball where it began, so nothing slides back between clips
        var best = Triple(0, 0, 1e9); var bx = 46f; var by = 68f
        for (hx in 36..60 step 3) for (hy in 56..72 step 4) { homeX = hx.toFloat(); homeY = hy.toFloat(); for (seed in 1..150) { val (n, d, h) = game(seed); if (n in 48..86 && h >= 2 && d < best.third) { best = Triple(seed, n, d); bx = homeX; by = homeY } } }
        homeX = bx; homeY = by; val pick = best; println("play seed ${pick.first}: ${pick.second} frames, home $bx,$by, ball stops ${"%.1f".format(pick.third)} away")
        val home = Snap(world()); val clips = ArrayList<Clip>()
        val bed = world().let { it.start(Act.SLEEP); it.place(0f, 0f, .55f); it.snap(); Snap(it) }
        fun clip(n: String, s: Float, parts: Int = CAT, f: (Clip) -> Unit) { val c = Clip(n, s, parts); f(c); clips.add(c) }
        fun rest(c: Clip, times: Int) { repeat(times) { for (i in 0 until 20) c.seq.add("rest" to i) } }

        clip("rest", 2.0f) { film(it, world(), 20f / FPS, home, 9) }
        clip("idle", 2.0f) { c -> rest(c, 1); val w = world(11); film(c, w, 3f, home) { t -> if (t < .1f) w.lookAt(-60f, 90f, 1.1f) else if (t in 1.15f..1.2f) w.lookAt(120f, 40f, 1f) }; rest(c, 1) }
        clip("loaf", 2.0f) { c -> val w = world(3); w.start(Act.LOAF); var cut = false; film(c, w, 4.6f, home) { if (w.t > 3f && !cut) { cut = true; w.seek(7.9f) } }; rest(c, 3) }
        clip("yawn", 2.0f) { c -> val w = world(3); w.start(Act.YAWN); film(c, w, 2.3f, home); rest(c, 3) }
        clip("sad", 2.0f) { c -> val w = world(9); w.gloom = 1f; w.snap(); val s = Snap(w); film(c, w, 3f, s) }
        clip("love", 2.0f) { c -> val w = world(4); w.pet(); film(c, w, 3.9f, home) }
        clip("stretch", 1.9f) { c -> val w = world(4); w.start(Act.SLEEP); w.place(0f, 0f, .55f); w.snap(); w.wake(); film(c, w, 3.5f, home) }
        clip("liedown", 2.0f) { c -> val w = world(4); w.sleep(); film(c, w, 1.8f, bed) }
        clip("sleep", 2.0f) { c -> val w = world(4); w.start(Act.SLEEP); w.place(0f, 0f, .55f); w.snap(); repeat(200) { w.step(.02f) }; val s = Snap(w); film(c, w, (2 * PI / 1.5).toFloat(), s, 6) }
        clip("eat", 1.6f, CAT or CatWorld.BOWL) { c -> val w = world(4); w.feed(); var cut = false; w.onDone = { if (it == Act.EAT) w.walkTo(0f, 0f) }
            film(c, w, 5.5f, home) { if (w.act == Act.EAT && w.t > 2.1f && !cut) { cut = true; w.food = .45f; w.seek(3.9f) } } }
        clip("drink", 1.6f, CAT or CatWorld.MILK) { c -> val w = world(4); w.drink(); var cut = false; w.onDone = { if (it == Act.DRINK) w.walkTo(0f, 0f) }
            film(c, w, 5.5f, home) { if (w.act == Act.DRINK && w.t > 2.1f && !cut) { cut = true; w.milk = .45f; w.seek(3.9f) } } }
        clip("play", 1.6f, CAT or CatWorld.YARN) { c -> val w = world(pick.first); w.brief = true; w.onDone = { if (it == Act.PLAY) w.walkTo(0f, 0f) }; w.play(); film(c, w, (pick.second + 6f) / FPS, home, 11) }

        File(a[0]).mkdirs(); png.mkdirs(); xml.mkdirs()
        val k = StringBuilder("package com.nibble.pet\n\n// Generated by tools/WidgetClips.kt. Do not edit.\nclass Clip(val order: () -> IntArray)\n\nobject Clips {\n    const val FRAME_MS = ${1000 / FPS}\n")
        var total: Double
        for (c in clips) { total = 0.0
            c.shots.forEachIndexed { i, im -> total += put(png, xml, "f_${c.name}_$i", "nib_${c.name}_$i", im) }
            println("%-8s %3d frames  %4.1f MB  %4.1f s".format(c.name, c.shots.size, total / 1e6, c.seq.size / FPS.toDouble()))
            k.append("    private val ${c.name}F get() = intArrayOf(${c.shots.indices.joinToString { "R.drawable.nib_${c.name}_$it" }})\n")
        }
        k.append("    fun rest() = restF\n    /** Drawables of a clip in play order. A repeated id costs no extra memory. */\n    fun of(name: String): IntArray = when (name) {\n")
        for (c in clips) if (c.name != "rest") { val runs = ArrayList<String>(); var i = 0; while (i < c.seq.size) { val n = c.seq[i].first; var j = i; while (j < c.seq.size && c.seq[j].first == n) j++; val len = clips.first { it.name == n }.shots.size; repeat((j - i) / len) { runs.add("${n}F") }; i = j }; k.append("        \"${c.name}\" -> ${runs.joinToString(" + ")}\n") }
        k.append("        else -> restF\n    }\n    /** Playing time in milliseconds. */\n    fun length(name: String): Long = of(name).size.toLong() * FRAME_MS\n}\n"); kt.writeText(k.toString().replace("class Clip(val order: () -> IntArray)\n\n", ""))

        // the room, day and night, with the bowls' insides; then the rims, the yarn and the need bubbles that go in front
        val w = world(); val rs = 2.7f
        fun full(s: Float, bg: Int?, d: (Pen) -> Unit) = frame(Math.round(W * s), Math.round(H * s), s, -L * s, -T * s, bg, d)
        for (night in listOf(false, true)) { val im = full(rs, 0) { Room.draw(it, L, T, L + W, T + H, -24f, night, -88f, -68f, 0f, 4f, 104f, .56f); w.draw(it, CatWorld.BOWL or CatWorld.MILK) }
            val o = BufferedImage(im.width, im.height, BufferedImage.TYPE_INT_RGB); o.createGraphics().drawImage(im, 0, 0, null); ImageIO.write(o, "png", File(png, if (night) "room_night.png" else "room_day.png")) }
        val rims = full(rs, null) { w.draw(it, CatWorld.BOWL_RIM or CatWorld.MILK_RIM) }; put(png, xml, "f_rims", "room_rims", rims)
        val yarn = full(rs, null) { w.draw(it, CatWorld.YARN) }; put(png, xml, "f_yarn", "room_yarn", yarn)
        // launcher icon and widget preview
        ImageIO.write(frame(432, 432, 3.6f, 206f, 372f, 0xFBB6C2) { w.rig.heading = 1.57f; w.draw(it, CAT); w.rig.heading = .95f }, "png", File(png, "icon.png"))
        val pv = BufferedImage(713, 401, BufferedImage.TYPE_INT_RGB); val pg = pv.createGraphics()
        for (im in listOf(ImageIO.read(File(png, "room_day.png")), full(rs, null) { w.draw(it, CAT) }, rims, yarn)) pg.drawImage(im, 0, 0, null)
        ImageIO.write(pv, "png", File(png, "preview.png"))
        // proof sheet
        val p = BufferedImage(1500, clips.size * 95, BufferedImage.TYPE_INT_RGB); val g = p.createGraphics(); g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val room = ImageIO.read(File(png, "room_day.png"))
        clips.forEachIndexed { r, c -> for (i in 0 until 9) { val q = c.shots[i * (c.shots.size - 1) / 8]; for (im in listOfNotNull(room, q, rims, if (c.name == "play") null else yarn)) g.drawImage(im, i * 166, r * 95, 165, 93, null) } }
        ImageIO.write(p, "png", File(a[2]))
    }
    /** Saves the part of [im] that has paint, plus the inset drawable that puts it back in place. Returns its bytes in memory. */
    private fun put(png: File, xml: File, img: String, name: String, im: BufferedImage): Double {
        val b = box(im); val cw = b[2] - b[0]; val ch = b[3] - b[1]
        ImageIO.write(im.getSubimage(b[0], b[1], cw, ch), "png", File(png, "$img.png"))
        // half a pixel of slack, so rounding down lands every frame on the same size
        val fw = 1 - cw / (im.width + .5); val fh = 1 - ch / (im.height + .5); val l = b[0] / im.width.toDouble(); val t = b[1] / im.height.toDouble()
        File(xml, "$name.xml").writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<inset xmlns:android=\"http://schemas.android.com/apk/res/android\" android:drawable=\"@drawable/$img\" android:insetLeft=\"%.4f%%\" android:insetTop=\"%.4f%%\" android:insetRight=\"%.4f%%\" android:insetBottom=\"%.4f%%\" />\n".format(l * 100, t * 100, (fw - l) * 100, (fh - t) * 100))
        return cw * ch * 4.0
    }
    private fun box(im: BufferedImage): IntArray { var x0 = im.width; var y0 = im.height; var x1 = 0; var y1 = 0
        val d = im.getRGB(0, 0, im.width, im.height, null, 0, im.width)
        for (y in 0 until im.height) for (x in 0 until im.width) if (d[y * im.width + x] ushr 24 > 2) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        return intArrayOf(x0, y0, x1 + 1, y1 + 1) }
}
