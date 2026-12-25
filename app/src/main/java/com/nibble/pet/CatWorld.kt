package com.nibble.pet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Act { SIT, STAND, WALK, EAT, DRINK, PLAY, PET, LOAF, STRETCH, YAWN, SLEEP }

/**
 * Nibble's body and mind. Commands set a plan; the cat walks there, acts once and settles.
 * Feet stay planted on the floor until they step. The ball is a physical object: it only moves when
 * a paw, the head or the body touches it, and the cat decides its next move from where the ball went.
 */
class CatWorld(seed: Int = 7) {
    val rig = CatRig()
    private val rnd = Random(seed)
    private val vel = FloatArray(Pose.N)
    private val goal = Pose()
    var act = Act.SIT; private set
    var t = 0f; private set          // seconds inside the current action
    var time = 0f; private set
    private var plan: Act? = null
    private var tx = 0f; private var ty = 0f; private var endHeading: Float? = null
    private var gait = 0f; private var speed = 0f; private var moving = false
    private var nextBlink = 2f; private var nextWhim = 6f; private var earKick = 0f; private var earSide = 0
    private var gazeYaw = 0f; private var gazePitch = 0f; private var nextGaze = 1f; private var flick = 0f

    // the room
    var bowlX = -120f; var bowlY = 14f; var milkX = 120f; var milkY = 14f; var bedX = 0f; var bedY = 0f
    var minX = -170f; var maxX = 170f; var minY = -20f; var maxY = 60f
    var food = 1f; var milk = 1f
    var asleepWanted = false
    /** Mood from the needs: low ears and heavy lids when something runs low. */
    var gloom = 0f
    /** Turn off for scripted renders: no random wandering or looking about. */
    var whims = true
    /** A shorter game, for the widget clip. */
    var brief = false
    var onDone: ((Act) -> Unit)? = null

    // the ball: ground position, height, velocity
    var yarnX = 70f; var yarnY = 26f; var yarnZ = 0f; private set
    private var yvx = 0f; private var yvy = 0f; private var yvz = 0f; var yarnRot = 0f; private set
    private var held = 0f
    /** Times a paw has struck the ball. */
    var hits = 0; private set

    private var lookX = 0f; private var lookY = 0f; private var lookFor = 0f; private var strokeDir = 0f

    private fun snapTo(a: Act, h: Float) { act = a; rig.heading = h; snap() }

    val busy get() = plan != null || act in setOf(Act.WALK, Act.EAT, Act.DRINK, Act.PLAY, Act.STRETCH, Act.PET)

    /** Scripted renders share one blink time. */
    fun blinkSoon() { nextBlink = 1.1f }
    fun place(x: Float, y: Float, heading: Float) { rig.x = x; rig.y = y; rig.heading = heading }
    fun snap() { pose(act, goal); rig.pose.copyFrom(goal); vel.fill(0f); for (i in 0..3) { feet[i].step = -1f; plant(i) }; old.fill(Float.NaN) }
    /** Jump inside an action. Only the widget renderer uses this, to keep clips short. */
    fun seek(at: Float) { t = at }
    fun start(a: Act) { act = a; t = 0f; plan = null; if (a != Act.PLAY) speed = 0f else { stage(STALK); swats = 0; swatAt = -1f; pounces = 0 } }

    // ---- commands ----
    fun feed() { wake(); food = 1f; go(Act.EAT, bowlX + EAT_REACH * cos(TILT), bowlY - EAT_REACH * sin(TILT), PI.toFloat() - TILT) }
    fun drink() { wake(); milk = 1f; go(Act.DRINK, milkX - EAT_REACH * cos(TILT), milkY - EAT_REACH * sin(TILT), TILT) }
    fun play() { wake(); if (act == Act.STRETCH) { plan = Act.PLAY; tx = rig.x; ty = rig.y; endHeading = null } else if (act != Act.PLAY) start(Act.PLAY) else swats = 0 }
    private var petEnd = 3f
    fun pet() { if (act == Act.SLEEP) { wake(); return }; petEnd = max(2.6f, t + 1.4f); if (act == Act.PET) Unit else if (act != Act.WALK || plan == null) { petEnd = 2.6f; start(Act.PET) } }
    fun walkTo(x: Float, y: Float) { wake()
        var px = x; var py = y                                                 // never stop inside a bowl
        for ((bx, by) in listOf(bowlX to bowlY, milkX to milkY)) { val d = hypot(px - bx, py - by); if (d < 48f) { val a = if (d < 1f) -1.57f else atan2(py - by, px - bx); px = bx + cos(a) * 48f; py = by + sin(a) * 48f; if (px < minX || px > maxX || py > maxY) { px = bx - 48f * (if (bx > 0) 1 else -1); py = by } } }
        go(Act.SIT, px, py, null) }
    fun sleep() { asleepWanted = true; go(Act.SLEEP, bedX, bedY, .55f) }
    fun wake() { asleepWanted = false; if (act == Act.SLEEP) start(Act.STRETCH) }
    /** Hold the ball: it follows the finger. Nibble gets up and goes for it. */
    fun holdYarn(x: Float, y: Float) {
        yarnRot += (x - yarnX) / BALL; yarnX = x.coerceIn(minX, maxX); yarnY = y.coerceIn(minY, maxY); yvx = 0f; yvy = 0f; yarnZ = 0f; yvz = 0f; held = .25f
        lookAt(yarnX, yarnY, .4f); if (act == Act.SIT || act == Act.LOAF) start(Act.PLAY)
    }
    fun throwYarn(vx: Float, vy: Float) { held = 0f; yvx = vx; yvy = vy; yvz = hypot(vx, vy) * .3f }
    fun lookAt(x: Float, y: Float, secs: Float = 2f) { lookX = x; lookY = y; lookFor = secs }
    fun strokeAt(dx: Float) { strokeDir += (dx.coerceIn(-1f, 1f) - strokeDir) * .2f }

