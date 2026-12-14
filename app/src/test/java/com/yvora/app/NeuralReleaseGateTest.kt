package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralReleaseGateTest {
    @Test fun strictScreen() {
        fun assess(vararg rows:List<Int>)=NeuralReleaseGate.assess(NeuralValidationReport(rows.toList()))
        assertTrue(assess(listOf(100,0,0,0),listOf(0,50,0,0),listOf(0,0,50,0)).passesClassifierScreen)
        assertTrue(ReadinessIssue.INSUFFICIENT_TEST in assess(listOf(20,0,0,0),listOf(0,20,0,0),listOf(0,0,20,0)).issues)
        val falseSwipe=assess(listOf(99,1,0,0),listOf(0,50,0,0),listOf(0,0,50,0))
        assertTrue(ReadinessIssue.FALSE_SWIPE in falseSwipe.issues)
        val wrong=assess(listOf(100,0,0,0),listOf(0,49,1,0),listOf(0,0,50,0))
        assertTrue(ReadinessIssue.WRONG_DIRECTION in wrong.issues)
        val missed=assess(listOf(100,0,0,0),listOf(3,47,0,0),listOf(0,0,46,4))
        assertTrue(ReadinessIssue.MISSED_SWIPE in missed.issues)
        assertTrue(ReadinessIssue.LOW_RECALL in missed.issues)
    }
    @Test fun virtualNavigationNeverLeavesBounds() {
        val r=NeuralRehearsal()
        r.observe(FusionDecision(null,0.0,FusionReason.CONFLICT))
        assertEquals(3,r.page)
        repeat(10){r.observe(FusionDecision(1,.8,FusionReason.MATCH))}
        assertEquals(5,r.page)
        repeat(10){r.observe(FusionDecision(2,.8,FusionReason.MATCH))}
        assertEquals(1,r.page)
        r.observe(FusionDecision(1,.59,FusionReason.MATCH))
        r.observe(FusionDecision(1,Double.NaN,FusionReason.MATCH))
        r.observe(FusionDecision(1,.9,FusionReason.CONFLICT))
        assertEquals(1,r.page)
        assertEquals(20,r.proposals)
    }
}
