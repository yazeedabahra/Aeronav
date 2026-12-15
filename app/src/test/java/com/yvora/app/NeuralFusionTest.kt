package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralFusionTest {
    @Test fun conservativeAgreementAndRejection() {
        val right=doubleArrayOf(.03,.93,.04)
        val left=doubleArrayOf(.03,.04,.93)
        assertEquals(FusionDecision(1,.72,FusionReason.MATCH),NeuralFusion.decide(1,.85,.72,right))
        assertEquals(2,NeuralFusion.decide(2,.85,.72,left).candidate)
        assertEquals(FusionReason.CONFLICT,NeuralFusion.decide(1,.9,.9,left).reason)
        assertEquals(FusionReason.NO_EVENT,NeuralFusion.decide(0,.9,.9,right).reason)
        assertEquals(FusionReason.LOW_FUZZY,NeuralFusion.decide(1,.59,.9,right).reason)
        assertEquals(FusionReason.LOW_QUALITY,NeuralFusion.decide(1,.9,.59,right).reason)
        assertEquals(FusionReason.LOW_NEURAL,NeuralFusion.decide(1,.9,.9,doubleArrayOf(.1,.7,.2)).reason)
        assertEquals(FusionReason.INVALID,NeuralFusion.decide(1,.9,.9,doubleArrayOf(Double.NaN,.9,.1)).reason)
        assertEquals(FusionReason.INVALID,NeuralFusion.decide(1,.9,.9,doubleArrayOf(.5,.9,.1)).reason)
    }
    @Test fun matchedWindowAndInvalidCapture() {
        val capture=MatchedNeuralCapture(0,1,1000)
        val raw=NeuralCapture(0,1,1500)
        for(i in 0..6) {
            val f=NeuralFrame(1500L+100*i,.2+.05*i,.4,.8)
            capture.observe(f,f.timeMs);raw.observe(f)
        }
        assertEquals(raw.finish(2100),capture.finish(2200))
        assertNotNull(capture.finish(2200))
        assertNull(capture.finish(6001))
        val invalid=MatchedNeuralCapture(0,2,1000)
        invalid.observe(NeuralFrame(1500,.3,.4,.8),1500)
        invalid.observe(null,1600)
        assertNull(invalid.finish(1800))
        val early=MatchedNeuralCapture(0,1,1000)
        early.observe(NeuralFrame(1500,.3,.4,.8),1500)
        assertNull(early.finish(1600))
    }
}
