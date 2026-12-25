package com.nibble.pet

import java.awt.*
import java.awt.geom.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Java2D backend: the same engine the phone runs, rendered on a desktop. */
class AwtPen(val g: Graphics2D) : Pen {
    init { g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE) }
    private fun c(i: Int) { g.color = Color(i, true) }
    override fun circle(x: Float, y: Float, r: Float, color: Int) = oval(x, y, r, r, color)
    override fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int) { c(color); g.fill(Ellipse2D.Float(x - rx, y - ry, rx * 2, ry * 2)) }
    private fun path(p: FloatArray, n: Int, close: Boolean) = Path2D.Float().apply { moveTo(p[0], p[1]); for (i in 1 until n) lineTo(p[i * 2], p[i * 2 + 1]); if (close) closePath() }
    override fun poly(p: FloatArray, n: Int, color: Int) { c(color); g.fill(path(p, n, true)) }
    override fun line(p: FloatArray, n: Int, width: Float, color: Int) { c(color); g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(path(p, n, false)) }
}
fun frame(w: Int, h: Int, s: Float, ox: Float, oy: Float, bg: Int?, d: (Pen) -> Unit): BufferedImage {
    val im = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); val g = im.createGraphics()
    if (bg != null) { g.color = Color(bg); g.fillRect(0, 0, w, h) }
    val pen = AwtPen(g); g.translate(ox.toDouble(), oy.toDouble()); g.scale(s.toDouble(), s.toDouble()); d(pen); g.dispose(); return im
}
object Sheet { @JvmStatic fun main(a: Array<String>) {
    val out = BufferedImage(1600, 1500, BufferedImage.TYPE_INT_RGB); val g = out.createGraphics(); g.color = Color(0xEEE4D4); g.fillRect(0, 0, 1600, 1500)
    fun cell(i: Int, d: (Pen) -> Unit) { g.drawImage(frame(200, 215, 1.75f, 100f, 180f, null, d), (i % 8) * 200, (i / 8) * 215, null) }
    for (i in 0..7) { val w = CatWorld(); w.whims = false; w.start(Act.STAND); w.place(0f, 0f, i * Math.PI.toFloat() / 4); w.snap(); cell(i) { w.rig.draw(it) } }
    for (i in 0..7) { val w = CatWorld(); w.whims = false; w.start(Act.SIT); w.place(0f, 0f, i * Math.PI.toFloat() / 4); w.snap(); cell(8 + i) { w.rig.draw(it) } }
    var c = 16
    for ((act, h) in listOf(Act.EAT to Math.PI.toFloat()-.85f, Act.DRINK to .85f, Act.PLAY to .3f, Act.LOAF to .95f, Act.STRETCH to .3f)) {
        val w = CatWorld(); w.whims = false; w.place(0f, 0f, h); w.bowlX = -33f; w.bowlY = 37.5f; w.milkX = 33f; w.milkY = 37.5f; w.yarnX = 50f; w.yarnY = 14f
        if (act != Act.EAT) w.bowlX = 900f; if (act != Act.DRINK) w.milkX = 900f; if (act != Act.PLAY) w.yarnX = 900f
        w.maxX = 999f; w.start(act); val times = when (act) { Act.PLAY -> floatArrayOf(.7f, 1.2f, 1.6f, 2.2f, 2.37f, 2.7f, 3.5f, 4.4f); else -> FloatArray(8) { .25f + it * .32f } }
        var tt = 0f; for (q in times) { while (tt < q) { w.step(1 / 60f); tt += 1 / 60f }; cell(c++) { w.draw(it) } }
    }
    ImageIO.write(out, "png", File(a[0])) } }

