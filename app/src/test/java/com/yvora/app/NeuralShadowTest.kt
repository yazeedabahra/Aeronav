package com.yvora.app

import org.junit.Assert.*
import org.junit.Test

class NeuralShadowTest {
    @Test fun agreementDisagreementAndMissingHand() {
        val data=(0..2).flatMap { k -> (0..14).map { i ->
            AdaptiveExample(listOf(.4+i*.005,listOf(.5,1.0,0.0)[k],
                if(k==0) .005+i*.001 else .8+i*.001,.8),k,i>=10)
        } }
        val model=AdaptiveLearning.train(data,null).candidate
        var tick=0L
        val shadow=NeuralShadow(model,0){ tick+=12000;tick }
        fun window(start:Long,dir:Int,gesture:String?) {
            for(i in 0..6) shadow.observe(NeuralFrame(start+i*100,.5+dir*i*.0667,.5,.8),
                if(i==5)gesture else null,start+i*100,.9,.9)
        }
        window(1000,1,"RIGHT")
        window(2000,-1,"RIGHT")
        window(3000,0,null)
        shadow.observe(NeuralFrame(4000,.5,.5,.8),null,4000)
        shadow.observe(null,null,4100)
        assertEquals(ShadowSnapshot(3,2,1,0,1,12L,12L,1,1,rehearsalPage=4),shadow.snapshot())
    }
    @Test fun lowConfidenceAbstains() {
        val flat=AdaptiveModel.decode("YVORA_ADAPTIVE_V2\n"+List(67){"0"}.joinToString(" "))
        val shadow=NeuralShadow(flat,0)
        for(i in 0..6) shadow.observe(NeuralFrame(5000L+i*100,.5,.5,.8),null,5000L+i*100)
        assertEquals(1,shadow.snapshot().abstained)
        assertEquals(0,shadow.snapshot().compared)
    }
}
