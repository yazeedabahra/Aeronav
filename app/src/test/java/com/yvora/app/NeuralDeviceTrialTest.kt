package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralDeviceTrialTest {
    @Test fun measuresResultsCpuAndEnvironment() {
        val trial=NeuralDeviceTrial(true,1000,100,300,0,640,480)
        trial.observe(1100,20)
        trial.observe(1200,30)
        trial.observe(1300,600)
        trial.environment(340,2)
        val report=trial.finish(2000,600,"user_stop",320,1,
            ShadowSnapshot(2,1,1,1,0,10,20))
        for(field in listOf("mode=shadow","delivered_results=2","results_per_second=2.00",
            "mean_frame_age_ms=25.00","max_frame_age_ms=30","process_cpu_percent_one_core=50.00",
            "battery_temp_peak_tenths_c=340","thermal_peak=2","shadow_session_compared_or_abstained=3"))
            assertTrue(field,report.lines().contains(field))
    }
    @Test fun handlesMissingTelemetryAndNoFrames() {
        val report=NeuralDeviceTrial(false,0,5,null,null,640,480).finish(0,5,"test",null,null,null)
        assertTrue(report.contains("mode=baseline"))
        assertTrue(report.contains("results_per_second=unavailable"))
        assertTrue(report.contains("mean_frame_age_ms=unavailable"))
        assertTrue(report.contains("thermal_peak=unavailable"))
    }
}
