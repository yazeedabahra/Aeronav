package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralCaptureTest {
    private fun sample(direction: Double, label: Int): NeuralSample {
        val capture = NeuralCapture(0,label,1000)
        repeat(6) { i -> capture.observe(NeuralFrame(1000L+50*i,.5+direction*.04*i,.5,.8)) }
        return requireNotNull(capture.finish(1250))
    }
    @Test fun separatesDirectionAndPreservesLabel() {
        val right=sample(1.0,1)
        val left=sample(-1.0,0)
        assertEquals(1.0,right.rightAlignment,1e-9)
        assertEquals(0.0,left.rightAlignment,1e-9)
        assertEquals(.4,right.displacement,1e-9)
        assertEquals(.8,right.openness,1e-9)
        assertEquals(right.speed,left.speed,1e-9)
        assertEquals(1,right.label)
        assertEquals(0,left.label)
        assertEquals(5,right.csv().split(",").size)
    }
    @Test fun rejectsMissingHandAndExpiredOrShortSamples() {
        val capture=NeuralCapture(0,1,1000)
        capture.observe(NeuralFrame(1000,.5,.5,.8))
        capture.observe(null)
        repeat(6) { i -> capture.observe(NeuralFrame(1050L+50*i,.5,.5,.8)) }
        assertNull(capture.finish(1300))
        val short=NeuralCapture(0,1,1000)
        short.observe(NeuralFrame(1000,.5,.5,.8))
        assertNull(short.finish(1100))
        assertTrue(short.expired(4001))
    }
    @Test fun rejectsFrameGaps() {
        val capture=NeuralCapture(0,0,1000)
        capture.observe(NeuralFrame(1000,.5,.5,.8))
        capture.observe(NeuralFrame(1300,.6,.5,.8))
        assertTrue(capture.invalid)
    }
}
