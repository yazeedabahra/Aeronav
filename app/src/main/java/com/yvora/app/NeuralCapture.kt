package com.yvora.app

import kotlin.math.hypot
import kotlin.math.abs

// Version 1: normalized features in the same order as C++ Neuron::Input.
// Image coordinates refer to the already mirrored MediaPipe input.
internal data class NeuralFrame(val timeMs: Long, val x: Double, val y: Double, val openness: Double)
internal data class NeuralSample(val speed: Double, val rightAlignment: Double,
    val displacement: Double, val openness: Double, val label: Int) {
    fun csv() = listOf(speed, rightAlignment, displacement, openness, label).joinToString(",")
}

internal class NeuralCapture(val slot: Int, private val label: Int, private val started: Long,
    private val maxGapMs: Long = 250L, private val maxAgeMs: Long = 250L) {
    init { require(slot in 0..1 && label in 0..2) }
    private var first: NeuralFrame? = null
    private var last: NeuralFrame? = null
    private var distance = 0.0
    private var opennessSum = 0.0
    var count = 0
        private set
    var invalid = false
        private set
    fun expired(now: Long) = now - started > 3000L
    fun observe(frame: NeuralFrame?) {
        if (invalid) return
        if (frame == null || !frame.x.isFinite() || !frame.y.isFinite() ||
            !frame.openness.isFinite() || frame.openness !in 0.0..1.0 ||
            frame.timeMs < started || expired(frame.timeMs)) {
            // Allow a hand to enter before the first valid frame, not interruptions later.
            if (first != null || expired(frame?.timeMs ?: started)) invalid = true
            return
        }
        val prev = last
        if (prev != null) {
            val dt = frame.timeMs - prev.timeMs
            if (dt <= 0 || dt > maxGapMs || count >= 180) { invalid = true; return }
            distance += hypot(frame.x - prev.x, frame.y - prev.y)
        } else first = frame
        last = frame
        opennessSum += frame.openness
        count++
    }
    fun finish(now: Long): NeuralSample? {
        val a = first ?: return null
        val b = last ?: return null
        if (invalid || expired(now) || now - b.timeMs !in 0..maxAgeMs || count < 5 ||
            b.timeMs - a.timeMs < 200) return null
        val dx = b.x - a.x
        val dy = b.y - a.y
        val net = hypot(dx, dy)
        val alignment = if (net < .01 || distance < .01) .5
            else ((1 + dx / distance) / 2).coerceIn(0.0, 1.0)
        return NeuralSample(
            (distance / ((b.timeMs - a.timeMs) / 1000.0) / 1.5).coerceIn(0.0,1.0),
            alignment, (net / .5).coerceIn(0.0,1.0),
            (opennessSum / count).coerceIn(0.0,1.0), label)
    }
}
