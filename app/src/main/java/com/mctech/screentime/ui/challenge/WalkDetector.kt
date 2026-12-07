package com.mctech.screentime.ui.challenge

import kotlin.math.sqrt

/**
 * Counts steps from the accelerometer and ignores shaking. Hardware step sensors were dropped
 * because they also count a phone shaken in the hand. A peak counts as a step only if:
 *  - it is mainly vertical (along gravity), as walking is, while shaking is mostly sideways;
 *  - it is not violent (> 13 m/s²) and not too close to the previous peak (fast shaking);
 *  - it continues a regular rhythm (0.3–1.4 s apart, each interval similar to the previous one).
 * The first [WARMUP] steps of a rhythm are held back and only credited once the rhythm holds.
 */
class WalkDetector(private val onStep: () -> Unit) {
    private val grav = FloatArray(3)
    private var init = false
    private var smooth = 0f
    private var above = false
    private var peak = 0f
    private var lastPeakAt = 0L
    private var lastAcceptedAt = 0L
    private var lastInterval = 0L
    private var streak = 0
    private var pending = 0
    private var shakeUntil = 0L
    private var vertEnergy = 0f
    private var horizEnergy = 0f

    private val v = FloatArray(3)

    /** One accelerometer sample (m/s²) at time [t] in milliseconds. */
    fun feed(x: Float, y: Float, z: Float, t: Long) {
        v[0] = x; v[1] = y; v[2] = z
        if (!init) {
            for (i in 0..2) grav[i] = v[i]
            init = true
            return
        }
        for (i in 0..2) grav[i] += 0.025f * (v[i] - grav[i]) // gravity estimate (~0.8 s at 50 Hz)
        val gNorm = sqrt(grav[0] * grav[0] + grav[1] * grav[1] + grav[2] * grav[2])
        if (gNorm < 1f) return
        val lx = v[0] - grav[0]
        val ly = v[1] - grav[1]
        val lz = v[2] - grav[2]
        val vert = (lx * grav[0] + ly * grav[1] + lz * grav[2]) / gNorm
        val lin2 = lx * lx + ly * ly + lz * lz
        vertEnergy += vert * vert
        horizEnergy += (lin2 - vert * vert).coerceAtLeast(0f)
        if (lin2 > 20f * 20f) markShake(t)

        smooth += 0.35f * (vert - smooth)
        if (!above) {
            if (smooth > 1.0f) { above = true; peak = smooth }
        } else {
            if (smooth > peak) peak = smooth
            if (smooth < 0.2f) { above = false; onPeak(t, peak) }
        }
    }

    private fun onPeak(t: Long, peak: Float) {
        val sinceLast = t - lastPeakAt
        lastPeakAt = t
        val verticalShare = vertEnergy / (vertEnergy + horizEnergy + 1e-3f)
        vertEnergy = 0f
        horizEnergy = 0f
        if (peak > 13f || sinceLast < 280) { markShake(t); return }
        if (t < shakeUntil) return
        if (verticalShare < 0.35f) { resetRhythm(); return }

        val interval = t - lastAcceptedAt
        lastAcceptedAt = t
        val regular = interval in 300..1400 &&
            (lastInterval == 0L || (interval.toFloat() / lastInterval) in 0.6f..1.65f)
        if (!regular) {
            // This peak may be the first step of a new rhythm.
            streak = 1
            pending = 1
            lastInterval = 0
            return
        }
        lastInterval = interval
        streak++
        if (streak < WARMUP) pending++
        else {
            repeat(pending + 1) { onStep() }
            pending = 0
        }
    }

    private fun resetRhythm() {
        streak = 0
        pending = 0
        lastInterval = 0
        lastAcceptedAt = 0
    }

    private fun markShake(t: Long) {
        shakeUntil = t + 1_500
        resetRhythm()
    }

    companion object {
        const val WARMUP = 6
    }
}
