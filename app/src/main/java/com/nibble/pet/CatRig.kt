package com.nibble.pet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Where shapes go. Android draws them on a Canvas; the preview tool draws them with Java2D. */
interface Pen {
    fun circle(x: Float, y: Float, r: Float, color: Int)
    fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int)
    fun poly(p: FloatArray, n: Int, color: Int)
    fun line(p: FloatArray, n: Int, width: Float, color: Int)
}

class V(@JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float) {
    operator fun plus(o: V) = V(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V) = V(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V(x * k, y * k, z * k)
    fun dot(o: V) = x * o.x + y * o.y + z * o.z
    fun cross(o: V) = V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun len() = sqrt(dot(this))
    fun norm(): V { val l = max(1e-4f, len()); return V(x / l, y / l, z / l) }
}

/** Every number that shapes the cat. Actions write targets; springs carry the live pose toward them. */
class Pose {
    @JvmField val v = FloatArray(N)
    fun copyFrom(o: Pose) { o.v.copyInto(v) }
    fun paw(i: Int, x: Float, y: Float, z: Float) { v[PAWS + i * 3] = x; v[PAWS + i * 3 + 1] = y; v[PAWS + i * 3 + 2] = z }
    companion object {
        const val HIP_X = 0; const val HIP_Z = 1; const val CH_X = 2; const val CH_Z = 3; const val CH_Y = 4
        const val HD_X = 5; const val HD_Y = 6; const val HD_Z = 7; const val YAW = 8; const val PITCH = 9; const val ROLL = 10
        const val EYE = 11; const val HAPPY = 12; const val MOUTH = 13; const val TONGUE = 14; const val EAR = 15
        const val LOOK_X = 16; const val LOOK_Y = 17
        const val TAIL_EL = 18; const val TAIL_CURL = 19; const val TAIL_YAW = 20; const val TAIL_TURN = 21; const val TAIL_WAVE = 22
        const val LIFT = 23; const val HIP_Y = 24; const val EAR_L = 25; const val EAR_R = 26
        const val PUPIL = 27
        const val PAWS = 28 // FL, FR, RL, RR as x, y, z. Keep these last.
        const val N = 40
    }
}

/** Turns a pose into shapes: a skeleton in 3D, seen by a camera that looks a little down. */
class CatRig {
    val pose = Pose()
    var heading = 0f      // 0 faces right, PI/2 faces you
    var x = 0f            // ground position, y grows toward you
    var y = 0f
    var tailPhase = 0f

    private val outline = 0xFF5E2B20.toInt(); private val inner = 0xFFC06F3C.toInt()
    private val fur = 0xFFF2A65A.toInt(); private val furFar = 0xFFDD8E48.toInt(); private val stripe = 0xFFDB8443.toInt()
    private val cream = 0xFFFBEEDB.toInt(); private val creamFar = 0xFFE6C8A8.toInt(); private val pink = 0xFFE9A08E.toInt()

    private val se = sin(0.40f); private val ce = cos(0.40f)
    private var fx = 1f; private var fy = 0f
    private lateinit var pen: Pen

    private fun w(p: V) = V(p.x * fx + p.y * fy, p.x * fy - p.y * fx, p.z)       // cat space to world space
    private fun sx(p: V) = x + p.x
    private fun sy(p: V) = (y + p.y) * se - p.z * ce
    private fun facing(n: V) = n.y * ce + n.z * se

    private class Cap(val a: V, val b: V, val ra: Float, val rb: Float)
    private val quad = FloatArray(8)

