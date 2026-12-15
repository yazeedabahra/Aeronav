package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class AutomaticNeuralCaptureTest {
    @Test fun automaticCountdownThenComplete() {
        val c=MatchedNeuralCapture(0,1,1000,leadMs=2000,timeoutMs=8000)
        assertEquals(NeuralCaptureState.COUNTDOWN,c.state(1000))
        assertEquals(2000L,c.remainingCountdown(1000))
        c.observe(NeuralFrame(2900,.2,.4,.8),2900)
        assertEquals(NeuralCaptureState.WAITING_HAND,c.state(3000))
        for(i in 0..5) {
            val t=3000L+100*i
            c.observe(NeuralFrame(t,.2+.05*i,.4,.8),t)
        }
        assertEquals(NeuralCaptureState.RECORDING,c.state(3500))
        c.observe(NeuralFrame(3600,.5,.4,.8),3600)
        assertEquals(NeuralCaptureState.COMPLETE,c.state(3600))
        val sample=c.finish(3650)
        assertNotNull(sample)
        assertEquals(1,sample!!.label)
        assertEquals(1.0,sample.rightAlignment,1e-12)
        c.observe(null,3700)
        assertEquals(sample,c.finish(3800))
    }
    @Test fun reportsTimeoutAndInterruptedTracking() {
        val timeout=MatchedNeuralCapture(0,0,1000,2000,8000)
        timeout.observe(null,9001)
        assertEquals(NeuralCaptureState.TIMEOUT,timeout.state(9001))
        assertNull(timeout.finish(9001))
        val interrupted=MatchedNeuralCapture(0,2,1000,2000,8000)
        interrupted.observe(NeuralFrame(3000,.5,.4,.8),3000)
        interrupted.observe(null,3100)
        assertEquals(NeuralCaptureState.INVALID,interrupted.state(3100))
        assertNull(interrupted.finish(3100))
    }
    @Test fun slowerCameraExtendsWindowInsteadOfRejectingFourFrames() {
        for (gap in listOf(200L,250L,300L,350L)) {
            val c=MatchedNeuralCapture(0,1,1000,2000,8000)
            for(i in 0..3) {
                val t=3000L+i*gap
                c.observe(NeuralFrame(t,.2+.05*i,.4,.8),t)
            }
            assertEquals(4,c.frameCount)
            assertEquals(NeuralCaptureState.RECORDING,c.state(3000+3*gap))
            val t=3000L+4*gap
            c.observe(NeuralFrame(t,.4,.4,.8),t)
            assertEquals(NeuralCaptureState.COMPLETE,c.state(t))
            assertEquals(5,c.frameCount)
            assertNotNull(c.finish(t))
        }
    }
    @Test fun stillRejectsLargeGapsAndStaleFrames() {
        val gap=MatchedNeuralCapture(0,1,1000,2000,8000)
        gap.observe(NeuralFrame(3000,.2,.4,.8),3000)
        gap.observe(NeuralFrame(3351,.3,.4,.8),3351)
        assertEquals(NeuralCaptureState.INVALID,gap.state(3351))
        assertEquals("frame_gap_or_invalid",gap.failureReason)
        val stale=MatchedNeuralCapture(0,1,1000,2000,8000)
        stale.observe(NeuralFrame(3000,.2,.4,.8),3000)
        stale.observe(NeuralFrame(3100,.3,.4,.8),3451)
        assertEquals(NeuralCaptureState.INVALID,stale.state(3451))
        assertEquals("stale_frame",stale.failureReason)
    }
}