object Strip { @JvmStatic fun main(a: Array<String>) { // extra poses, large
    val out = BufferedImage(1500, 900, BufferedImage.TYPE_INT_RGB); val g = out.createGraphics(); g.color = Color(0xEEE4D4); g.fillRect(0, 0, 1500, 900)
    listOf(Act.SIT to 1f, Act.PET to 1.2f, Act.YAWN to 1.1f, Act.SLEEP to 1.4f, Act.EAT to .9f, Act.EAT to 1.8f, Act.DRINK to 1.4f, Act.PLAY to 4.3f, Act.LOAF to 3f, Act.STAND to .5f).forEachIndexed { i, (act, q) ->
        val w = CatWorld(); w.whims = false; w.place(0f, 0f, when (act) { Act.EAT -> 2.29f; Act.DRINK -> .85f; Act.PLAY -> .3f; Act.SLEEP -> .55f; else -> .95f })
        w.bowlX = if (act == Act.EAT) -33f else 900f; w.bowlY = 37.5f; w.milkX = if (act == Act.DRINK) 33f else 900f; w.milkY = 37.5f; w.yarnX = if (act == Act.PLAY) 50f else 900f; w.yarnY = 14f; w.maxX = 999f
        w.start(act); var t = 0f; while (t < q) { w.step(1 / 60f); t += 1 / 60f }
        g.drawImage(frame(300, 450, 3f, 150f - w.rig.x * 3f, 350f, null) { w.draw(it) }, i % 5 * 300, i / 5 * 450, null) }
    ImageIO.write(out, "png", File(a[0])) } }

object Movie { @JvmStatic fun main(a: Array<String>) { // one continuous take: every action blends into the next
    val W = 480; val H = 640; val s = 1.75f; val ox = W / 2f; val oy = 430f
    val bg = frame(W, H, s, ox, oy, 0) { Room.draw(it, -138f, -248f, 138f, 122f, -52f, false, -68f, -165f, 0f, 20f, 105f) }
    val w = CatWorld(4); w.whims = true; w.place(0f, 20f, 1f); w.snap(); w.bedY = 20f; w.bowlX = -110f; w.bowlY = 190f; w.milkX = 110f; w.milkY = 190f; w.yarnX = 80f; w.yarnY = 100f; w.minX = -120f; w.maxX = 120f; w.minY = -60f; w.maxY = 270f
    val cues = listOf(.8f to { w.feed() }, 9.6f to { w.drink() }, 18.6f to { w.play() }, 27f to { w.walkTo(-10f, 120f) }, 29f to { w.pet() }, 32.6f to { w.start(Act.LOAF) }, 38f to { w.sleep() })
    var c = 0; var f = 0; var t = 0f; val fps = 30
    File(a[0]).mkdirs()
    while (t < 43f) { while (c < cues.size && t >= cues[c].first) cues[c++].second(); repeat(2) { w.step(1f / fps / 2) }; t += 1f / fps
        val im = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); val g = im.createGraphics(); g.drawImage(bg, 0, 0, null); g.translate(ox.toDouble(), oy.toDouble()); g.scale(s.toDouble(), s.toDouble()); w.draw(AwtPen(g)); g.dispose()
        ImageIO.write(im, "bmp", File(a[0], "%04d.bmp".format(f++))) } } }

object Play { @JvmStatic fun main(a: Array<String>) { // the play engine alone, 5 stills a second
    val out = BufferedImage(1920, 1500, BufferedImage.TYPE_INT_RGB); val g = out.createGraphics(); g.color = Color(0xEEE4D4); g.fillRect(0, 0, 1920, 1500)
    val w = CatWorld(a[1].toInt()); w.whims = false; w.minX = -130f; w.maxX = 130f; w.minY = -40f; w.maxY = 120f; w.bowlX = 900f; w.milkX = 900f; w.place(-70f, 0f, .95f); w.snap(); w.yarnX = 40f; w.yarnY = 40f; w.play()
    for (i in 0 until 48) { g.drawImage(frame(318, 185, 1.1f, 159f, 110f, 0xEEE4D4) { w.draw(it) }, i % 6 * 320, i / 6 * 187, null); repeat(12) { w.step(1 / 60f) } }
    ImageIO.write(out, "png", File(a[0])) } }