    private fun cap(c: Cap, grow: Float, color: Int) {
        val ax = sx(c.a); val ay = sy(c.a); val bx = sx(c.b); val by = sy(c.b); val ra = c.ra + grow; val rb = c.rb + grow
        pen.circle(ax, ay, ra, color); pen.circle(bx, by, rb, color)
        val dx = bx - ax; val dy = by - ay; val d = sqrt(dx * dx + dy * dy)
        if (d <= abs(ra - rb) + .01f) return
        val co = (ra - rb) / d; val si = sqrt(max(0f, 1 - co * co)); val ux = dx / d; val uy = dy / d
        val n1x = ux * co - uy * si; val n1y = uy * co + ux * si; val n2x = ux * co + uy * si; val n2y = uy * co - ux * si
        quad[0] = ax + n1x * ra; quad[1] = ay + n1y * ra; quad[2] = bx + n1x * rb; quad[3] = by + n1y * rb
        quad[4] = bx + n2x * rb; quad[5] = by + n2y * rb; quad[6] = ax + n2x * ra; quad[7] = ay + n2y * ra
        pen.poly(quad, 4, color)
    }

    private class Part(val depth: Float, val caps: List<Cap>, val draw: () -> Unit)

    private fun rot(v: V, axis: V, a: Float): V {
        val c = cos(a); val s = sin(a); return v * c + axis.cross(v) * s + axis * (axis.dot(v) * (1 - c))
    }

    /** Mouth position on the ground plane, so props line up with the face. */
    var mouthX = 0f; var mouthY = 0f

