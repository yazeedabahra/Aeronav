package com.yvora.app

internal data class ShadowSnapshot(val compared: Int, val agreed: Int, val disagreed: Int,
    val abstained: Int, val skipped: Int, val meanMicros: Long, val maxMicros: Long,
    val fusionCandidates: Int = 0, val fusionRejected: Int = 0,
    val budgetExceeded: Int = 0, val budgetHalted: Boolean = false,
    val rehearsalPage: Int = 3)

// Read-only, non-overlapping windows. No reference to Android action dispatch.
internal class NeuralShadow(private val model: AdaptiveModel, val slot: Int,
    private val clock: () -> Long = System::nanoTime) {
    init { require(slot in 0..1) }
    private val workspace = NeuralWorkspace()
    private val budget = NeuralBudget()
    private val rehearsal = NeuralRehearsal()
    val halted: Boolean get() = budget.halted
    private var capture: NeuralCapture? = null
    private var start = 0L
    private var event = 0
    private var conflict = false
    private var eventDegree = 0.0
    private var minQuality = 1.0
    private var fusionCandidates = 0
    private var fusionRejected = 0
    private var compared = 0
    private var agreed = 0
    private var disagreed = 0
    private var abstained = 0
    private var skipped = 0
    private var totalNanos = 0L
    private var maxNanos = 0L
    private var predictions = 0
    fun resetWindow() { capture = null; event = 0; conflict = false; eventDegree = 0.0; minQuality = 1.0 }
    fun observe(frame: NeuralFrame?, fuzzyGesture: String?, now: Long, fuzzyDegree: Double = 0.0, quality: Double = 0.0) {
        if (halted) return
        if (frame == null || now - frame.timeMs !in 0..NEURAL_MAX_AGE_MS) {
            if (capture != null) skipped++
            resetWindow(); return
        }
        if (capture == null) {
            start = frame.timeMs
            capture = NeuralCapture(slot,0,start,NEURAL_MAX_GAP_MS,NEURAL_MAX_AGE_MS)
        }
        val active = capture ?: return
        active.observe(frame)
        val next = when(fuzzyGesture) { "RIGHT" -> 1; "LEFT" -> 2; null -> 0; else -> -1 }
        if (next < 0 || (next > 0 && event > 0)) conflict = true
        minQuality = if (quality.isFinite() && quality in 0.0..1.0) minOf(minQuality,quality) else 0.0
        if (next > 0) { event = next; eventDegree = fuzzyDegree }
        if (active.invalid || active.expired(now)) { skipped++; resetWindow(); return }
        val elapsedWindow = frame.timeMs - start
        if (elapsedWindow > NEURAL_MAX_WINDOW_MS) { skipped++; resetWindow(); return }
        if (!neuralWindowReady(elapsedWindow,active.count)) return
        val sample = active.finish(now)
        if (sample == null || conflict) { skipped++; resetWindow(); return }
        val t = clock()
        workspace.predict(model,sample)
        val q = workspace.scores
        val elapsed = (clock()-t).coerceAtLeast(0)
        predictions++; totalNanos += elapsed; maxNanos = maxOf(maxNanos,elapsed)
        budget.record(elapsed)
        if (halted) { skipped++; resetWindow(); return }
        val predicted = NeuralValidation.classify(q)
        if (predicted == 3) abstained++
        else { compared++; if (predicted==event) agreed++ else disagreed++ }
        if (event > 0) {
            val fusion = NeuralFusion.decide(event,eventDegree,minQuality,q)
            if (fusion.candidate != null) {
                fusionCandidates++
                rehearsal.observe(fusion)
            } else fusionRejected++
        }
        resetWindow()
    }
    fun snapshot() = ShadowSnapshot(compared,agreed,disagreed,abstained,skipped,
        if(predictions==0) 0 else totalNanos/predictions/1000,maxNanos/1000,fusionCandidates,fusionRejected,budget.exceeded,budget.halted,rehearsal.page)
}