    private fun go(a: Act, x: Float, y: Float, h: Float?) {
        if (act == a && a != Act.SIT) { t = min(t, .8f); return }
        plan = a; tx = x.coerceIn(minX, maxX); ty = y.coerceIn(minY, maxY); endHeading = h
        if (act != Act.STRETCH) { act = Act.WALK; t = 0f }
    }

    // ---- time ----
    fun step(dt0: Float) {
        var left = min(dt0, .1f)
        while (left > 1e-4f) { val dt = min(left, 1f / 120f); tick(dt); left -= dt }
    }

    private var turnLeft = 0f; private var turnRate = 0f
    private fun turn(to: Float, rate: Float, dt: Float) {
        val pi = PI.toFloat(); val tau = 2 * pi
        var d = (to - rig.heading) % tau; if (d > pi) d -= tau; if (d < -pi) d += tau
        // a big turn goes round by the front, so the face passes the viewer
        if (abs(d) > 2.2f && act == Act.WALK) {
            val s = if (d > 0) -1f else 1f                                    // s points the long way round
            val toFront = (((pi / 2 - rig.heading) * s) % tau + tau) % tau
            val long = tau - abs(d)
            // only when the front lies that way, and not so near that the choice would flip back
            if (toFront in .9f..long && long - toFront < 2.2f) d += s * tau
        }
        // legs turn a body, so the turn has a top speed
        val r = (d * rate).coerceIn(-5.5f, 5.5f); turnRate += (r - turnRate) * (1 - exp(-14f * dt))
        rig.heading += turnRate * dt; turnLeft = abs(d)
    }

    /** Walks or runs toward a point. Returns the distance left. */
    private fun drive(x: Float, y: Float, top: Float, dt: Float): Float {
        val dx = x - rig.x; val dy = y - rig.y; val dist = hypot(dx, dy)
        turn(atan2(dy, dx), 8f, dt); moving = true
        val want = min(top, 22f + dist * 2.4f) * max(0f, cos(min(1.57f, turnLeft)))
        speed += (want - speed) * (1 - exp((if (want > speed) -5f else -8f) * dt))
        // round the bowls, not through them
        var mx = dx / max(dist, .1f); var my = dy / max(dist, .1f)
        for ((bx, by, own) in arrayOf(Triple(bowlX, bowlY, plan == Act.EAT), Triple(milkX, milkY, plan == Act.DRINK))) {
            val ox = rig.x - bx; val oy = rig.y - by; val d = hypot(ox, oy); if (own || d > 46f || ox * mx + oy * my > 0) continue
            val k = (46f - d) / 20f; mx += ox / max(d, 1f) * k; my += oy / max(d, 1f) * k
        }
        val l = max(.1f, hypot(mx, my)); val m = min(dist, speed * dt)
        rig.x = (rig.x + mx / l * m).coerceIn(minX - 12f, maxX + 12f); rig.y = (rig.y + my / l * m).coerceIn(minY - 12f, maxY + 12f)
        gait += m / stride()
        if (speed < 8f) gait += dt * min(1.6f, turnLeft * 2f)
        return dist
    }
    private fun stride() = 30f + speed * .2f

    private fun finish() { val d = act; if (plan != null) { act = Act.WALK; t = 0f } else start(if (asleepWanted) Act.SLEEP else Act.SIT); if (d == Act.PLAY) lookAt(yarnX, yarnY, 2.5f); onDone?.invoke(d) }

    private fun tick(dt: Float) {
        time += dt; t += dt; moving = false; turnLeft = 0f
        when (act) {
            Act.WALK -> { val far = hypot(tx - rig.x, ty - rig.y); if (far > 3f) drive(tx, ty, if (far > 130f) 150f else 74f, dt) else {

                speed *= exp(-14f * dt); val h = endHeading
                if (h != null) turn(h, 9f, dt)
                if (h == null || turnLeft < .12f) start(plan ?: Act.SIT)
            } }
            Act.PLAY -> playing(dt)
            Act.SIT -> {
                turn(if (lookFor > 0) 1.57f - ((lookX - rig.x) / 160f).coerceIn(-1f, 1f) * .75f else .95f, if (lookFor > 0) 2.5f else 1f, dt)
                if (whims && plan == null && time > nextWhim) {
                    nextWhim = time + 8f + rnd.nextFloat() * 9f
                    when (rnd.nextInt(6)) { 0, 1 -> start(Act.LOAF); 2 -> start(Act.YAWN); 3 -> start(Act.STRETCH); 4 -> walkTo(rig.x + (rnd.nextFloat() - .5f) * 160f, minY + rnd.nextFloat() * (maxY - minY)); else -> if (hypot(yarnX - rig.x, yarnY - rig.y) < 90f) start(Act.PLAY) }
                }
            }
            Act.SLEEP -> turn(.55f, 3f, dt)
            Act.PET -> turn(1.2f, 3f, dt)
            else -> {}
        }
        if (turnLeft == 0f) turnRate = 0f
        val len = length(act); if (len > 0 && t > len) finish()
        lookFor = max(0f, lookFor - dt); held = max(0f, held - dt); strokeDir *= exp(-2.5f * dt)
        if (act == Act.EAT && down(t) > .9f) food = max(.12f, food - dt * .27f)
        if (act == Act.DRINK && down(t) > .9f) milk = max(.15f, milk - dt * .26f)
        // eyes move first and fast, then hold still
        if (whims && time > nextGaze) { nextGaze = time + 1.2f + rnd.nextFloat() * 3.2f; gazeYaw = (rnd.nextFloat() - .5f) * 1.3f; gazePitch = (rnd.nextFloat() - .6f) * .35f }
        flick *= exp(-2.2f * dt); if (rnd.nextFloat() < dt * .22f) flick = 1f

        pose(act, goal)
        val g = goal.v; val p = rig.pose.v
        // the head leads a turn and the chest follows it
        val lead = (turnRate * .16f).coerceIn(-.55f, .55f); if (act != Act.PLAY) g[Pose.YAW] -= lead; g[Pose.CH_Y] -= lead * 4f
        if (time > nextBlink) { if (time > nextBlink + .15f) nextBlink = time + 2.2f + rnd.nextFloat() * 4.5f else g[Pose.EYE] = min(g[Pose.EYE], 0f) }
        if (rnd.nextFloat() < dt * .16f) { earKick = 1f; earSide = rnd.nextInt(2) }
        earKick *= exp(-9f * dt); g[if (earSide == 0) Pose.EAR_L else Pose.EAR_R] += earKick * .35f
        for (i in 0 until Pose.PAWS) {
            val w = when (i) {
                Pose.EYE, Pose.MOUTH, Pose.TONGUE -> 38f
                Pose.TAIL_EL, Pose.TAIL_CURL, Pose.TAIL_YAW, Pose.TAIL_TURN -> 5.5f
                Pose.LIFT -> 60f
                Pose.EAR, Pose.EAR_L, Pose.EAR_R -> 22f
                Pose.YAW, Pose.PITCH -> if (act == Act.PLAY) 20f else 13f
                else -> if (act == Act.PLAY) 17f else if (act == Act.WALK) 14f else if (act == Act.EAT || act == Act.DRINK) 11f else 8.5f
            }
            val z = if (i in Pose.TAIL_EL..Pose.TAIL_TURN) .6f else .9f
            vel[i] += (w * w * (g[i] - p[i]) - 2 * z * w * vel[i]) * dt; p[i] += vel[i] * dt
        }
        walkFeet(dt)
        rig.tailPhase += dt * when (act) { Act.SLEEP -> .9f; Act.PLAY -> 5f; Act.WALK -> 4f; else -> 1.6f }
        ball(dt)
    }