    fun draw(p: Pen) {
        pen = p; val v = pose.v
        fx = cos(heading); fy = sin(heading)
        val lift = v[Pose.LIFT]
        val hip = V(v[Pose.HIP_X], v[Pose.HIP_Y], v[Pose.HIP_Z] + lift); val chest = V(v[Pose.CH_X], v[Pose.CH_Y], v[Pose.CH_Z] + lift)
        val headC = chest + V(v[Pose.HD_X], v[Pose.HD_Y], v[Pose.HD_Z])

        // soft shadow, tighter while in the air
        val k = 1f / (1f + lift * .025f)
        val s0 = w((hip + headC) * .5f); val s1 = w(headC - hip)
        for (i in 0..3) pen.oval(x + s0.x, (y + s0.y) * se, (abs(s1.x) * .5f + 21f - i * 4f) * k, (abs(s1.y) * se * .5f + 10f - i * 1.6f) * k, (0x14 shl 24) or 0x3A1E10)

        val parts = ArrayList<Part>()
        val axis = (chest - hip).norm(); val side = V(0f, 1f, 0f)
        val up = side.cross(axis).norm() * -1f

        val hfw = w(V(cos(v[Pose.YAW]), sin(v[Pose.YAW]), 0f))

        // body
        val H = w(hip); val C = w(chest); val M = w((hip + chest) * .5f)
        val rh = 12.6f; val rc = 11.4f
        val headW = w(headC); val neck = Cap(w(chest + up * 1.5f + axis * 2f), headW + (C - headW) * .22f, 10.6f, 10.2f)
        val belly = w((hip + chest) * .5f - up * .8f)
        val bodyCaps = listOf(Cap(H, belly, rh, 12.2f), Cap(belly, C, 12.2f, rc), neck)
        parts.add(Part((H.y + C.y) / 2, bodyCaps) {
            bodyCaps.forEach { cap(it, 0f, fur) }
            // cream bib under the chin
            val b1 = w(chest - up * 3.6f + axis * 3.6f)
            if (facing(w(axis)) > -.1f) { cap(Cap(b1, neck.b + (C - neck.b) * .35f + hfw * 3f, 7f, 5.5f), 0f, cream) }
            for (i in 0..3) band(hip, chest, rh, rc, axis, side, up, .02f + i * .23f, 1.7f, .95f - (i % 2) * .25f, stripe)
        })

        // legs
        for (i in 0..3) {
            val front = i < 2; val s = if (i % 2 == 0) 1f else -1f; val o = Pose.PAWS + i * 3
            val paw = V(v[o], v[o + 1], max(2.6f, v[o + 2] + 2.6f) + lift)
            val root = if (front) chest + V(1f, 5f * s, -2f) else hip + V(1f, 5.5f * s, -1f)
            // a hind foot ends in a raised heel when the cat stands and lies flat when it sits
            val tall = ((v[Pose.HIP_Z] + lift - 14f) / 11f).coerceIn(0f, 1f)
            val end = if (front) paw else paw + V(-6.5f + 1.5f * tall, 0f, .6f + 7.4f * tall)
            val d = end - root; val l1 = if (front) 12f else 11.5f; val l2 = if (front) 12.5f else 11f
            val dist = min(d.len(), l1 + l2 - .1f); val dir = d.norm()
            val bend = sqrt(max(0f, l1 * l1 - (dist / 2) * (dist / 2)))
            val pole = V(if (front) -1f else 1f, .2f * s, 0f); val perp = (pole - dir * pole.dot(dir)).norm()
            val knee = root + dir * (d.len() / 2) + perp * bend
            val far = facing(w(V(0f, s, 0f))) < -.35f
            val toe = paw + V(2.8f, 0f, 0f)
            val r0 = if (front) 7f else 9.6f; val r1 = if (front) 4.5f else 6.2f; val r2 = if (front) 3.8f else 3.7f
            val A = w(root); val K = w(knee); val E = w(end); val P = w(paw); val T = w(toe)
            val caps = listOf(Cap(A, K, r0, r1), Cap(K, E, r1, r2), Cap(E, P, r2, 3.8f), Cap(P, T, 4.1f, 3.7f))
            val col = if (far) furFar else fur
            parts.add(Part(A.y + (if (far) -4f else 3f) + (P.y - A.y) * .3f + (if (front && facing(hfw) > .1f) max(0f, v[o + 2] - 17f) * 2f else 0f), caps) {
                // one soft line where the near limb leaves the body, none at the shoulder
                val reach = front && v[o + 2] > 5f
                (if (reach) caps else caps.drop(1)).forEach { cap(it, .9f, inner) }
                if (!front) cap(caps[0], .9f, inner)
                cap(Cap(A, A, r0 + 1.1f, r0 + 1.1f), 0f, col); caps.forEach { cap(it, 0f, col) }
                val m1 = E + (K - E) * .45f; cap(Cap(m1, m1, r2 + .3f, r2 + .3f), 0f, if (far) inner else stripe); val m2 = E + (K - E) * .2f; cap(Cap(m2, P, r2 + .2f, 3.9f), 0f, col)
                cap(caps[3], 0f, if (far) creamFar else cream)
            })
        }

        // tail: a chain that bends in two planes, with a travelling wave
        val n = 12; val seg = 4.3f
        val pts = ArrayList<V>(); var q = hip + axis * -9f + up * 4f; pts.add(q)
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val el = v[Pose.TAIL_EL] + v[Pose.TAIL_CURL] * t + sin(tailPhase - t * 3f) * v[Pose.TAIL_WAVE] * t * .7f
            val yw = PI.toFloat() + v[Pose.TAIL_YAW] + v[Pose.TAIL_TURN] * t + sin(tailPhase * .83f - t * 2.4f) * v[Pose.TAIL_WAVE] * t
            q += V(cos(el) * cos(yw), cos(el) * sin(yw), sin(el)) * seg
            q = V(q.x, q.y, max(4f + lift, q.z)); pts.add(q)
        }
        val tw = pts.map { w(it) }
        fun tr(i: Int) = 4.6f - 1.7f * i / n
        val tailCaps = (0 until n).map { Cap(tw[it], tw[it + 1], tr(it), tr(it + 1)) }
        parts.add(Part(tw[n / 2].y + (if (tw[n / 2].y > M.y) 6f else -6f), tailCaps) {
            tailCaps.forEach { cap(it, .9f, inner) }
            tailCaps.forEachIndexed { i, c -> cap(c, 0f, if (i >= n - 3) cream else fur) }
            for (i in 1 until n - 3 step 2) {
                val dx = sx(tw[i + 1]) - sx(tw[i - 1]); val dy = sy(tw[i + 1]) - sy(tw[i - 1]); val d = max(.01f, sqrt(dx * dx + dy * dy)); val h = tr(i) - 1.3f
                val cx = sx(tw[i]); val cy = sy(tw[i]); pen.line(floatArrayOf(cx - dy / d * h, cy + dx / d * h, cx + dy / d * h, cy - dx / d * h), 2, 2f, stripe)
            }
            val root = w(hip + axis * -7f + up * 1f); cap(Cap(root, tw[1], 6.2f, 4.5f), 0f, fur)
        })

