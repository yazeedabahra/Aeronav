package com.yvora.app

internal const val NEURAL_WINDOW_MS = 600L
internal const val NEURAL_MAX_WINDOW_MS = 1600L
internal const val NEURAL_MAX_GAP_MS = 350L
internal const val NEURAL_MAX_AGE_MS = 350L
internal const val NEURAL_MIN_FRAMES = 5

// Identical bounded timing for guided capture and shadow inference.
internal fun neuralWindowReady(elapsed: Long, count: Int) =
    elapsed in NEURAL_WINDOW_MS..NEURAL_MAX_WINDOW_MS && count >= NEURAL_MIN_FRAMES

// Explicitly labeled window, using the same aggregation and stopping rule as shadow.
internal enum class NeuralCaptureState { COUNTDOWN, WAITING_HAND, RECORDING, COMPLETE, INVALID, TIMEOUT, CANCELLED }

internal class MatchedNeuralCapture(val slot: Int, private val label: Int, private val started: Long,
    private val leadMs: Long = 500L, private val timeoutMs: Long = 5000L) {
    init { require(slot in 0..1 && label in 0..2 && leadMs in 0..5000 && timeoutMs > leadMs + NEURAL_WINDOW_MS) }
    private var active: NeuralCapture? = null
    private var firstTime = 0L
    private var failed = false
    private var ready: NeuralSample? = null
    var failureReason = ""
        private set
    val frameCount: Int get() = active?.count ?: 0
    fun expired(now: Long) = now - started > timeoutMs
    fun remainingCountdown(now: Long) = (started + leadMs - now).coerceAtLeast(0L)
    fun state(now: Long): NeuralCaptureState = when {
        failed -> NeuralCaptureState.INVALID
        expired(now) -> NeuralCaptureState.TIMEOUT
        ready != null -> NeuralCaptureState.COMPLETE
        remainingCountdown(now)>0 -> NeuralCaptureState.COUNTDOWN
        active == null -> NeuralCaptureState.WAITING_HAND
        else -> NeuralCaptureState.RECORDING
    }
    fun observe(frame: NeuralFrame?, now: Long) {
        if (failed || ready != null) return
        if (expired(now)) return
        if (now - started < leadMs) return
        if (frame == null || now - frame.timeMs !in 0..NEURAL_MAX_AGE_MS || frame.timeMs < started + leadMs) {
            if (active != null) { failed = true; failureReason = if(frame==null) "hand_lost" else "stale_frame" }
            return
        }
        if (active == null) {
            firstTime = frame.timeMs
            active = NeuralCapture(slot, label, firstTime, NEURAL_MAX_GAP_MS, NEURAL_MAX_AGE_MS)
        }
        val window = active ?: return
        window.observe(frame)
        if (window.invalid) { failed = true; failureReason = "frame_gap_or_invalid"; return }
        val elapsed = frame.timeMs - firstTime
        if (elapsed > NEURAL_MAX_WINDOW_MS) {
            failed = true; failureReason = "insufficient_frames"; return
        }
        if (neuralWindowReady(elapsed,window.count)) {
            ready = window.finish(now)
            if (ready == null) { failed = true; failureReason = "invalid_window" }
        }
    }
    fun finish(now: Long): NeuralSample? = if (failed || expired(now)) null else ready
}

internal enum class FusionReason { MATCH, NO_EVENT, INVALID, LOW_QUALITY, LOW_FUZZY, LOW_NEURAL, CONFLICT }
internal data class FusionDecision(val candidate: Int?, val degree: Double, val reason: FusionReason)

// Advisory policy only. A neural score can never introduce an action absent from Fuzzy.
internal object NeuralFusion {
    fun decide(event: Int, fuzzy: Double, quality: Double, scores: DoubleArray): FusionDecision {
        fun reject(reason: FusionReason) = FusionDecision(null, 0.0, reason)
        if (event !in 0..2 || !fuzzy.isFinite() || fuzzy !in 0.0..1.0 ||
            !quality.isFinite() || quality !in 0.0..1.0 ||
            scores.size != 3 || scores.any { !it.isFinite() || it !in 0.0..1.0 } ||
            kotlin.math.abs(scores.sum() - 1.0) > 1e-6) return reject(FusionReason.INVALID)
        if (event == 0) return reject(FusionReason.NO_EVENT)
        if (quality < .6) return reject(FusionReason.LOW_QUALITY)
        if (fuzzy < .6) return reject(FusionReason.LOW_FUZZY)
        var best = 0
        for (i in 1..2) if (scores[i] > scores[best]) best = i
        var second = 0.0
        for (i in 0..2) if (i != best && scores[i] > second) second = scores[i]
        if (scores[best] < .8 || scores[best] - second < .2) return reject(FusionReason.LOW_NEURAL)
        if (best != event) return reject(FusionReason.CONFLICT)
        // Conservative min t-norm; heuristic score, not a calibrated probability.
        return FusionDecision(event, minOf(fuzzy, quality, scores[best]), FusionReason.MATCH)
    }
}
