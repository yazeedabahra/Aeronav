package com.yvora.app

// Main-thread, constant-space telemetry for controlled safe-calibration trials.
// Result rate measures delivered tracking results, not display FPS.
internal class NeuralDeviceTrial(val shadow: Boolean, private val startMs: Long,
    private val startCpuMs: Long, private val startBattery: Int?, private val startThermal: Int?,
    private val width: Int, private val height: Int) {
    private var frames=0L
    private var totalAge=0L
    private var maxAge=0L
    private var lastMs=startMs
    private var peakBattery=startBattery
    private var peakThermal=startThermal
    fun observe(now: Long, ageMs: Long) {
        if(now<lastMs || ageMs !in 0..500) return
        lastMs=now; frames++; totalAge+=ageMs; maxAge=maxOf(maxAge,ageMs)
    }
    fun environment(battery:Int?, thermal:Int?) {
        if(battery!=null) peakBattery=maxOf(peakBattery ?: battery,battery)
        if(thermal!=null) peakThermal=maxOf(peakThermal ?: thermal,thermal)
    }
    fun finish(now:Long,cpuMs:Long,reason:String, endBattery:Int?, endThermal:Int?,
        shadowReport:ShadowSnapshot?):String {
        environment(endBattery,endThermal)
        val duration=(now-startMs).coerceAtLeast(0L)
        val cpu=(cpuMs-startCpuMs).takeIf { it>=0 }
        val rate=if(duration>0) frames*1000.0/duration else null
        val age=if(frames>0) totalAge.toDouble()/frames else null
        val cpuRate=if(duration>0 && cpu!=null) cpu*100.0/duration else null
        fun fmt(v:Double?)=v?.let { String.format(java.util.Locale.ROOT,"%.2f",it) } ?: "unavailable"
        return listOf("mode="+if(shadow) "shadow" else "baseline",
            "stop_reason="+reason,"duration_ms="+duration,"resolution="+width+"x"+height,
            "delivered_results="+frames,"results_per_second="+fmt(rate),
            "mean_frame_age_ms="+fmt(age),"max_frame_age_ms="+if(frames>0) maxAge.toString() else "unavailable",
            "process_cpu_ms="+(cpu?.toString() ?: "unavailable"),"process_cpu_percent_one_core="+fmt(cpuRate),
            "battery_temp_start_tenths_c="+(startBattery?.toString() ?: "unavailable"),
            "battery_temp_end_tenths_c="+(endBattery?.toString() ?: "unavailable"),
            "battery_temp_peak_tenths_c="+(peakBattery?.toString() ?: "unavailable"),
            "thermal_start="+(startThermal?.toString() ?: "unavailable"),
            "thermal_end="+(endThermal?.toString() ?: "unavailable"),
            "thermal_peak="+(peakThermal?.toString() ?: "unavailable"),
            "shadow_session_compared_or_abstained="+(shadowReport?.let { it.compared+it.abstained }?.toString() ?: "unavailable"),
            "shadow_session_mean_prediction_us="+(shadowReport?.meanMicros?.toString() ?: "unavailable"),
            "shadow_session_max_prediction_us="+(shadowReport?.maxMicros?.toString() ?: "unavailable"),
            "shadow_session_budget_overruns="+(shadowReport?.budgetExceeded?.toString() ?: "unavailable")
        ).joinToString("\n")
    }
}