        // head
        var f = V(cos(v[Pose.PITCH]) * cos(v[Pose.YAW]), cos(v[Pose.PITCH]) * sin(v[Pose.YAW]), sin(v[Pose.PITCH]))
        var l = V(-sin(v[Pose.YAW]), cos(v[Pose.YAW]), 0f)
        l = rot(l, f, v[Pose.ROLL]); val u = f.cross(l)
        hf = w(f); hl = w(l); hu = w(u); hc = w(headC)
        val R = 13.6f
        val m = hc + hf * (R + 1f) - hu * 6f; mouthX = m.x; mouthY = m.y
        val skull = listOf(Cap(hc + hl * 2.8f, hc - hl * 2.8f, R - .5f, R - .5f), Cap(hc + hl * 5f - hu * 3.6f, hc - hl * 5f - hu * 3.6f, 10f, 10f))
        val snout = Cap(hc + hf * 9.4f - hu * 4.4f, hc + hf * 9f - hu * 5.4f, 6.6f, 6.2f)
        val ears = listOf(1f, -1f).map { s ->
            val flat = (v[Pose.EAR] + v[if (s > 0) Pose.EAR_L else Pose.EAR_R]).coerceIn(0f, 1.2f)
            val base = hc + hu * (8.6f - flat * 1.5f) + hl * (8.2f * s)
            val dir = (hu * (1f - flat * .85f) + hl * (s * (.28f + flat * .9f)) - hf * (flat * .45f)).norm()
            Triple(Cap(base, base + dir * 14.2f, 6.2f, .9f), dir, s)
        }
        parts.add(Part(hc.y + 11f, skull + snout + ears.map { it.first }) {
            for ((c, dir, s) in ears) {
                cap(c, .9f, inner); cap(c, 0f, fur)
                if (facing(hf) > -.05f) {
                    val o = c.a + hf * 3.8f; val lat = (hl - dir * hl.dot(dir)).norm()
                    tri(o + lat * 3.6f + dir * 1f, o - lat * 3.6f + dir * 1f, c.a + dir * 11f + hf * 1.5f, pink)
                }
            }
            skull.forEach { cap(it, .9f, inner) }
            for ((c, _, _) in ears) cap(Cap(c.a - hu * 2f, c.a - hu * 3f, 5.9f, 5.9f), 0f, fur)
            skull.forEach { cap(it, 0f, fur) }
            if (facing(hf) > -.2f) { cap(snout, .7f, inner); cap(snout, 0f, cream) }
            skull.forEach { cap(it, -1.4f, fur) }
            face(v)
        })

        // one outline around the whole silhouette, then parts from far to near
        parts.forEach { pt -> pt.caps.forEach { cap(it, 1.7f, outline) } }
        parts.sortedBy { it.depth }.forEach { it.draw() }
    }

    private var hc = V(0f, 0f, 0f); private var hf = hc; private var hl = hc; private var hu = hc

    private fun seg(a: V, b: V, width: Float, color: Int) { pen.line(floatArrayOf(sx(a), sy(a), sx(b), sy(b)), 2, width, color) }
    private fun tri(a: V, b: V, c: V, color: Int) {
        val o = (a + b + c) * (1 / 3f); val p = FloatArray(6)
        listOf(a, b, c).forEachIndexed { i, q -> val r = o + (q - o) * .84f; p[i * 2] = sx(r); p[i * 2 + 1] = sy(r) }
        pen.poly(p, 3, color); pen.line(p + floatArrayOf(p[0], p[1]), 4, 2f, color)
    }

