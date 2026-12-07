package com.mctech.screentime.ui.challenge

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthetic accelerometer traces at 50 Hz. Gravity sits on the y axis (phone held upright or in a
 * trouser pocket). Walking = one vertical bump per step; shaking = sideways, too fast or too violent.
 */
class WalkDetectorTest {
    private val g = 9.81f
    private val hz = 50

    private fun run(seconds: Int, sample: (tSec: Double, rnd: Random) -> Triple<Float, Float, Float>): Int {
        var steps = 0
        val d = WalkDetector { steps++ }
        val rnd = Random(42)
        for (i in 0 until seconds * hz) {
            val t = i.toDouble() / hz
            val (x, y, z) = sample(t, rnd)
            d.feed(x, y, z, (t * 1000).toLong())
        }
        return steps
    }

    private fun noise(r: Random, a: Float = 0.3f) = (r.nextFloat() - 0.5f) * 2 * a

    @Test
    fun walkingInHandIsCounted() {
        val cadence = 1.8 // steps per second
        val steps = run(60) { t, r ->
            Triple(noise(r), g + 3f * sin(2 * PI * cadence * t).toFloat() + noise(r), noise(r))
        }
        val expected = (60 * cadence).toInt()
        assertTrue("counted $steps of ~$expected", steps in (expected * 0.85).toInt()..expected + 2)
    }

    @Test
    fun walkingInPocketIsCounted() {
        val cadence = 1.9
        val steps = run(60) { t, r ->
            val phase = 2 * PI * cadence * t
            Triple(
                1.2f * sin(phase / 2).toFloat() + noise(r), // hip sway, half the step rate
                g + 4f * sin(phase).toFloat() + noise(r),
                2.5f * sin(phase + 1.2).toFloat() + noise(r), // forward push
            )
        }
        val expected = (60 * cadence).toInt()
        assertTrue("counted $steps of ~$expected", steps in (expected * 0.85).toInt()..expected + 2)
    }

    @Test
    fun slowWalkingIsCounted() {
        val steps = run(60) { t, r -> Triple(noise(r), g + 2f * sin(2 * PI * 1.1 * t).toFloat() + noise(r), noise(r)) }
        assertTrue("counted $steps of ~66", steps >= 56)
    }

    @Test
    fun sidewaysShakingIsIgnored() {
        val steps = run(30) { t, r -> Triple(8f * sin(2 * PI * 2.5 * t).toFloat() + noise(r), g + noise(r), noise(r)) }
        assertTrue("counted $steps", steps <= 2)
    }

    @Test
    fun backAndForthShakingIsIgnored() {
        val steps = run(30) { t, r -> Triple(noise(r), g + noise(r), 9f * sin(2 * PI * 2.0 * t).toFloat() + noise(r)) }
        assertTrue("counted $steps", steps <= 2)
    }

    @Test
    fun fastUpDownShakingIsIgnored() {
        val steps = run(30) { t, r -> Triple(noise(r), g + 7f * sin(2 * PI * 5.0 * t).toFloat() + noise(r), noise(r)) }
        assertTrue("counted $steps", steps <= 2)
    }

    @Test
    fun violentShakingIsIgnored() {
        val steps = run(30) { t, r -> Triple(noise(r), g + 18f * sin(2 * PI * 2.0 * t).toFloat() + noise(r), noise(r)) }
        assertTrue("counted $steps", steps <= 2)
    }

    @Test
    fun randomJoltsAreIgnored() {
        // Irregular single bumps (phone handled, put down, picked up …).
        val bumps = Random(7).let { r -> generateSequence(0.5) { it + 0.25 + r.nextDouble() * 2.0 }.takeWhile { it < 30 }.toList() }
        val steps = run(30) { t, r ->
            val bump = bumps.any { kotlin.math.abs(t - it) < 0.12 }
            Triple(noise(r), g + (if (bump) 5f else 0f) + noise(r), noise(r))
        }
        assertTrue("counted $steps", steps <= 6)
    }
}
