package com.yvora.app
import org.junit.Assert.*
import org.junit.Test
class HighPerformanceTest {
    @Test fun thirtyHzJitterDoesNotHalveRate(){
        val c=FastCadence()
        for(t in listOf(0L,32L,66L,99L,132L,165L,198L)){
            assertTrue(c.ready(t,33L));c.started(t,33L)
            assertFalse(c.ready(t+5,33L))
        }
    }
    @Test fun costGateAndSlowCameraDoNotQueue(){
        val p=FramePacer(66)
        assertTrue(p.canStartFast(0,33));p.started(0,true);p.finished(50)
        assertFalse(p.canStartFast(33,33));assertTrue(p.canStartFast(67,33))
    }
    @Test fun ultraUsesFastTargetOnlyWhileCool(){
        val p=ThermalPolicy(true,true,PerformanceProfile.ULTRA)
        p.environment(0,0,350,false);p.observe(0,true,.5f,.5f,5,true)
        assertTrue(p.highThroughput);assertEquals(33L,p.interval(0))
        p.environment(100,2,410,false);assertFalse(p.highThroughput);assertTrue(p.interval(100)>=150)
        p.environment(200,3,430,false);assertTrue(p.cooling)
    }
    @Test fun pipelineMeasuresActualStageTimes(){
        val s=PipelineStats().add(4.0,18.0,23.0).add(6.0,20.0,27.0)
        assertEquals(2,s.samples);assertEquals(18.2,s.inference,.001);assertEquals(23.4,s.total,.001)
    }
}
