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
import kotlin.random.Random

enum class Act { SIT, STAND, WALK, EAT, DRINK, PLAY, PET, GROOM, STRETCH, YAWN, MEOW, SLEEP }

/**
 * Nibble's body and mind. Commands (feed, drink, play...) set a plan; the cat walks there, does the
 * action once, and settles back to sitting. No frame is stored: every pose is computed.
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
    private var gait = 0f; private var speed = 0f
    private var nextBlink = 2f; private var nextWhim = 6f; private var earKick = 0f; private var earSide = 0

    // the room
    var bowlX = -120f; var bowlY = 14f; var milkX = 120f; var milkY = 14f; var bedX = 0f; var bedY = 0f
    var yarnX = 70f; var yarnY = 26f; private var yvx = 0f; private var yvy = 0f; var yarnRot = 0f; private set
    var minX = -170f; var maxX = 170f; var minY = -20f; var maxY = 60f
    var food = 1f; var milk = 1f;
    var asleepWanted = false
    /** Mood from the needs: sad ears and eyes when something runs low. */
    var gloom = 0f
    /** Turn off for scripted renders: no random grooming, blinking still happens. */
    var whims = true
    var pushRight = false
    var onDone: ((Act) -> Unit)? = null

    // where the finger is, in ground units
    private var lookX = 0f; private var lookY = 0f; private var lookFor = 0f; private var strokeDir = 0f

    private class Bit(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, var life: Float, val kind: Int, val size: Float) { val full = life }
    private val bits = ArrayList<Bit>()

    init { pose(Act.SIT, goal); rig.pose.copyFrom(goal); rig.heading = 1.1f }

    val busy get() = plan != null || act in setOf(Act.WALK, Act.EAT, Act.DRINK, Act.PLAY, Act.STRETCH, Act.PET)

    fun place(x: Float, y: Float, heading: Float) { rig.x = x; rig.y = y; rig.heading = heading }
    fun snap() { pose(act, goal); rig.pose.copyFrom(goal); vel.fill(0f) }
    /** Jump inside an action. Only the widget renderer uses this, to keep clips short. */
    fun seek(at: Float) { t = at }
    fun start(a: Act) { act = a; t = 0f; plan = null; speed = 0f }

    // ---- commands ----
    fun feed() { wake(); food = 1f; go(Act.EAT, bowlX + EAT_REACH * cos(TILT), bowlY - EAT_REACH * sin(TILT), PI.toFloat() - TILT) }
    fun drink() { wake(); milk = 1f; go(Act.DRINK, milkX - EAT_REACH * cos(TILT), milkY - EAT_REACH * sin(TILT), TILT) }
    fun play() {
        wake(); val left = if (pushRight) true else if (yarnX > maxX - 45f) true else if (yarnX < minX + 45f) false else rig.x < yarnX
        val s = if (left) -1f else 1f
        go(Act.PLAY, yarnX + s * 50f, yarnY - 14f, if (left) .3f else PI.toFloat() - .3f)
    }
    fun pet() { if (act == Act.SLEEP) { wake(); return }; petEnd = max(3f, t + 1.6f); if (act == Act.PET) { } else { petEnd = 3f; start(Act.PET) } }
    fun walkTo(x: Float, y: Float) { wake(); go(Act.SIT, x, y, null) }
    fun sleep() { asleepWanted = true; go(Act.SLEEP, bedX, bedY, .55f) }
    fun wake() { asleepWanted = false; if (act == Act.SLEEP) start(Act.STRETCH) }
    /** Hold the ball: it follows the finger and Nibble watches. */
    fun holdYarn(x: Float, y: Float) { yarnRot += (x - yarnX) / 9f; yarnX = x.coerceIn(minX, maxX); yarnY = y.coerceIn(minY, maxY); yvx = 0f; yvy = 0f; lookAt(yarnX, yarnY, .4f) }
    fun throwYarn(vx: Float, vy: Float) { yvx = vx; yvy = vy }
    fun lookAt(x: Float, y: Float, secs: Float = 2f) { lookX = x; lookY = y; lookFor = secs }
    private var petEnd = 3f
    fun strokeAt(dx: Float) { strokeDir += (dx.coerceIn(-1f, 1f) - strokeDir) * .3f }
    fun near(x: Float, y: Float, px: Float, py: Float, r: Float) = hypot(x - px, (y - py) * 1.2f) < r

    private fun go(a: Act, x: Float, y: Float, h: Float?) {
        if (act == a && a != Act.SIT && a != Act.PLAY) { t = min(t, .8f); return }
        plan = a; tx = x.coerceIn(minX, maxX); ty = y.coerceIn(minY, maxY); endHeading = h
        if (hypot(tx - rig.x, ty - rig.y) > 4f) { if (act != Act.STRETCH) { act = Act.WALK; t = 0f } } else if (act != Act.STRETCH) { act = Act.WALK; t = 0f }
    }

    // ---- time ----
    fun step(dt0: Float) {
        var left = min(dt0, .1f)
        while (left > 1e-4f) { val dt = min(left, 1f / 120f); tick(dt); left -= dt }
    }

    private fun turn(to: Float, rate: Float, dt: Float) {
        var d = (to - rig.heading) % (2 * PI.toFloat()); if (d > PI) d -= 2 * PI.toFloat(); if (d < -PI) d += 2 * PI.toFloat()
        // a big turn goes round by the front, so the face passes the viewer
        if (abs(d) > 2.2f) {
            val tau = 2 * PI.toFloat(); val s = if (d > 0) -1f else 1f            // s points the long way round
            val toFront = (((PI.toFloat() / 2 - rig.heading) * s) % tau + tau) % tau
            val long = tau - abs(d)
            // only when the front lies that way, and not so near that the choice would flip back
            if (toFront in .9f..long && long - toFront < 2.2f) d += s * tau
        }
        rig.heading += d * (1 - exp(-rate * dt)); turnLeft = abs(d)
    }
    private var turnLeft = 0f

    private fun tick(dt: Float) {
        time += dt; t += dt
        if (act == Act.WALK) walk(dt)
        val len = length(act)
        if (len > 0 && t > len) { val d = act; if (plan != null) { act = Act.WALK; t = 0f } else start(if (asleepWanted) Act.SLEEP else Act.SIT); onDone?.invoke(d) }
        if (act == Act.SIT) {
            turn(if (lookFor > 0) 1.57f - ((lookX - rig.x) / 160f).coerceIn(-1f, 1f) * .75f else .95f, 2.2f, dt)
            if (whims && plan == null && time > nextWhim) {
                nextWhim = time + 7f + rnd.nextFloat() * 8f
                when (rnd.nextInt(6)) { 0, 1 -> start(Act.GROOM); 2 -> start(Act.YAWN); 3 -> start(Act.MEOW); 4 -> walkTo(rig.x + (rnd.nextFloat() - .5f) * 160f, minY + rnd.nextFloat() * (maxY - minY)); else -> {} }
            }
        }
        if (act == Act.SLEEP) turn(.55f, 3f, dt)
        if (act == Act.PET) turn(1.25f, 3f, dt)
        lookFor = max(0f, lookFor - dt); strokeDir *= exp(-3f * dt)
        world(dt)

        pose(act, goal)
        val g = goal.v; val p = rig.pose.v
        // blinks and ear flicks ride on top of every action
        if (time > nextBlink) { if (time > nextBlink + .13f) nextBlink = time + 1.6f + rnd.nextFloat() * 3.4f else g[Pose.EYE] = min(g[Pose.EYE], 0f) }
        if (rnd.nextFloat() < dt * .25f) { earKick = 1f; earSide = rnd.nextInt(2) }
        earKick *= exp(-9f * dt); g[if (earSide == 0) Pose.EAR_L else Pose.EAR_R] += earKick * .5f
        for (i in 0 until Pose.N) {
            val w = when {
                i >= Pose.PAWS -> if (act == Act.WALK) 46f else if (act == Act.PLAY) 34f else 15f
                i == Pose.EYE || i == Pose.MOUTH || i == Pose.TONGUE -> 42f
                i == Pose.HAPPY -> 60f
                i == Pose.TAIL_EL || i == Pose.TAIL_CURL || i == Pose.TAIL_YAW || i == Pose.TAIL_TURN -> 6f
                i == Pose.LIFT -> 40f
                i == Pose.EAR || i == Pose.EAR_L || i == Pose.EAR_R -> 24f
                act == Act.PLAY || act == Act.WALK -> 17f
                act == Act.EAT || act == Act.DRINK -> 16f
                else -> 10.5f
            }
            // tail and ears keep a little bounce, the rest settles without overshoot
            val z = if (i in Pose.TAIL_EL..Pose.TAIL_TURN) .55f else if (i >= Pose.PAWS) .95f else .85f
            vel[i] += (w * w * (g[i] - p[i]) - 2 * z * w * vel[i]) * dt; p[i] += vel[i] * dt
        }
        rig.tailPhase += dt * when (act) { Act.SLEEP -> .9f; Act.PLAY -> 7f; Act.PET -> 3.2f; Act.WALK -> 5f; else -> 2.1f }
    }

    private fun walk(dt: Float) {
        val dx = tx - rig.x; val dy = ty - rig.y; val dist = hypot(dx, dy)
        if (dist > 3f) {
            val top = if (dist > 130f || plan == Act.PLAY) 165f else 82f
            val want = min(top, 26f + dist * 2.4f)
            turn(atan2(dy, dx), 9f, dt)
            speed += (want * max(0f, cos(turnLeft.coerceAtMost(1.5f))) - speed) * (1 - exp(-7f * dt))
            val m = min(dist, speed * dt); rig.x += dx / dist * m; rig.y += dy / dist * m
            gait += m / stride()
        } else {
            speed *= exp(-14f * dt); val h = endHeading
            if (h != null) { turn(h, 9f, dt); if (turnLeft > .12f) { gait += dt * 1.3f; return } }
            val a = plan ?: Act.SIT; start(a)
        }
    }
    private fun stride() = 34f + speed * .16f

    private fun length(a: Act) = when (a) {
        Act.EAT -> 5.2f; Act.DRINK -> 5.0f; Act.PLAY -> 5.4f; Act.PET -> petEnd; Act.GROOM -> 4.2f; Act.STRETCH -> 2.6f; Act.YAWN -> 2.0f; Act.MEOW -> 1.1f; else -> 0f
    }

    private var hits = 0
    private fun world(dt: Float) {
        yarnX += yvx * dt; yarnY += yvy * dt; yarnRot += yvx * dt / 9f; val fr = exp(-1.9f * dt); yvx *= fr; yvy *= fr
        if (yarnX < minX || yarnX > maxX) { yvx = -yvx * .6f; yarnX = yarnX.coerceIn(minX, maxX) }
        if (yarnY < minY || yarnY > maxY) { yvy = -yvy * .6f; yarnY = yarnY.coerceIn(minY, maxY) }
        when (act) {
            Act.EAT -> {
                val b = bite(t); if (t > .5f && t < 4.5f) food = max(.12f, food - dt * .21f)
                if (b > .9f && rnd.nextFloat() < dt * 7) bits.add(Bit(bowlX + rnd.nextFloat() * 14 - 7, bowlY + 2, 12f, rnd.nextFloat() * 70 - 35, 8f, 50f + rnd.nextFloat() * 30, .7f, 0, 1.7f))
            }
            Act.DRINK -> {
                if (t > .5f && t < 4.3f) milk = max(.15f, milk - dt * .2f)
                if (t > .5f && t < 4.1f && rnd.nextFloat() < dt * 9) bits.add(Bit(milkX + rnd.nextFloat() * 10 - 5, milkY + 2, 10f, rnd.nextFloat() * 50 - 25, 6f, 45f + rnd.nextFloat() * 25, .5f, 1, 1.4f))
            }
            Act.PLAY -> {
                val s = cos(rig.heading).let { if (it >= 0) 1f else -1f }
                if (t < .1f) hits = 0
                // the ball flies when a paw really lands on it
                val at = floatArrayOf(1.42f, 2.35f, 2.85f)
                if (hits < 3 && t > at[hits]) { yvx = s * (if (hits == 2) 120f else 34f); yvy = if (hits == 2) -10f else 0f; hits++ }
                if (t in 1.0f..1.4f) rig.x += s * 17f * dt / .4f
                if (t > 1.5f && t < 2.8f) rig.x += (yarnX - s * 34f - rig.x) * min(1f, 5f * dt)
                if (t > 3.1f && t < 3.9f) rig.x += s * 62f * dt * sin((t - 3.1f) / .8f * PI.toFloat())
                if (t in 3.9f..4.9f) { yvx *= exp(-8f * dt); yarnX += (rig.x + s * 33f - yarnX) * min(1f, 6f * dt); yarnY += (rig.y + 3f - yarnY) * min(1f, 6f * dt) }
            }
            Act.PET -> if (rnd.nextFloat() < dt * 3.2f) bits.add(Bit(rig.x + rnd.nextFloat() * 50 - 25, rig.y + 4, 66f, rnd.nextFloat() * 10 - 5, 0f, 26f, 1.5f, 2, 3.6f + rnd.nextFloat() * 1.6f))
            Act.SLEEP -> if (t > 1.5f && (time / NAP).toInt() != ((time - dt) / NAP).toInt()) bits.add(Bit(rig.x + 16, rig.y + 4, 36f, 5f, 0f, 14f, 2.6f, 3, 4.5f))
            else -> {}
        }
        val it = bits.iterator()
        while (it.hasNext()) { val b = it.next(); b.life -= dt; if (b.life <= 0) { it.remove(); continue }
            b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt
            if (b.kind < 2) { b.vz -= 260 * dt; if (b.z < 1) { b.z = 1f; b.vz = 0f; b.vx *= .8f } } else b.x += sin(time * 4 + b.size * 9) * 8 * dt }
    }

    private fun ease(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3 - 2 * k) }
    private fun hold(a: Float, b: Float, c: Float, d: Float, x: Float) = ease(a, b, x) * (1 - ease(c, d, x))
    /** 1 while the muzzle is down in the bowl. Three mouthfuls, with chewing in between. */
    private fun bite(t: Float) = max(hold(.35f, .6f, 1.35f, 1.6f, t), max(hold(1.95f, 2.15f, 2.85f, 3.1f, t), hold(3.4f, 3.6f, 4.25f, 4.5f, t)))

    // ---- poses ----
    private fun stand(p: Pose) { val v = p.v; v.fill(0f)
        v[Pose.HIP_X] = -16f; v[Pose.HIP_Z] = 27f; v[Pose.CH_X] = 14f; v[Pose.CH_Z] = 29f
        v[Pose.HD_X] = 13f; v[Pose.HD_Z] = 17f; v[Pose.EYE] = 1f
        v[Pose.TAIL_EL] = .75f; v[Pose.TAIL_CURL] = 1.1f; v[Pose.TAIL_WAVE] = .35f
        p.paw(0, 17f, 7f, 0f); p.paw(1, 17f, -7f, 0f); p.paw(2, -19f, 8f, 0f); p.paw(3, -19f, -8f, 0f)
    }
    private fun sit(p: Pose) { stand(p); val v = p.v; val br = sin(time * 2.1f)
        v[Pose.HIP_X] = -9f; v[Pose.HIP_Z] = 14.5f; v[Pose.CH_X] = 5f; v[Pose.CH_Z] = 33f + br * .7f
        v[Pose.HD_X] = 5f; v[Pose.HD_Z] = 20f + br * .35f
        p.paw(0, 12f, 6f, 0f); p.paw(1, 12f, -6f, 0f); p.paw(2, 5f, 12.5f, 0f); p.paw(3, 5f, -12.5f, 0f)
        v[Pose.TAIL_EL] = .12f; v[Pose.TAIL_CURL] = .75f; v[Pose.TAIL_YAW] = -.35f; v[Pose.TAIL_TURN] = -.55f; v[Pose.TAIL_WAVE] = .4f
        v[Pose.YAW] = sin(time * .7f) * .16f; v[Pose.PITCH] = sin(time * .53f) * .05f; v[Pose.ROLL] = sin(time * .41f) * .06f
    }

    private fun pose(a: Act, p: Pose) {
        val v = p.v; val pi = PI.toFloat()
        when (a) {
            Act.STAND -> stand(p)
            Act.SIT -> { sit(p)
                if (lookFor > 0) {
                    val dx = lookX - rig.x; val dy = lookY - rig.y
                    v[Pose.YAW] = ((rig.heading - atan2(max(20f, dy + 90f), dx))).coerceIn(-.9f, .9f)
                    v[Pose.PITCH] = (-(dy) / 260f).coerceIn(-.4f, .35f); v[Pose.LOOK_X] = (v[Pose.YAW] * 1.4f).coerceIn(-1f, 1f); v[Pose.LOOK_Y] = v[Pose.PITCH] * 2; v[Pose.EYE] = 1.1f
                }
                v[Pose.EAR] += gloom * .55f; v[Pose.PITCH] -= gloom * .22f; v[Pose.EYE] *= 1 - gloom * .28f; v[Pose.HD_Z] -= gloom * 3f; v[Pose.TAIL_CURL] -= gloom * .6f
            }
            Act.WALK -> { stand(p)
                val run = ((speed - 90f) / 60f).coerceIn(0f, 1f); val st = stride(); val duty = .6f - run * .16f
                val off = if (run > .5f) floatArrayOf(0f, .12f, .5f, .62f) else floatArrayOf(.25f, .75f, 0f, .5f)
                val amp = if (speed < 6f) .28f else 1f
                for (i in 0..3) {
                    val ph = ((gait + off[i]) % 1f + 1f) % 1f; val bx = if (i < 2) 16f else -18f; val hs = st * duty / 2 * amp; val fx: Float; var z = 0f
                    if (ph < duty) fx = hs * (1 - 2 * ph / duty) else { val s = (ph - duty) / (1 - duty); fx = -hs * cos(s * pi); z = sin(s * pi) * (8f + run * 5f) * amp }
                    p.paw(i, bx + fx, (if (i % 2 == 0) 6.5f else -6.5f), z)
                }
                val b = gait * 2 * pi
                val bob = sin(b * 2 + .8f) * 1.1f * (1 - run); val gal = sin(b) * 3.4f * run
                v[Pose.CH_Z] += bob + gal; v[Pose.HIP_Z] += -bob - gal; v[Pose.HD_Z] += -bob * .6f - gal * .5f - run * 4f; v[Pose.HD_X] += run * 4f
                v[Pose.LIFT] = run * max(0f, sin(b + 1.2f)) * 4.5f; v[Pose.HIP_Y] = sin(b) * 1.6f * (1 - run); v[Pose.CH_Y] = -sin(b) * 1.1f * (1 - run)
                v[Pose.TAIL_EL] = .8f - run * .6f; v[Pose.TAIL_CURL] = 1.0f - run * .5f; v[Pose.ROLL] = sin(b) * .035f
            }
            Act.EAT -> { stand(p); val b = bite(t); val chew = sin(t * 21f)
                low(p, b); val inBowl = t > .2f && t < 4.6f
                v[Pose.EYE] = if (b > .5f) .32f else .8f
                if (b > .5f) { v[Pose.HD_Z] += sin(t * 13f) * 1.5f; v[Pose.ROLL] = sin(t * 6.5f) * .10f; v[Pose.MOUTH] = .25f + .25f * sin(t * 13f) }
                else if (inBowl) { v[Pose.MOUTH] = max(0f, chew) * .42f; v[Pose.HD_Z] += chew * .5f; v[Pose.YAW] = -.35f * sideSign(); v[Pose.HAPPY] = if (t % 1.6f > .8f) 0f else 1f }
                if (t > 4.5f) { v[Pose.TONGUE] = max(0f, sin((t - 4.5f) * 16f)); v[Pose.HAPPY] = 1f }
                v[Pose.TAIL_WAVE] = .5f
            }
            Act.DRINK -> { stand(p); val b = max(hold(.35f, .65f, 2.2f, 2.45f, t), hold(2.8f, 3.05f, 4.2f, 4.45f, t)); low(p, b)
                v[Pose.HD_Z] += 1.2f * b; v[Pose.PITCH] += .08f * b
                val lap = sin(t * 24f)
                if (b > .6f) { v[Pose.TONGUE] = .55f + .6f * lap; v[Pose.HD_Z] += lap * .7f; v[Pose.EYE] = .42f }
                else { v[Pose.TONGUE] = if (t > 2.3f) max(0f, sin(t * 15f)) else 0f; v[Pose.YAW] = -.4f * sideSign(); v[Pose.HAPPY] = if (t > 4.4f) 1f else 0f }
                v[Pose.TAIL_EL] = .5f; v[Pose.TAIL_WAVE] = .3f
            }
            Act.PLAY -> { stand(p); val cr = hold(0f, .25f, 1.0f, 1.1f, t)
                v[Pose.CH_Z] = 29f - 11f * cr; v[Pose.HD_Z] = 17f - 8f * cr; v[Pose.HD_X] = 13f + 4f * cr; v[Pose.HIP_Z] = 27f + 1f * cr
                v[Pose.HIP_Y] = sin(t * 24f) * 3.2f * hold(.3f, .45f, .95f, 1.0f, t)
                v[Pose.EYE] = 1.15f; v[Pose.LOOK_Y] = -.6f; v[Pose.PITCH] = -.28f; v[Pose.TAIL_EL] = 1.0f; v[Pose.TAIL_CURL] = .2f; v[Pose.TAIL_WAVE] = .75f
                if (cr > .2f) { p.paw(0, 25f, 8f, 0f); p.paw(1, 25f, -8f, 0f) }
                val leap = hold(1.0f, 1.12f, 1.3f, 1.42f, t)
                v[Pose.LIFT] = leap * 17f; v[Pose.CH_Z] += leap * 7f
                if (leap > .05f) { p.paw(0, 32f, 6f, 13f * leap); p.paw(1, 32f, -6f, 13f * leap); p.paw(2, -28f, 7f, 0f); p.paw(3, -28f, -7f, 0f) }
                if (t in 1.42f..2.0f) { v[Pose.CH_Z] = 20f; p.paw(0, 28f, 7f, 1f); p.paw(1, 28f, -7f, 1f); v[Pose.HD_Z] = 14f }
                // two swats: wind up high, then snap down across the ball
                fun swat(i: Int, at: Float) { val u = t - at; if (u < -.32f || u > .26f) return
                    val up = hold(-.32f, -.12f, -.06f, 0f, u); val s = if (i == 0) 1f else -1f
                    p.paw(i, 24f + 12f * ease(-.1f, .02f, u), s * (9f - 9f * ease(-.1f, .06f, u)), 4f + 25f * up); v[Pose.CH_Z] += 3f * up; v[Pose.ROLL] = -s * .18f * up; v[Pose.YAW] = s * .15f }
                swat(1, 2.35f); swat(0, 2.85f)
                if (t in 3.1f..3.9f) { val b = (t - 3.1f) * 2 * pi * 2.4f; for (i in 0..3) { val o = if (i < 2) 0f else pi; p.paw(i, (if (i < 2) 17f else -18f) + sin(b + o + i * .4f) * 13f, if (i % 2 == 0) 6.5f else -6.5f, max(0f, cos(b + o + i * .4f)) * 9f) }; v[Pose.LIFT] = max(0f, sin(b)) * 4f }
                if (t in 3.9f..4.95f) { v[Pose.CH_Z] = 17f; v[Pose.HD_Z] = 13f; v[Pose.HD_X] = 16f; val k = sin(t * 17f); p.paw(0, 30f + k * 2, 6f, 9f + k * 2); p.paw(1, 30f - k * 2, -6f, 9f - k * 2); v[Pose.MOUTH] = .35f + .2f * k; v[Pose.ROLL] = k * .12f }
                if (t > 4.95f) v[Pose.HAPPY] = 1f
            }
            Act.PET -> { sit(p); val r = sin(t * 4.6f)
                v[Pose.HAPPY] = 1f; v[Pose.HD_Z] += 2.5f + 1.2f * sin(t * 9.2f); v[Pose.ROLL] = r * .17f + strokeDir * .2f; v[Pose.YAW] = r * .16f; v[Pose.PITCH] = .22f; v[Pose.EAR] = .28f + .1f * r
                v[Pose.CH_Y] = r * 1.6f; v[Pose.TAIL_EL] = .5f; v[Pose.TAIL_CURL] = 1.3f; v[Pose.TAIL_WAVE] = .6f
                val kn = sin(t * 6f); p.paw(0, 13f, 6f, max(0f, kn) * 4.5f); p.paw(1, 13f, -6f, max(0f, -kn) * 4.5f)
            }
            Act.GROOM -> { sit(p); val b = hold(.1f, .5f, 3.7f, 4.1f, t); val wash = ease(1.9f, 2.2f, t); val l = sin(t * 11f); val w = sin((t - 1.9f) * 5.2f)
                if (b > .03f) {
                    p.paw(1, 12f + 13f * b, -6f + 1f * b - 6f * wash * b, (39f + l * 2f * (1 - wash) + wash * (10f + 8f * w)) * b)
                    v[Pose.PITCH] = -.12f * b; v[Pose.YAW] = -(.10f + .1f * wash) * b; v[Pose.ROLL] = -(.08f + .2f * wash) * b; v[Pose.HAPPY] = 1f
                    v[Pose.TONGUE] = if (wash < .5f) max(0f, l) else 0f; v[Pose.HD_Z] -= (2f + l * .8f) * b; v[Pose.EAR_R] = wash * (.35f + .35f * w)
                }
            }
            Act.STRETCH -> { stand(p); val b = hold(.05f, .75f, 1.7f, 2.2f, t)
                v[Pose.CH_Z] = 29f - 15.5f * b; v[Pose.CH_X] = 14f - 1f * b; v[Pose.HIP_Z] = 27f + 4f * b; v[Pose.HIP_X] = -16f - 5f * b; v[Pose.HD_Z] = 17f - 9f * b; v[Pose.HD_X] = 13f + 5f * b
                p.paw(0, 17f + 21f * b, 8f, 0f); p.paw(1, 17f + 21f * b, -8f, 0f); v[Pose.PITCH] = .18f * b; v[Pose.HAPPY] = if (b > .3f) 1f else 0f; v[Pose.MOUTH] = .8f * hold(.8f, 1.05f, 1.45f, 1.7f, t); v[Pose.EAR] = .5f * b
                v[Pose.TAIL_EL] = 1.35f; v[Pose.TAIL_CURL] = .9f - .3f * b; v[Pose.TAIL_WAVE] = .2f
            }
            Act.YAWN -> { sit(p); val b = hold(.1f, .6f, 1.2f, 1.7f, t); v[Pose.MOUTH] = 1.15f * b; v[Pose.HAPPY] = if (b > .35f) 1f else 0f; v[Pose.PITCH] = .32f * b; v[Pose.EAR] = .6f * b; v[Pose.HD_Z] += 2f * b; v[Pose.HD_X] -= 1.5f * b; v[Pose.TONGUE] = .5f * b }
            Act.MEOW -> { sit(p); val b = hold(.05f, .2f, .65f, .95f, t); v[Pose.MOUTH] = .75f * b; v[Pose.PITCH] = .2f * b; v[Pose.HD_Z] += 2f * b }
            Act.SLEEP -> { v.fill(0f); val br = sin(time * 1.5f)
                v[Pose.HIP_X] = -12f; v[Pose.HIP_Y] = 2f; v[Pose.HIP_Z] = 13f + br * .9f; v[Pose.CH_X] = 9f; v[Pose.CH_Y] = -2f; v[Pose.CH_Z] = 12.5f + br * .7f
                v[Pose.HD_X] = 11f; v[Pose.HD_Y] = -7f; v[Pose.HD_Z] = 6.4f + br * .3f; v[Pose.YAW] = -.45f; v[Pose.PITCH] = -.06f; v[Pose.ROLL] = .10f
                p.paw(0, 31f, -4f, 0f); p.paw(1, 27f, -15f, 0f); p.paw(2, -2f, 12f, 0f); p.paw(3, 2f, -14f, 0f)
                v[Pose.TAIL_EL] = -.05f; v[Pose.TAIL_YAW] = 1.05f; v[Pose.TAIL_TURN] = 1.7f; v[Pose.TAIL_WAVE] = .05f; v[Pose.EAR] = .18f
            }
        }
    }
    private fun sideSign() = if (cos(rig.heading) >= 0) 1f else -1f
    /** Front end down, muzzle into a bowl, hips up. */
    private fun low(p: Pose, b: Float) { val v = p.v
        v[Pose.CH_Z] = 26f - 6f * b; v[Pose.CH_X] = 13f; v[Pose.HD_X] = 15f + 4f * b; v[Pose.HD_Z] = 11f - 5.5f * b; v[Pose.PITCH] = -.12f - .30f * b
        p.paw(0, 13f, 9.5f, 0f); p.paw(1, 13f, -9.5f, 0f)
    }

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
        if (has(CAT)) for (b in bits) bit(p, b)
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
        val r = 10.5f; val x = yarnX; val y = yarnY * se - r * ce; p.oval(x, yarnY * se, 11f, 4.4f, 0x2C3A1E10)
        val tail = FloatArray(20); val d = if (yvx >= 0) -1f else 1f; for (i in 0..9) { tail[i * 2] = x + d * (4f + i * 3.4f); tail[i * 2 + 1] = yarnY * se + 1f + sin(i * .8f + yarnRot) * 1.7f }
        p.line(tail, 10, 3.4f, ol); p.line(tail, 10, 1.7f, 0xFFE4626E.toInt())
        p.circle(x, y, r + 2f, ol); p.circle(x, y, r, 0xFFE4626E.toInt()); p.circle(x - 2.6f, y - 2.8f, 5.6f, 0xFFF08088.toInt())
        for (k in 0..2) for (j in -1..1) { val a = yarnRot + k * 1.05f; val s = FloatArray(14); for (i in 0..6) { val u = i / 3f - 1f; val h = kotlin.math.sqrt(max(0f, 1 - j * j * .16f)) * .86f; val lx = u * h * r; val ly = j * .36f * r + (1 - u * u) * 2f * (if (k == 1) -1 else 1); s[i * 2] = x + lx * cos(a) - ly * sin(a); s[i * 2 + 1] = y + lx * sin(a) + ly * cos(a) }
            if (k == 0 || j != 0) p.line(s, 7, 1f, 0xFFB93F50.toInt()) }
    }
    private fun bit(p: Pen, b: Bit) {
        val x = b.x; val y = b.y * se - b.z * ce; val a = (min(1f, b.life / b.full * 2.2f) * 255).toInt() shl 24
        when (b.kind) {
            0 -> { p.circle(x, y, b.size + .9f, a or 0x5E2B20); p.circle(x, y, b.size, a or 0xD98A45) }
            1 -> { p.circle(x, y, b.size + .8f, a or 0x7DA5C0); p.circle(x, y, b.size, a or 0xFFFFFF) }
            2 -> { heart(p, x, y, b.size + 1.5f, a or 0x5E2B20); heart(p, x, y, b.size, a or 0xF2647C) }
            else -> { val s = b.size * (1.5f - .7f * b.life / b.full); val z = floatArrayOf(x - s, y - s, x + s, y - s, x - s, y + s, x + s, y + s); p.line(z, 4, 4f, a or 0xFFFFFF); p.line(z, 4, 1.9f, a or 0x5A64A8) }
        }
    }
    private fun heart(p: Pen, x: Float, y: Float, s: Float, c: Int) { val n = 30; for (i in 0 until n) { val a = 2 * PI.toFloat() * i / n; val q = sin(a); poly[i * 2] = x + s * 1.0f * q * q * q * 1.15f; poly[i * 2 + 1] = y - s * (.82f * cos(a) - .32f * cos(2 * a) - .13f * cos(3 * a)) }; p.poly(poly, n, c) }

    companion object { const val NAP = 2.0944f // half a breath, so the sleep loop closes
        const val EAT_REACH = 48f; const val TILT = .6f; const val SE = .3894f
        const val BOWL = 1; const val BOWL_RIM = 2; const val MILK = 4; const val MILK_RIM = 8; const val YARN = 16; const val CAT = 32; const val ALL = 63 }
}
