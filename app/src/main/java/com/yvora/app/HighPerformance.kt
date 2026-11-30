package com.yvora.app

internal enum class PerformanceProfile(val cameraCap:Int){
    ECONOMY(15), BALANCED(30), ULTRA(30);
    fun title()=when(this){
        ECONOMY->localized("Economy (10–15 target)","اقتصادي (هدف 10–15)")
        BALANCED->localized("Balanced (20–25 target)","متوازن (هدف 20–25)")
        ULTRA->localized("Ultra (25–30 target)","أقصى أداء (هدف 25–30)")
    }
}
internal enum class InferencePreference { CPU, GPU, AUTO;
    fun title()=when(this){CPU->"CPU";GPU->"GPU";AUTO->localized("Auto (GPU trial in Ultra)","تلقائي (تجربة GPU في أقصى أداء)")}
}

/** Phase-based pacing: a 30Hz camera need not lose alternate frames due to 1ms jitter.
 * Cost gate stays independent; no catch-up burst or queue. */
internal class FastCadence {
    private var due=-1L
    private var period=-1L
    fun reset(){due=-1;period=-1}
    fun ready(now:Long,interval:Long):Boolean=period!=interval || due<0 || now>=due-3L
    fun started(now:Long,interval:Long){
        due=if(period!=interval || due<0 || now-due>interval) now+interval else maxOf(due+interval,now+interval-4L)
        period=interval
    }
}
/** Exponential averages of the actual worker stages, not claimed end-to-end latency. */
internal data class PipelineStats(val prep:Double=0.0,val inference:Double=0.0,val total:Double=0.0,val samples:Int=0){
    fun add(prepMs:Double,inferenceMs:Double,totalMs:Double):PipelineStats {
        fun blend(old:Double,v:Double)=if(samples==0)v else old*.90+v*.10
        return PipelineStats(blend(prep,prepMs),blend(inference,inferenceMs),blend(total,totalMs),samples+1)
    }
}