    // ---- feet ----
    private class Foot { var x = 0f; var y = 0f; var step = -1f; var dur = .16f; var sx = 0f; var sy = 0f; var sz = 0f; var was = false }
    private val feet = Array(4) { Foot() }
    private fun toWorldX(px: Float, py: Float) = rig.x + px * cos(rig.heading) + py * sin(rig.heading)
    private fun toWorldY(px: Float, py: Float) = rig.y + px * sin(rig.heading) - py * cos(rig.heading)
    private fun toLocalX(x: Float, y: Float) = (x - rig.x) * cos(rig.heading) + (y - rig.y) * sin(rig.heading)
    private fun toLocalY(x: Float, y: Float) = (x - rig.x) * sin(rig.heading) - (y - rig.y) * cos(rig.heading)
    private fun plant(i: Int) { val o = Pose.PAWS + i * 3; val v = rig.pose.v; feet[i].x = toWorldX(v[o], v[o + 1]); feet[i].y = toWorldY(v[o], v[o + 1]) }

    /** A foot on the floor keeps its place in the room while the body moves over it, then steps. */
    private fun walkFeet(dt: Float) {
        val g = goal.v; val p = rig.pose.v; val run = runK(); val duty = .62f - run * .2f; val roll = moving && speed > 5f || moving && turnLeft > .1f
        for (i in 0..3) {
            val o = Pose.PAWS + i * 3; val f = feet[i]
            if (g[o + 2] > 1f || p[Pose.LIFT] > 2f || g[Pose.LIFT] > 2f) {          // in the air: follow the pose
                val w = if (act == Act.PLAY) (if (swatAt >= 0 && i == swatPaw) 52f else 30f) else 15f
                for (k in 0..2) { vel[o + k] += (w * w * (g[o + k] - p[o + k]) - 1.8f * w * vel[o + k]) * dt; p[o + k] += vel[o + k] * dt }
                p[o + 2] = max(0f, p[o + 2]); reach(i); f.step = -1f; f.was = true; plant(i); continue
            }
            var hx = toWorldX(g[o], g[o + 1]); var hy = toWorldY(g[o], g[o + 1])
            if (roll) { val l = min(17f, stride() * duty / 2) * min(1f, speed / 30f); hx += cos(rig.heading) * l; hy += sin(rig.heading) * l }
            val e = hypot(hx - f.x, hy - f.y)
            if (f.step < 0) {
                val off = if (run > .5f) RUN[i] else WALK[i]; val ph = ((gait + off) % 1f + 1f) % 1f
                val others = feet.count { it.step >= 0 }; val mate = feet[i xor 1].step >= 0
                val go = f.was || if (roll) ph > duty && e > 3f || e > 34f else e > 3.5f && others < 2 && !mate || e > 24f
                if (go) { f.step = 0f; f.sx = f.x; f.sy = f.y; f.sz = p[o + 2]; f.dur = if (f.was) .1f else if (roll) ((1 - duty) * stride() / max(speed, 20f)).coerceIn(.1f, .32f) else .2f; f.was = false }
            }
            var z = 0f
            if (f.step >= 0) {
                f.step += dt / f.dur; val u = min(1f, f.step); val k = u * u * (3 - 2 * u)
                f.x = f.sx + (hx - f.sx) * k; f.y = f.sy + (hy - f.sy) * k; z = f.sz * (1 - k) + sin(u * PI.toFloat()) * min(7f, 1.5f + e * .3f + run * 3f); if (u >= 1f) f.step = -1f
            }
            p[o] = toLocalX(f.x, f.y); p[o + 1] = toLocalY(f.x, f.y); p[o + 2] = z; vel[o] = 0f; vel[o + 1] = 0f; vel[o + 2] = 0f
        }
    }
    /** A leg has one length: a paw goes no further than it allows. */
    private fun reach(i: Int) {
        val v = rig.pose.v; val o = Pose.PAWS + i * 3; val s = if (i % 2 == 0) 1f else -1f; val front = i < 2
        val x = if (front) v[Pose.CH_X] + 1f else v[Pose.HIP_X] + 1f; val y = (if (front) v[Pose.CH_Y] + 5f * s else v[Pose.HIP_Y] + 5.5f * s); val z = (if (front) v[Pose.CH_Z] - 2f else v[Pose.HIP_Z] - 1f) - 2.6f
        val dx = v[o] - x; val dy = v[o + 1] - y; val dz = v[o + 2] - z; val d = sqrt(dx * dx + dy * dy + dz * dz); if (d <= 25.5f) return
        val k = 25.5f / d; v[o] = x + dx * k; v[o + 1] = y + dy * k; v[o + 2] = max(0f, z + dz * k)
    }
    private fun runK() = ((speed - 85f) / 45f).coerceIn(0f, 1f)

