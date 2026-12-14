package com.yvora.app

// One workspace per shadow session; 15 doubles, excluding array/object overhead.
internal class NeuralWorkspace {
    private val input = DoubleArray(4)
    private val hidden = DoubleArray(8)
    val scores = DoubleArray(3)
    fun predict(model: AdaptiveModel, s: NeuralSample) {
        input[0]=s.speed; input[1]=s.rightAlignment; input[2]=s.displacement; input[3]=s.openness
        model.predictInto(input,hidden,scores)
    }
}

// Conservative, latched prediction-only budget. Explicit restart is required.
internal class NeuralBudget {
    private var consecutive = 0
    var exceeded = 0
        private set
    var halted = false
        private set
    fun record(nanos: Long) {
        if (halted) return
        if (nanos > 2_000_000L) {
            exceeded++
            consecutive++
            if (consecutive >= 3) halted = true
        } else consecutive = 0
    }
}
