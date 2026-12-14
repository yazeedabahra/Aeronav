package com.yvora.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class NeuralPerformanceTest {
    @Test fun optimizedPredictionMatchesReference() {
        val rng=Random(42)
        val workspace=NeuralWorkspace()
        repeat(10) {
            val model=AdaptiveModel.decode("YVORA_ADAPTIVE_V2\n"+List(67){rng.nextDouble(-5.0,5.0)}.joinToString(" "))
            repeat(100) {
                val x=List(4){rng.nextDouble()}
                workspace.predict(model,NeuralSample(x[0],x[1],x[2],x[3],0))
                assertArrayEquals(model.predict(x),workspace.scores,1e-12)
            }
        }
    }
    @Test fun budgetResetsConsecutiveOverrunsAndLatches() {
        val b=NeuralBudget()
        b.record(2000001);b.record(2000001);b.record(2000000)
        assertFalse(b.halted)
        repeat(3){b.record(2000001)}
        assertTrue(b.halted);assertEquals(5,b.exceeded)
        b.record(1);assertTrue(b.halted)
    }
    @Test fun shadowStopsAfterThreeOverruns() {
        val model=AdaptiveModel.decode("YVORA_ADAPTIVE_V2\n"+List(67){if(it==65) "5.0" else "0.0"}.joinToString(" "))
        var tick=0L
        val shadow=NeuralShadow(model,0){tick+=3000000;tick}
        repeat(4){w->for(i in 0..6){
            val t=1000L+w*1000+100*i
            shadow.observe(NeuralFrame(t,.2+i*.05,.4,.8),if(i==5)"RIGHT" else null,t,.9,.9)
        }}
        val report=shadow.snapshot()
        assertTrue(report.budgetHalted)
        assertEquals(3,report.budgetExceeded)
        assertEquals(2,report.compared)
        assertEquals(1,report.skipped)
        assertEquals(3000L,report.meanMicros)
    }
}