    // ---- play ----
    private var phase = 0; private var pt = 0f; private var swats = 0; private var swatPaw = 0; private var swatAt = -1f; private var gap = .2f; private var pounces = 0; private var power = 1f; private var wait = .75f
    private var fromX = 0f; private var fromY = 0f; private var landX = 0f; private var landY = 0f
    private fun stage(p: Int) { phase = p; pt = 0f }

    /** Each frame the cat looks at the real ball and picks: stalk, pounce, trap, swat or chase. */
    private fun playing(dt: Float) {
        pt += dt; val dx = yarnX - rig.x; val dy = yarnY - rig.y; val dist = max(1f, hypot(dx, dy)); val fast = hypot(yvx, yvy)
        val ux = dx / dist; val uy = dy / dist
        fun keep(want: Float) { val m = ((dist - want) * 6f).coerceIn(-50f, 60f) * dt; rig.x += ux * m; rig.y += uy * m; turn(atan2(dy, dx), 7f, dt) }
        if (held <= 0f && swatAt < 0f && (phase == STALK || phase == SWAT) && t > (if (brief) 3.6f else 11f)) { finish(); return }
        when (phase) {
            STALK -> {
                // before the first pounce it stops short and creeps; after that it runs the ball down
                val hot = pounces > 0; val near = if (hot) 38f else 60f; val gapTo = if (hot) 30f else 40f; val calm = if (hot) 200f else 45f
                if (dist > near) drive(yarnX - ux * gapTo, yarnY - uy * gapTo, if (fast > 30f || dist > 120f || hot) 150f else 58f, dt) else { speed *= exp(-10f * dt); turn(atan2(dy, dx), 7f, dt) }
                if (dist <= near + 1f && fast < calm && turnLeft < .3f) { if (hot && swats == 0) swats = 1; stage(if (hot || dist < 41f) SWAT else WIGGLE); wait = .6f + rnd.nextFloat() * .5f }
            }
            WIGGLE -> { speed = 0f; turn(atan2(dy, dx), 7f, dt); if (dist > 78f || fast > 60f) stage(STALK) else if (pt > wait * (if (brief) .7f else 1f)) { stage(POUNCE); pounces++; fromX = rig.x; fromY = rig.y } }
            POUNCE -> {
                landX = yarnX - ux * 29f; landY = yarnY - uy * 29f
                val k = min(1f, pt / .34f); rig.x = fromX + (landX - fromX) * k; rig.y = fromY + (landY - fromY) * k; turnLeft = 0f
                if (k >= 1f) stage(TRAP)
            }
            TRAP -> { keep(29f); if (pt > (if (brief) .5f else .95f)) { stage(SWAT); gap = .32f; swats = 0 } }
            SWAT -> {
                if (swatAt < 0) {
                    keep(34.5f)
                    if (dist > 56f) { if (swats >= 5 && held <= 0f) finish() else stage(STALK) }
                    else if ((swats >= (if (brief) 3 else 6) || t > 8f) && held <= 0f) { if (pt > .8f) finish() }
                    else if (pt > gap && dist < 39f && fast < 55f && turnLeft < .5f) { swatAt = 0f; swats++; power = .35f + rnd.nextFloat() * .9f; val side = toLocalY(yarnX, yarnY); swatPaw = if (abs(side) > 2.5f) (if (side > 0) 0 else 1) else 1 - swatPaw }
                } else {
                    swatAt += dt; turn(atan2(dy, dx), 4f, dt)
                    if (swatAt > .42f) { swatAt = -1f; pt = 0f; gap = .12f + rnd.nextFloat() * .4f }
                }
            }
        }
    }