    /** A tapered stripe over the back, cut where the body turns away. */
    private fun band(a: V, b: V, ra: Float, rb: Float, ax: V, side: V, up: V, t: Float, width: Float, span: Float, color: Int) {
        val c = a + (b - a) * t; val r = ra + (rb - ra) * t; val n = 14
        val top = ArrayList<Float>(); val bot = ArrayList<Float>()
        for (i in 0..n) {
            val th = -span * 1.25f + 2.5f * span * i / n; val nn = w(up * cos(th) + side * sin(th)); if (facing(nn) < .02f) continue
            val g = width * cos(th / (span * 1.25f) * 1.5f); val o = c + (up * cos(th) + side * sin(th)) * r
            val p1 = w(o + ax * g); val p2 = w(o - ax * g)
            top.add(sx(p1)); top.add(sy(p1)); bot.add(sy(p2)); bot.add(sx(p2))
        }
        if (top.size < 4) return
        val all = (top + bot.reversed()).toFloatArray(); pen.poly(all, all.size / 2, color)
    }

    private val hr = 13.9f
    private fun on(lon: Float, lat: Float): V {
        val nx = cos(lat) * cos(lon); val ny = cos(lat) * sin(lon); val nz = sin(lat)
        var n = hf * nx + hl * ny + hu * nz; val fc = facing(n)
        if (fc < 0f) { val view = V(0f, ce, se); n = (n - view * fc).norm() }        // slide to the visible rim
        val wide = hl * (n.dot(hl) * 2.7f)
        val b = 2.4f * exp(-((lon / .40f) * (lon / .40f) + ((lat + .40f) / .30f) * ((lat + .40f) / .30f)))
        return hc + n * (hr + b) + wide
    }
    private fun seen(lon: Float, lat: Float) = facing(hf * (cos(lat) * cos(lon)) + hl * (cos(lat) * sin(lon)) + hu * sin(lat))
    private fun disc(lon: Float, lat: Float, rx: Float, ry: Float, color: Int, tilt: Float = 0f) {
        if (seen(lon, lat) < -.12f) return
        val n = 22; val p = FloatArray(n * 2); val c = cos(tilt); val s = sin(tilt)
        for (i in 0 until n) {
            val a = 2 * PI.toFloat() * i / n; val ex = cos(a) * rx; val ey = sin(a) * ry
            val q = on(lon + ex * c - ey * s, lat + ex * s + ey * c); p[i * 2] = sx(q); p[i * 2 + 1] = sy(q)
        }
        pen.poly(p, n, color)
    }
    private fun stroke(pts: FloatArray, width: Float, color: Int) {
        val out = ArrayList<Float>()
        for (i in 0 until pts.size / 2) { if (seen(pts[i * 2], pts[i * 2 + 1]) < 0f) continue; val q = on(pts[i * 2], pts[i * 2 + 1]); out.add(sx(q)); out.add(sy(q)) }
        if (out.size >= 4) pen.line(out.toFloatArray(), out.size / 2, width, color)
    }

    /** An eye with a real upper lid: the lid lowers over it, the shape under it stays the same. */
    private fun eye(lon: Float, lat: Float, rx: Float, ry: Float, lid: Float, color: Int) {
        if (seen(lon, lat) < -.1f) return
        val n = 26; val p = FloatArray(n * 2); val tilt = if (lon > 0) .05f else -.05f
        for (i in 0 until n) { val a = 2 * PI.toFloat() * i / n; val ex = cos(a) * rx; val ey = min(sin(a) * ry, lid - .3f * ry * cos(a) * cos(a) * (1 - lid / ry).coerceIn(0f, 1f)); val q = on(lon + ex, lat + ey + ex * tilt); p[i * 2] = sx(q); p[i * 2 + 1] = sy(q) }
        pen.poly(p, n, color)
    }

