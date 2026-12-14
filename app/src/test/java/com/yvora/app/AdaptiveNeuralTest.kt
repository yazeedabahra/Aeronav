package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class AdaptiveNeuralTest {
    private fun data()=(0..2).flatMap { k -> (0..14).map { i ->
        AdaptiveExample(listOf(.6+i*.005,listOf(.5,.95,.05)[k],
            if(k==0) .05+i*.001 else .65+i*.001,.8),k,i>=10)
    } }
    @Test fun syntheticTrainingAndRoundTrip() {
        val data=data()
        val result=AdaptiveLearning.train(data,null)
        assertTrue(result.accepted)
        assertEquals(1.0,result.metrics.accuracy,1e-12)
        val round=AdaptiveModel.decode(result.candidate.encode())
        assertArrayEquals(result.candidate.predict(data[0].x),round.predict(data[0].x),0.0)
        assertTrue(AdaptiveLearning.train(data,round).accepted)
        assertEquals(data[0],AdaptiveExample.parse(data[0].row()))
    }
    @Test fun rejectsRegressionAndPoorClassRecall() {
        assertFalse(AdaptiveLearning.accepts(AdaptiveMetrics(.9,listOf(1.0,.8,1.0)),AdaptiveMetrics(1.0,listOf(1.0,1.0,1.0))))
        assertFalse(AdaptiveLearning.accepts(AdaptiveMetrics(.85,listOf(1.0,.55,1.0)),null))
    }
    @Test fun rejectsDuplicateInsufficientAndMalformedData() {
        val data=data()
        assertTrue(runCatching { AdaptiveLearning.train(data+data.first(),null) }.isFailure)
        assertTrue(runCatching { AdaptiveLearning.train(data.take(10),null) }.isFailure)
        assertTrue(runCatching { AdaptiveModel.decode("wrong\n0") }.isFailure)
    }
}