    // ---- the ball ----
    /** True while something is touching the ball. */
    var touched = false; private set
    private val old = FloatArray(24) { Float.NaN }
    /** Rolls the ball and lets every part of the cat push it. Nothing else moves it. */
    private fun ball(dt: Float) {
        touched = false; val fr = exp(-(if (yarnZ > .1f) .3f else 1.5f) * dt); yvx *= fr; yvy *= fr
        if (yarnZ <= .1f) { val v = hypot(yvx, yvy); val k = if (v > .01f) max(0f, v - 14f * dt) / v else 0f; yvx *= k; yvy *= k }
        yvz -= 520f * dt; yarnZ += yvz * dt; if (yarnZ < 0f) { yarnZ = 0f; yvz = if (yvz < -45f) -yvz * .42f else 0f }
        yarnX += yvx * dt; yarnY += yvy * dt; yarnRot += (yvx + yvy * .25f) * dt / BALL
        if (yarnX < minX || yarnX > maxX) { touched = true; yvx = -yvx * .55f; yarnX = yarnX.coerceIn(minX, maxX) }
        if (yarnY < minY || yarnY > maxY) { touched = true; yvy = -yvy * .55f; yarnY = yarnY.coerceIn(minY, maxY) }
        for (b in 0..1) { val bx = if (b == 0) bowlX else milkX; val by = if (b == 0) bowlY else milkY; bump(bx, by, BALL, 20f, 0f, 0f, .5f) }

        val v = rig.pose.v; val lift = v[Pose.LIFT]
        for (i in 0 until 8) {
            val lx: Float; val ly: Float; val lz: Float; val r: Float
            if (i < 4) { val o = Pose.PAWS + i * 3; lx = v[o] + 2f; ly = v[o + 1]; lz = v[o + 2] + 3f + lift; r = 5f }
            else if (i == 4) { lx = v[Pose.CH_X] + v[Pose.HD_X] + 4f; ly = v[Pose.CH_Y] + v[Pose.HD_Y]; lz = v[Pose.CH_Z] + v[Pose.HD_Z] + lift; r = 14f }
            else { val k = (i - 5) / 2f; lx = v[Pose.HIP_X] + (v[Pose.CH_X] - v[Pose.HIP_X]) * k; ly = 0f; lz = v[Pose.HIP_Z] + (v[Pose.CH_Z] - v[Pose.HIP_Z]) * k + lift; r = 12f }
            val x = toWorldX(lx, ly); val y = toWorldY(lx, ly); val o = i * 3
            val vx = if (old[o].isNaN()) 0f else (x - old[o]) / dt; val vy = if (old[o].isNaN()) 0f else (y - old[o + 1]) / dt; old[o] = x; old[o + 1] = y
            if (held > 0f || i == 4 && act == Act.PLAY && phase == TRAP || i < 2 && act == Act.PLAY && phase == SWAT && swats == 0 && pt < .3f) continue   // held, nosed, or being let go
            if (phase == TRAP && act == Act.PLAY && i < 2) {                 // the paw rests on the ball and stops it
                yvx *= exp(-14f * dt); yvy *= exp(-14f * dt); val dx = lx - toLocalX(yarnX, yarnY); val dy = ly - toLocalY(yarnX, yarnY); val dz = lz - yarnZ - BALL; val d = max(.1f, sqrt(dx * dx + dy * dy + dz * dz)); val q = r + BALL - .6f
                if (d < q) { val u = Pose.PAWS + i * 3; v[u] += dx / d * (q - d); v[u + 1] += dy / d * (q - d); v[u + 2] += dz / d * (q - d) }
                continue
            }
            val n = bump(x, y, lz, r, vx, vy, .25f)
            if (n && i < 2 && i == swatPaw && swatAt in .14f..0.34f && act == Act.PLAY) { if (!struck) { struck = true; hits++; yvz = max(yvz, hypot(yvx, yvy) * .22f) } }
        }
        if (swatAt < 0f) struck = false
        val sp = hypot(yvx, yvy); if (sp > 175f) { yvx *= 175f / sp; yvy *= 175f / sp }
    }
    private var struck = false
    private fun bump(x: Float, y: Float, z: Float, r: Float, vx: Float, vy: Float, bounce: Float): Boolean {
        val dz = yarnZ + BALL - z; val reach = r + BALL; if (abs(dz) >= reach) return false
        val flat = sqrt(reach * reach - dz * dz); val dx = yarnX - x; val dy = yarnY - y; val d = max(.01f, hypot(dx, dy)); if (d >= flat) return false
        touched = true; val nx = dx / d; val ny = dy / d; yarnX = x + nx * flat; yarnY = y + ny * flat
        val rv = (yvx - vx) * nx + (yvy - vy) * ny; if (rv < 0) { yvx -= rv * (1 + bounce) * nx; yvy -= rv * (1 + bounce) * ny }
        return true
    }