    private fun face(v: FloatArray) {
        disc(0f, .98f, .06f, .26f, stripe); disc(.27f, .93f, .055f, .2f, stripe, -.15f); disc(-.27f, .93f, .055f, .2f, stripe, .15f)
        for (s in floatArrayOf(1f, -1f)) { disc(1.5f * s, .0f, .22f, .045f, stripe, .14f * s); disc(1.5f * s, -.26f, .2f, .045f, stripe) }
        for (i in 0..2) disc(PI.toFloat(), .7f - i * .42f, .36f - i * .05f, .06f, stripe)
        disc(0f, -.05f, .11f, .2f, cream)
        disc(.22f, -.40f, .30f, .23f, cream); disc(-.22f, -.40f, .30f, .23f, cream); disc(0f, -.60f, .34f, .2f, cream)

        val line = 0xFF55302A.toInt(); val open = min(v[Pose.EYE] * (1 - v[Pose.HAPPY].coerceIn(0f, 1f)), 1f).coerceAtLeast(0f)
        for (s in floatArrayOf(1f, -1f)) {
            val lon = .50f * s; val lat = .08f; val ry = .235f
            if (open < .14f) { val pts = FloatArray(14); for (i in 0..6) { val k = i / 3f - 1f; pts[i * 2] = lon + k * .19f; pts[i * 2 + 1] = lat - .05f - .045f * (1 - k * k) + k * s * .03f }; stroke(pts, 1.25f, line); continue }
            val lid = -ry + 2 * ry * open
            eye(lon, lat, .24f, ry + .03f, lid + .03f, line)
            eye(lon, lat, .205f, ry, lid, 0xFFB9BE5C.toInt())
            val px = lon + v[Pose.LOOK_X] * .05f; val wide = .09f + .055f * v[Pose.PUPIL].coerceIn(0f, 1f)
            eye(px, lat + v[Pose.LOOK_Y] * .03f, wide, ry * .86f, lid, 0xFF251A18.toInt())
            if (seen(lon, lat) > .35f && open > .6f) { val q = on(px - .05f, lat + .09f); pen.circle(sx(q), sy(q), .85f, 0xE6FFFFFF.toInt()) }
        }

        val mo = v[Pose.MOUTH]; val tg = v[Pose.TONGUE]; val dark = 0xFF8A4A3C.toInt()
        if (mo > .06f) { disc(0f, -.50f - mo * .12f, .08f + mo * .10f, .03f + mo * .2f, 0xFF7A3A33.toInt()); if (mo > .4f) disc(0f, -.56f - mo * .2f, .06f + mo * .06f, .02f + mo * .08f, 0xFFD97F7C.toInt()) }
        if (tg > .08f) disc(0f, -.54f - tg * .1f, .075f, .04f + tg * .12f, 0xFFD97F7C.toInt())
        stroke(floatArrayOf(0f, -.33f, 0f, -.45f), .9f, dark); stroke(floatArrayOf(-.17f, -.50f, -.08f, -.51f, 0f, -.45f, .08f, -.51f, .17f, -.50f), .9f, dark)
        disc(0f, -.26f, .085f, .045f, 0xFFC9766A.toInt()); disc(0f, -.29f, .045f, .045f, 0xFFC9766A.toInt())
        for (s in floatArrayOf(1f, -1f)) for (i in 0..1) {
            val lon = .62f * s; val lat = -.40f - i * .12f; if (seen(lon, lat) < 0f) continue
            val a = on(lon, lat); val b = a + hl * (11.5f * s) + hu * (.8f - i * 3f) - hf * 2f; seg(a, b, .55f, 0x8855302A.toInt())
        }
    }
}
