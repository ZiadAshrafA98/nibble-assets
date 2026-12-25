package com.nibble.pet

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The still room behind Nibble, drawn once and cached by the host. Units match CatWorld's screen units. */
object Room {
    private const val OL = 0xFF5E2B20.toInt()
    private fun rect(p: Pen, l: Float, t: Float, r: Float, b: Float, c: Int) = p.poly(floatArrayOf(l, t, r, t, r, b, l, b), 4, c)
    private fun box(p: Pen, l: Float, t: Float, r: Float, b: Float, c: Int, o: Float = 2.2f) { p.line(floatArrayOf(l, t, r, t, r, b, l, b, l, t), 5, o * 2, OL); rect(p, l, t, r, b, c) }

    /** [horizon] is where wall meets floor. [bed] is the cushion centre on the ground. */
    fun draw(p: Pen, l: Float, t: Float, r: Float, b: Float, horizon: Float, night: Boolean, winX: Float, winY: Float, bedX: Float, bedY: Float, plantX: Float, k: Float = 1f) {
        val wall = if (night) 0xFF6B6385.toInt() else 0xFFFBEBD3.toInt(); val wall2 = if (night) 0xFF635B7D.toInt() else 0xFFF6E0C2.toInt()
        val floor = if (night) 0xFF7D6270.toInt() else 0xFFE8C49A.toInt(); val seam = if (night) 0xFF6F5565.toInt() else 0xFFD9B084.toInt()
        val wood = if (night) 0xFF8C6458.toInt() else 0xFFC58F5E.toInt(); val woodHi = if (night) 0xFF9E7466.toInt() else 0xFFD9A776.toInt()
        rect(p, l, t, r, horizon, wall)
        var x = l - (l % 46f) - 46f; while (x < r) { rect(p, x, t, x + 15f, horizon, wall2); x += 46f }
        rect(p, l, horizon, r, b, floor)
        var y = horizon; var row = 0; var h = 12f
        while (y < b) { p.line(floatArrayOf(l, y, r, y), 2, 1.2f, seam); var jx = l + (row * 71 % 130); while (jx < r) { p.line(floatArrayOf(jx, y, jx, minOf(b, y + h)), 2, 1.2f, seam); jx += 130f }; y += h; h *= 1.10f; row++ }
        rect(p, l, horizon - 11f, r, horizon, wood); rect(p, l, horizon - 11f, r, horizon - 8f, woodHi); rect(p, l, horizon - 13f, r, horizon - 11f, OL); rect(p, l, horizon, r, horizon + 1.6f, OL)

        // window
        val w = 46f * k; val hh = 48f * k
        box(p, winX - w - 6, winY - hh - 6, winX + w + 6, winY + hh + 6, wood); box(p, winX - w, winY - hh, winX + w, winY + hh, if (night) 0xFF2B3466.toInt() else 0xFFA9DBF5.toInt(), 1f)
        if (night) { p.circle(winX + 22 * k, winY - 24 * k, 12f * k, 0xFFFFF3C4.toInt()); p.circle(winX + 28 * k, winY - 28 * k, 10f * k, 0xFF2B3466.toInt())
            for ((sx, sy) in listOf(-34 to -34, -14 to -20, -30 to 8, 12 to 14, 34 to 22, -10 to 32)) p.circle(winX + sx * k, winY + sy * k, 1.5f * k, 0xFFFFF7D8.toInt()) }
        else { p.circle(winX + 24 * k, winY - 25 * k, 11f * k, 0xFFFFD873.toInt()); for ((cx, cy, cr) in listOf(Triple(-28f, 18f, 8f), Triple(-18f, 14f, 10.5f), Triple(-7f, 19f, 7.5f))) p.circle(winX + cx * k, winY + cy * k, cr * k, -1) }
        rect(p, winX - 2.6f, winY - hh, winX + 2.6f, winY + hh, wood); rect(p, winX - w, winY - 2.6f, winX + w, winY + 2.6f, wood)
        box(p, winX - w - 13, winY + hh + 5, winX + w + 13, winY + hh + 13, woodHi)
        // light on the floor
        val fy = horizon + 26f; p.poly(floatArrayOf(winX + 10, fy, winX + 96, fy, winX + 130, fy + 46, winX + 30, fy + 46), 4, if (night) 0x189FB4FF else 0x30FFF4C8)

        // cushion
        val cy = bedY * .389f
        p.oval(bedX, cy + 9f, 74f, 24f, 0x223A1E10); p.oval(bedX, cy + 3f, 71f, 25f, OL); p.oval(bedX, cy + 3f, 68.6f, 22.8f, 0xFFDE7288.toInt()); p.oval(bedX, cy - 1.6f, 68.6f, 21.6f, 0xFFF79CAE.toInt())
        p.oval(bedX, cy - 2.2f, 55f, 15.4f, 0xFFFBB6C2.toInt()); val n = 40
        for (i in 0 until n step 2) { val a0 = 2 * PI.toFloat() * i / n; val a1 = 2 * PI.toFloat() * (i + 1) / n; p.line(floatArrayOf(bedX + cos(a0) * 61, cy - 2 + sin(a0) * 18.2f, bedX + cos(a1) * 61, cy - 2 + sin(a1) * 18.2f), 2, 1.3f, 0xFFE07F94.toInt()) }

        // plant
        val py = horizon + 9f
        p.oval(plantX, py, 24f, 7f, 0x223A1E10)
        for ((dx, dy) in listOf(-20f to -58f, 20f to -58f, -11f to -76f, 12f to -74f, 0f to -86f)) leaf(p, plantX + dx * .35f * k, py - 28f * k, plantX + dx * 1.35f * k, py + dy * k, 9f * k)
        val pot = floatArrayOf(plantX - 19 * k, py - 32 * k, plantX + 19 * k, py - 32 * k, plantX + 14 * k, py, plantX - 14 * k, py)
        p.line(pot + floatArrayOf(pot[0], pot[1]), 5, 4.4f, OL); p.poly(pot, 4, 0xFFD27C56.toInt()); box(p, plantX - 21 * k, py - 38 * k, plantX + 21 * k, py - 30 * k, 0xFFE2906A.toInt())
    }
    private fun leaf(p: Pen, x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val d = kotlin.math.sqrt(dx * dx + dy * dy); val nx = -dy / d; val ny = dx / d; val n = 12
        fun shape(g: Float): FloatArray { val o = FloatArray((n + 1) * 4); for (i in 0..n) { val t = i / n.toFloat(); val k = (sin(PI.toFloat() * Math.pow(t.toDouble(), .8).toFloat()) * w + g); o[i * 2] = x0 + dx * t + nx * k; o[i * 2 + 1] = y0 + dy * t + ny * k; val j = 2 * n + 1 - i; o[j * 2] = x0 + dx * t - nx * k; o[j * 2 + 1] = y0 + dy * t - ny * k }; return o }
        p.poly(shape(2.2f), 2 * n + 2, OL); p.poly(shape(0f), 2 * n + 2, 0xFF86BF5C.toInt()); p.line(floatArrayOf(x0, y0, x0 + dx * .82f, y0 + dy * .82f), 2, 1.5f, 0xFF62993F.toInt())
    }
}