    private fun length(a: Act) = when (a) {
        Act.EAT, Act.DRINK -> 5.4f; Act.PET -> petEnd; Act.LOAF -> 9f; Act.STRETCH -> 2.8f; Act.YAWN -> 2.3f; else -> 0f
    }
    private fun ease(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3 - 2 * k) }
    private fun hold(a: Float, b: Float, c: Float, d: Float, x: Float) = ease(a, b, x) * (1 - ease(c, d, x))
    /** 1 while the muzzle is in the bowl: a long go, a pause to swallow, a shorter go. */
    private fun down(t: Float) = max(hold(.2f, .65f, 2.3f, 2.65f, t), hold(3.2f, 3.55f, 4.6f, 5.0f, t))

    // ---- poses ----
    private fun stand(p: Pose) { val v = p.v; v.fill(0f)
        v[Pose.HIP_X] = -17f; v[Pose.HIP_Z] = 26f; v[Pose.CH_X] = 13f; v[Pose.CH_Z] = 26.5f
        v[Pose.HD_X] = 15f; v[Pose.HD_Z] = 14f; v[Pose.EYE] = 1f
        v[Pose.TAIL_EL] = .55f; v[Pose.TAIL_CURL] = 1.0f; v[Pose.TAIL_WAVE] = .22f
        p.paw(0, 15f, 5.5f, 0f); p.paw(1, 15f, -5.5f, 0f); p.paw(2, -20f, 6.5f, 0f); p.paw(3, -20f, -6.5f, 0f)
    }
    private fun sit(p: Pose) { stand(p); val v = p.v; val br = sin(time * 2.1f)
        v[Pose.HIP_X] = -9f; v[Pose.HIP_Z] = 13.5f; v[Pose.CH_X] = 5f; v[Pose.CH_Z] = 31f + br * .5f
        v[Pose.HD_X] = 5.5f; v[Pose.HD_Z] = 17f + br * .25f
        p.paw(0, 12f, 4.6f, 0f); p.paw(1, 12f, -4.6f, 0f); p.paw(2, 3f, 10.5f, 0f); p.paw(3, 3f, -10.5f, 0f)
        v[Pose.TAIL_EL] = -.8f; v[Pose.TAIL_CURL] = .85f + flick * .5f; v[Pose.TAIL_YAW] = .75f; v[Pose.TAIL_TURN] = 2.3f; v[Pose.TAIL_WAVE] = .08f
        v[Pose.YAW] = gazeYaw; v[Pose.PITCH] = gazePitch; v[Pose.ROLL] = -gazeYaw * .06f
    }
    /** Turns the head toward a point in the room. */
    private fun aim(v: FloatArray, x: Float, y: Float, z: Float) {
        val lx = toLocalX(x, y) - v[Pose.CH_X] - v[Pose.HD_X]; val ly = toLocalY(x, y); val dz = z - v[Pose.CH_Z] - v[Pose.HD_Z]
        v[Pose.YAW] = atan2(ly, max(6f, lx)).coerceIn(-1.1f, 1.1f); v[Pose.PITCH] = atan2(dz, max(10f, hypot(lx, ly))).coerceIn(-.95f, .4f)
        v[Pose.LOOK_X] = (v[Pose.YAW] * .8f).coerceIn(-1f, 1f); v[Pose.LOOK_Y] = (v[Pose.PITCH] * .8f).coerceIn(-1f, 1f)
    }
    private fun stride(v: FloatArray) {                                    // the body rides on the gait
        val b = gait * 2 * PI.toFloat(); val run = runK(); val k = min(1f, speed / 40f); val low = sin(b * 2 + .8f) * .9f * (1 - run) * k; val gal = sin(b) * 3.6f * run
        v[Pose.CH_Z] += low + gal; v[Pose.HIP_Z] += -low - gal; v[Pose.HD_Z] -= low * .8f + gal * .7f + run * 4f; v[Pose.HD_X] += run * 3f
        v[Pose.HIP_Y] = sin(b) * 1.5f * (1 - run) * k; v[Pose.CH_Y] = -sin(b) * 1f * (1 - run) * k; v[Pose.TAIL_EL] -= run * .4f
    }

    private fun pose(a: Act, p: Pose) {
        val v = p.v
        when (a) {
            Act.STAND -> stand(p)
            Act.SIT -> { sit(p)
                if (lookFor > 0) aim(v, lookX, lookY + 40f, 12f)
                v[Pose.EAR] += gloom * .5f; v[Pose.PITCH] -= gloom * .25f; v[Pose.EYE] *= 1 - gloom * .35f; v[Pose.HD_Z] -= gloom * 3f
            }
            Act.WALK -> { stand(p); stride(v); v[Pose.PITCH] = -.06f }
            Act.EAT, Act.DRINK -> { stand(p); val b = down(t); val drink = a == Act.DRINK
                v[Pose.CH_Z] = 25f - 7.5f * b; v[Pose.CH_X] = 13f; v[Pose.HIP_Z] = 25.5f; v[Pose.HD_X] = 16f + 2.5f * b; v[Pose.HD_Z] = 11f - 1.6f * b; v[Pose.PITCH] = -.2f - .26f * b
                p.paw(0, 12f, 7f, 0f); p.paw(1, 12f, -7f, 0f); v[Pose.TAIL_EL] = .1f; v[Pose.TAIL_CURL] = .5f; v[Pose.EAR] = .12f * b
                v[Pose.EYE] = 1f - b
                if (b > .7f) { if (drink) { val lap = sin(t * 22f); v[Pose.TONGUE] = .5f + .5f * lap; v[Pose.HD_Z] += lap * .35f } else { v[Pose.HD_Z] += sin(t * 10f) * .8f; v[Pose.HD_X] += sin(t * 5f) * .7f; v[Pose.MOUTH] = .12f + .14f * sin(t * 20f) } }
                else if (!drink && t in 2.4f..3.3f) v[Pose.MOUTH] = max(0f, sin(t * 17f)) * .22f
                v[Pose.TONGUE] = max(v[Pose.TONGUE], hold(5.0f, 5.08f, 5.16f, 5.25f, t))
            }
            Act.PLAY -> playPose(p)
            Act.PET -> { sit(p); val b = hold(0f, .5f, petEnd - .6f, petEnd, t); val sway = sin(t * 2.4f)
                // eyes close slowly, the head pushes up and into the hand
                v[Pose.EYE] = .9f - .9f * b; v[Pose.HD_Z] += 2f * b; v[Pose.PITCH] = .22f * b; v[Pose.YAW] = (sway * .16f - strokeDir * .3f) * b; v[Pose.ROLL] = (sway * .12f + strokeDir * .22f) * b
                v[Pose.EAR] = .22f * b; v[Pose.CH_Y] = sway * 1.2f * b; v[Pose.TAIL_CURL] += .25f * sway * b
            }
            Act.LOAF -> { val b = hold(0f, .8f, 8.2f, 9f, t); sit(p); val br = sin(time * 1.9f)
                fun mix(i: Int, x: Float) { v[i] += (x - v[i]) * b }
                mix(Pose.HIP_X, -13f); mix(Pose.HIP_Z, 12.5f + br * .5f); mix(Pose.CH_X, 10f); mix(Pose.CH_Z, 14f + br * .4f); mix(Pose.HD_X, 8f); mix(Pose.HD_Z, 15f); mix(Pose.EYE, .86f)
                p.paw(0, 12f + 10f * b, 4.6f + 1f * b, 0f); p.paw(1, 12f + 8f * b, -4.6f, 0f); p.paw(2, 3f - 5f * b, 10.5f + 1f * b, 0f); p.paw(3, 3f - 5f * b, -10.5f - 1f * b, 0f)
                if (lookFor > 0) aim(v, lookX, lookY, 10f)
            }
            Act.STRETCH -> { stand(p); val b = hold(.05f, .9f, 1.8f, 2.4f, t)
                v[Pose.CH_Z] = 26.5f - 13f * b; v[Pose.CH_X] = 13f - 1f * b; v[Pose.HIP_Z] = 26f + 3f * b; v[Pose.HIP_X] = -17f - 4f * b; v[Pose.HD_Z] = 14f - 5f * b; v[Pose.HD_X] = 15f + 2f * b
                p.paw(0, 15f + 20f * b, 6.5f, 0f); p.paw(1, 15f + 18f * b, -6.5f, 0f); v[Pose.PITCH] = .1f * b; v[Pose.EYE] = .9f - .9f * b; v[Pose.EAR] = .35f * b
                v[Pose.TAIL_EL] = 1.1f; v[Pose.TAIL_CURL] = .8f
            }
            Act.YAWN -> { sit(p); val b = hold(.15f, .75f, 1.35f, 1.8f, t); v[Pose.MOUTH] = .95f * b; v[Pose.EYE] = .9f - .9f * ease(.2f, .5f, b); v[Pose.PITCH] = .28f * b; v[Pose.EAR] = .5f * b; v[Pose.HD_Z] += 1.5f * b; v[Pose.HD_X] -= 1.5f * b; v[Pose.TONGUE] = .25f * b }
            Act.SLEEP -> { v.fill(0f); val br = sin(time * 1.5f)
                v[Pose.HIP_X] = -13f; v[Pose.HIP_Y] = 1.5f; v[Pose.HIP_Z] = 12f + br * .8f; v[Pose.CH_X] = 8f; v[Pose.CH_Y] = -2f; v[Pose.CH_Z] = 11.5f + br * .6f
                v[Pose.HD_X] = 13f; v[Pose.HD_Y] = -7f; v[Pose.HD_Z] = 3.2f + br * .2f; v[Pose.YAW] = -.45f; v[Pose.PITCH] = -.12f; v[Pose.ROLL] = .10f
                p.paw(0, 27f, -3f, 0f); p.paw(1, 22f, -15f, 0f); p.paw(2, -4f, 11f, 0f); p.paw(3, 0f, -13f, 0f)
                v[Pose.TAIL_EL] = -.1f; v[Pose.TAIL_YAW] = .7f; v[Pose.TAIL_TURN] = 2.3f; v[Pose.TAIL_WAVE] = .03f; v[Pose.EAR] = .15f
            }
        }
    }

    private fun playPose(p: Pose) {
        stand(p); val v = p.v; val bx = toLocalX(yarnX, yarnY); val by = toLocalY(yarnX, yarnY).coerceIn(-14f, 14f)
        v[Pose.EYE] = 1f; v[Pose.PUPIL] = 1f; v[Pose.TAIL_EL] = .15f; v[Pose.TAIL_CURL] = .5f; v[Pose.TAIL_WAVE] = .4f
        when (phase) {
            STALK -> { val low = if (speed < 85f) 1f else 0f; v[Pose.CH_Z] -= 5f * low; v[Pose.HIP_Z] -= 3f * low; v[Pose.HD_Z] -= 5f * low; v[Pose.HD_X] += 2f; stride(v) }
            WIGGLE -> { val k = ease(0f, .3f, pt)
                v[Pose.CH_Z] = 26f - 11f * k; v[Pose.HIP_Z] = 26f - 5f * k; v[Pose.HIP_X] = -15f; v[Pose.HD_Z] = 9f - 2f * k; v[Pose.HD_X] = 17f; v[Pose.HIP_Y] = sin(pt * 19f) * 2.2f * ease(.25f, .4f, pt); v[Pose.EAR] = .1f }
            POUNCE -> { val k = min(1f, pt / .34f); val arc = 4 * k * (1 - k)
                v[Pose.LIFT] = arc * 13f; v[Pose.CH_Z] = 24f + 7f * (1 - k); v[Pose.HIP_Z] = 23f + 3f * k; v[Pose.HD_Z] = 9f; v[Pose.HD_X] = 17f
                p.paw(0, 22f + (bx - 6f - 22f) * k, 6f + (by + 5f - 6f) * k, 8f + 8f * arc + 5f * k); p.paw(1, 22f + (bx - 6f - 22f) * k, -6f + (by - 5f + 6f) * k, 8f + 8f * arc + 5f * k)
                p.paw(2, -20f - 9f * arc, 6.5f, 0f); p.paw(3, -20f - 9f * arc, -6.5f, 0f) }
            TRAP -> { // both paws on the ball, nose down to it
                v[Pose.CH_Z] = 23f; v[Pose.CH_X] = 11f; v[Pose.HIP_Z] = 23f; v[Pose.HD_X] = 15f; v[Pose.HD_Z] = 9f + 2.5f * sin(pt * 6f)
                val nudge = sin(pt * 13f) * 1.2f; p.paw(0, bx - 11f + nudge, by + 6.5f, 13f); p.paw(1, bx - 11f - nudge, by - 6.5f, 13f) }
            SWAT -> { v[Pose.CH_Z] = 22.5f; v[Pose.HD_Z] = 11f; v[Pose.HD_X] = 14f; v[Pose.HIP_Z] = 24f; v[Pose.HIP_X] = -14f; v[Pose.CH_X] = 16f
                if (swatAt >= 0) { val i = swatPaw; val s = if (i == 0) 1f else -1f; val u = swatAt
                    // lift the paw out and back, then sweep it across the ball
                    val wind = hold(0f, .1f, .15f, .2f, u); val hit = ease(.16f, .2f + .05f / power, u); val back = ease(.3f, .42f, u); val away = if (swats % 3 == 0) 1f else 0f
                    val x0 = bx - 6f - 3f * away; val y0 = by + s * (13f - 9f * away); val x1 = bx + (3f + 13f * away) * power; val y1 = by - s * (9f - 7f * away) * power
                    p.paw(i, (x0 + (x1 - x0) * hit) * (1 - back) + 15f * back, (y0 + (y1 - y0) * hit) * (1 - back) + 5.5f * s * back, max(1.1f, 4f + 13f * wind - 2f * hit))
                    v[Pose.CH_Y] = -s * 2.4f * (1 - back); v[Pose.CH_Z] += 1.5f * wind; v[Pose.ROLL] = -s * .1f * wind; v[Pose.CH_X] += 2f * hit * (1 - back) }
            }
        }
        val roll = v[Pose.ROLL]; aim(v, yarnX, yarnY, yarnZ + BALL); v[Pose.ROLL] = roll
    }

    init { snapTo(Act.SIT, 1.1f) }

    // ---- drawing ----
    private val poly = FloatArray(64)
    private val se = SE; private val ce = .921f
    fun draw(p: Pen, parts: Int = ALL) {
        fun has(i: Int) = parts and i != 0
        val items = ArrayList<Pair<Float, () -> Unit>>()
        if (has(BOWL)) items.add(bowlY - 6f to { bowlBack(p, bowlX, bowlY, food, false) })
        if (has(BOWL_RIM)) items.add(bowlY + 6f to { bowlFront(p, bowlX, bowlY, false) })
        if (has(MILK)) items.add(milkY - 6f to { bowlBack(p, milkX, milkY, milk, true) })
        if (has(MILK_RIM)) items.add(milkY + 6f to { bowlFront(p, milkX, milkY, true) })
        if (has(YARN)) items.add(yarnY to { yarn(p) })
        if (has(CAT)) items.add(rig.y to { rig.draw(p) })
        items.sortedBy { it.first }.forEach { it.second() }
    }
    private val ol = 0xFF5E2B20.toInt()
    private fun bowlBack(p: Pen, x: Float, y0: Float, level: Float, liquid: Boolean) {
        val y = y0 * se + 0f; val gy = y0 * se
        p.oval(x, gy + 4f, 25f, 9f, 0x223A1E10)
        p.oval(x, y - 9f, 21.5f, 8.6f, ol); p.oval(x, y - 9f, 19.3f, 6.7f, if (liquid) 0xFF4F86AE.toInt() else 0xFFB95560.toInt())
        if (liquid) { val k = .55f + .45f * level; p.oval(x, y - 9f + (1 - level) * 2.4f, 18f * k, 5.7f * k, 0xFFFFFFFF.toInt()); if (act == Act.DRINK) { val r = (time * 1.7f) % 1f; p.oval(x + 3f, y - 8.6f, 4 + 9f * r, 1.4f + 2.8f * r, 0x30648CAA) } }
        else { val r = Random(3); val n = (16 * level).toInt(); for (i in 0 until n) { val a = i * 2.4f; val d = 13f * kotlin.math.sqrt((i + .5f) / 16f); val kx = x + cos(a) * d; val ky = y - 9.5f + sin(a) * d * .36f - (1 - i / 16f) * 3.5f * level
            p.oval(kx, ky, 3.7f, 2.9f, ol); p.oval(kx, ky - .3f, 2.8f, 2.1f, if (r.nextBoolean()) 0xFFD98A45.toInt() else 0xFFC4713A.toInt()) } }
    }
    private fun bowlFront(p: Pen, x: Float, y0: Float, liquid: Boolean) {
        val y = y0 * se; val m = if (liquid) 0xFF7DB4DA.toInt() else 0xFFEE7F83.toInt(); val lo = if (liquid) 0xFF5C95C0.toInt() else 0xFFD4636B.toInt(); val hi = if (liquid) 0xFFB4DAF0.toInt() else 0xFFFBB0AC.toInt()
        shell(p, x, y, 21.5f, 17.5f, 8.6f, 0f, ol, 2.2f); shell(p, x, y, 21.2f, 17f, 8.4f, .4f, m, 0f); shell(p, x, y + 5.6f, 19f, 16.4f, 5.4f, 5f, lo, -1f)
        val r = FloatArray(26); for (i in 0..12) { val a = PI.toFloat() * i / 12; r[i * 2] = x + cos(a) * 20.2f; r[i * 2 + 1] = y - 8.6f + sin(a) * 7.7f }; p.line(r, 13, 1.7f, hi)
    }
    private fun shell(p: Pen, x: Float, y: Float, rt: Float, rb: Float, ry: Float, cut: Float, c: Int, grow: Float) {
        val n = 13; for (i in 0 until n) { val a = PI.toFloat() * i / (n - 1); poly[i * 2] = x + cos(a) * rt; poly[i * 2 + 1] = y - 9f + sin(a) * ry
            poly[(2 * n - 1 - i) * 2] = x + cos(a) * (rb + grow); poly[(2 * n - 1 - i) * 2 + 1] = y + 1.6f - cut * .4f + sin(a) * (ry * .8f + grow * .5f) }
        p.poly(poly, 2 * n, c)
    }
    private fun yarn(p: Pen) {
        val r = BALL; val x = yarnX; val y = yarnY * se - (r + yarnZ) * ce; val k = 1 / (1 + yarnZ * .04f); p.oval(x, yarnY * se, 10f * k, 4f * k, 0x2C3A1E10)
        val tail = FloatArray(20); val d = if (yvx >= 0) -1f else 1f; for (i in 0..9) { tail[i * 2] = x + d * (4f + i * 3.4f); tail[i * 2 + 1] = yarnY * se + 1f + sin(i * .8f + yarnRot) * 1.7f }
        p.line(tail, 10, 3.4f, ol); p.line(tail, 10, 1.7f, 0xFFE4626E.toInt())
        p.circle(x, y, r + 1.6f, ol); p.circle(x, y, r, 0xFFE4626E.toInt()); p.circle(x - 2.2f, y - 2.4f, 4.8f, 0xFFF08088.toInt())
        for (k in 0..2) for (j in -1..1) { val a = yarnRot + k * 1.05f; val s = FloatArray(14); for (i in 0..6) { val u = i / 3f - 1f; val h = kotlin.math.sqrt(max(0f, 1 - j * j * .16f)) * .86f; val lx = u * h * r; val ly = j * .36f * r + (1 - u * u) * 2f * (if (k == 1) -1 else 1); s[i * 2] = x + lx * cos(a) - ly * sin(a); s[i * 2 + 1] = y + lx * sin(a) + ly * cos(a) }
            if (k == 0 || j != 0) p.line(s, 7, 1f, 0xFFB93F50.toInt()) }
    }
    companion object {
        private const val STALK = 0; private const val WIGGLE = 1; private const val POUNCE = 2; private const val TRAP = 3; private const val SWAT = 4
        private val WALK = floatArrayOf(.25f, .75f, 0f, .5f); private val RUN = floatArrayOf(0f, .12f, .5f, .62f)
        const val BALL = 9f
        const val EAT_REACH = 50f; const val TILT = .85f; const val SE = .3894f
        const val BOWL = 1; const val BOWL_RIM = 2; const val MILK = 4; const val MILK_RIM = 8; const val YARN = 16; const val CAT = 32; const val ALL = 63
    }
}
