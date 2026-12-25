package com.nibble.pet

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Soak test: random commands from random places. Every action must start, end, and move without jumps. */
object Check { @JvmStatic fun main(a: Array<String>) {
    val r = Random(1); var stuck = 0; var bad = 0; var runs = 0; var worst = 0f; var where = ""; var wobble = 0
    repeat(1500) { n ->
        val w = CatWorld(n); w.whims = false; w.minX = -101f; w.maxX = 101f; w.minY = -45f; w.maxY = 246f; w.bowlX = -103f; w.milkX = 103f; w.bowlY = 135f; w.milkY = 135f
        w.yarnX = -101 + r.nextFloat() * 202; w.yarnY = -45 + r.nextFloat() * 291; w.place(-101 + r.nextFloat() * 202, -45 + r.nextFloat() * 291, r.nextFloat() * 6.28f)
        if (n % 5 == 0) w.start(Act.SLEEP); w.snap()
        val want = listOf(Act.EAT, Act.DRINK, Act.PLAY, Act.SLEEP, Act.SIT, Act.PET)[r.nextInt(6)]
        when (want) { Act.EAT -> w.feed(); Act.DRINK -> w.drink(); Act.PLAY -> w.play(); Act.SLEEP -> w.sleep(); Act.PET -> w.pet(); else -> w.walkTo(-101 + r.nextFloat() * 202, -45 + r.nextFloat() * 291) }
        runs++; var reached = false; var t = 0f; var ended = false; val pp = w.rig.pose.v.copyOf(); var ph = w.rig.heading; var px = w.rig.x; var py = w.rig.y; var turned = 0f
        while (t < 16f && !ended) { w.step(1 / 60f); t += 1 / 60f; if (w.act == want) reached = true
            for (i in 0 until Pose.N) { val v = w.rig.pose.v[i]; if (!v.isFinite()) bad++; if (i < 11 && abs(v - pp[i]) > worst) { worst = abs(v - pp[i]); where = "$want ${w.act} pose[$i] t=${w.t}" }; pp[i] = v }
            turned += abs(w.rig.heading - ph); ph = w.rig.heading; if (hypot(w.rig.x - px, w.rig.y - py) > 5f) bad++; px = w.rig.x; py = w.rig.y
            if (reached && (w.act == Act.SIT && want != Act.SIT || want == Act.SLEEP || want == Act.SIT)) ended = true }
        if (!ended && !(want == Act.PET && n % 5 == 0)) { stuck++; if (stuck < 5) println("stuck: $want at ${w.rig.x},${w.rig.y} act=${w.act}") }
        if (turned > 11f) wobble++
    }
    println("runs $runs  stuck $stuck  jumps/NaN $bad  spinning $wobble  largest body step per 60 fps frame %.2f ($where)".format(worst))
    val w = CatWorld(); val im = java.awt.image.BufferedImage(1080, 1900, 2); val pen = AwtPen(im.createGraphics()); pen.g.translate(540, 900); pen.g.scale(4.0, 4.0)
    var shapes = 0; w.draw(object : Pen { override fun circle(x: Float, y: Float, r: Float, color: Int) { shapes++ }; override fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int) { shapes++ }; override fun poly(p: FloatArray, n: Int, color: Int) { shapes++ }; override fun line(p: FloatArray, n: Int, width: Float, color: Int) { shapes++ } })
    println("shapes per frame $shapes")
} }
