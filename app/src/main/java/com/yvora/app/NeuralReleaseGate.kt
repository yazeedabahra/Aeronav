package com.yvora.app

internal enum class ReadinessIssue { INVALID_REPORT, INSUFFICIENT_TEST, LOW_RECALL, FALSE_SWIPE, WRONG_DIRECTION, MISSED_SWIPE }

// Offline classifier screening only. Passing is not permission to inject touch events.
internal data class NeuralReadiness(val issues: List<ReadinessIssue>) {
    val passesClassifierScreen: Boolean get() = issues.isEmpty()
}
internal object NeuralReleaseGate {
    fun assess(report: NeuralValidationReport): NeuralReadiness {
        val m=report.matrix
        if(m.size!=3 || m.any { it.size!=4 || it.any { n -> n<0 || n>300 } } ||
            m.sumOf { it.sum() }>300) return NeuralReadiness(listOf(ReadinessIssue.INVALID_REPORT))
        val issues=mutableListOf<ReadinessIssue>()
        if(m[0].sum()<100 || m[1].sum()<50 || m[2].sum()<50)
            issues.add(ReadinessIssue.INSUFFICIENT_TEST)
        if(report.recall.any { !it.isFinite() || it<.95 })
            issues.add(ReadinessIssue.LOW_RECALL)
        if(report.falseSwipes!=0) issues.add(ReadinessIssue.FALSE_SWIPE)
        if(report.wrongDirection!=0) issues.add(ReadinessIssue.WRONG_DIRECTION)
        if(!report.missedSwipeRate.isFinite() || report.missedSwipeRate>.05)
            issues.add(ReadinessIssue.MISSED_SWIPE)
        return NeuralReadiness(issues.toList())
    }
}

// A bounded virtual navigation surface. Never calls AccessibilityService or sends events.
// One successful advisory fusion decision moves the simulated page by at most one.
internal class NeuralRehearsal {
    var page=3
        private set
    var proposals=0
        private set
    fun observe(decision:FusionDecision) {
        if(decision.reason!=FusionReason.MATCH || !decision.degree.isFinite() ||
            decision.degree !in .6..1.0 || decision.candidate !in 1..2) return
        proposals++
        page=(page+if(decision.candidate==1) 1 else -1).coerceIn(1,5)
    }
}
