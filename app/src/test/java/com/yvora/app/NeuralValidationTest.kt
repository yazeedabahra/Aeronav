package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralValidationTest {
    @Test fun countsErrorsAndAbstentionsWithCorrectDenominators() {
        val r=NeuralValidationReport(listOf(listOf(15,2,1,2),listOf(1,15,2,2),listOf(2,1,16,1)))
        assertEquals(60,r.total)
        assertEquals(46,r.correct)
        assertEquals(5,r.abstained)
        assertEquals(3,r.falseSwipes)
        assertEquals(3,r.wrongDirection)
        assertEquals(6,r.missedSwipes)
        assertEquals(.15,r.falseSwipeRate,1e-12)
        assertEquals(.15,r.missedSwipeRate,1e-12)
        assertEquals(46.0/60,r.accuracy,1e-12)
    }
    @Test fun confidenceGateAndIndependentData() {
        assertEquals(1,NeuralValidation.classify(doubleArrayOf(.05,.9,.05)))
        assertEquals(3,NeuralValidation.classify(doubleArrayOf(.2,.7,.1)))
        assertEquals(3,NeuralValidation.classify(doubleArrayOf(.333,.333,.334)))
        val test=(0..2).flatMap { k -> (0..19).map { i ->
            NeuralTestExample(listOf(.1+.01*i,.1+.3*k,.5,.8),k)
        } }
        val model=AdaptiveModel.decode("YVORA_ADAPTIVE_V2\n"+List(67){"0"}.joinToString(" "))
        val report=NeuralValidation.evaluate(model,test,emptyList())
        assertEquals(60,report.abstained)
        assertEquals(0,report.correct)
        assertEquals(40,report.missedSwipes)
        assertEquals(test[0],NeuralTestExample.parse(test[0].row()))
        assertTrue(runCatching { NeuralValidation.evaluate(model,test.dropLast(1),emptyList()) }.isFailure)
        assertTrue(runCatching { NeuralValidation.evaluate(model,test+test[0],emptyList()) }.isFailure)
        assertTrue(runCatching { NeuralValidation.evaluate(model,test,listOf(AdaptiveExample(test[0].x,0,false))) }.isFailure)
    }
}
