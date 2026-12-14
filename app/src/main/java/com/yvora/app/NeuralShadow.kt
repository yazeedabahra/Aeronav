package com.yvora.app

internal data class ShadowSnapshot(val compared: Int, val agreed: Int, val disagreed: Int,
    val abstained: Int, val skipped: Int, val meanMicros: Long, val maxMicros: Long)

// Read-only, non-overlapping windows. No reference to Android action dispatch.
internal class NeuralShadow(private val model: AdaptiveModel, val slot: Int,
    private val clock: () -> Long = System::nanoTime) {
    init { require(slot in 0..1) }
    private var capture: NeuralCapture? = null
    private var start = 0L
    private var event = 0
    private var conflict = false
    private var compared = 0
    private var agreed = 0
    private var disagreed = 0
    private var abstained = 0
    private var skipped = 0
    private var totalNanos = 0L
    private var maxNanos = 0L
    private var predictions = 0
    fun resetWindow() { capture = null; event = 0; conflict = false }
    fun observe(frame: NeuralFrame?, fuzzyGesture: String?, now: Long) {
        if (frame == null || now - frame.timeMs !in 0..250) {
            if (capture != null) skipped++
            resetWindow(); return
        }
        if (capture == null) {
            start = frame.timeMs
            capture = NeuralCapture(slot,0,start)
        }
        val active = capture ?: return
        active.observe(frame)
        val next = when(fuzzyGesture) { "RIGHT" -> 1; "LEFT" -> 2; null -> 0; else -> -1 }
        if (next < 0 || (next > 0 && event > 0)) conflict = true
        if (next > 0) event = next
        if (active.invalid || active.expired(now)) { skipped++; resetWindow(); return }
        if (frame.timeMs - start < 600) return
        val sample = active.finish(now)
        if (sample == null || conflict) { skipped++; resetWindow(); return }
        val t = clock()
        val q = model.predict(listOf(sample.speed,sample.rightAlignment,sample.displacement,sample.openness))
        val elapsed = (clock()-t).coerceAtLeast(0)
        predictions++; totalNanos += elapsed; maxNanos = maxOf(maxNanos,elapsed)
        val order = q.indices.sortedByDescending { q[it] }
        if (q[order[0]] < .8 || q[order[0]]-q[order[1]] < .2) abstained++
        else { compared++; if (order[0]==event) agreed++ else disagreed++ }
        resetWindow()
    }
    fun snapshot() = ShadowSnapshot(compared,agreed,disagreed,abstained,skipped,
        if(predictions==0) 0 else totalNanos/predictions/1000,maxNanos/1000)
}
