package com.yvora.app

import kotlin.math.*
import kotlin.random.Random

// V2 class order: 0 other, 1 right swipe, 2 left swipe. Four V1 feature definitions.
internal data class AdaptiveExample(val x: List<Double>, val label: Int, val validation: Boolean) {
    init { require(x.size == 4 && x.all { it.isFinite() && it in 0.0..1.0 } && label in 0..2) }
    fun row() = (x.map { it.toString() } + label.toString() + if (validation) "validation" else "train").joinToString(",")
    companion object {
        fun parse(row: String): AdaptiveExample {
            val f = row.split(','); require(f.size == 6 && f[5] in listOf("train", "validation"))
            return AdaptiveExample(f.take(4).map { it.toDouble() }, f[4].toInt(), f[5] == "validation")
        }
    }
}

// Kotlin port of the 4-8-3 dense tanh/softmax topology. No Android or JNI dependency.
internal class AdaptiveModel private constructor(private val p: DoubleArray) {
    init { require(p.size == 67 && p.all { it.isFinite() && abs(it) <= 100000 }) }
    private fun forward(x: List<Double>): Pair<DoubleArray, DoubleArray> {
        require(x.size == 4 && x.all { it.isFinite() && it in 0.0..1.0 })
        val h = DoubleArray(8) { j -> tanh(p[32+j] + (0..3).sumOf { i -> p[j*4+i]*x[i] }) }
        val z = DoubleArray(3) { k -> p[64+k] + (0..7).sumOf { j -> p[40+k*8+j]*h[j] } }
        val m = z.maxOrNull()!!
        val q = DoubleArray(3) { exp(z[it]-m) }; val sum = q.sum()
        return h to DoubleArray(3) { q[it]/sum }
    }
    fun predict(x: List<Double>) = forward(x).second
    // Caller owns the workspace; never share it across concurrent inference calls.
    // No per-call arrays, lists or boxed feature values on this inference path.
    fun predictInto(x: DoubleArray, hidden: DoubleArray, scores: DoubleArray) {
        require(x.size == 4 && hidden.size == 8 && scores.size == 3)
        for (v in x) require(v.isFinite() && v in 0.0..1.0)
        for (j in 0..7) {
            var sum = 0.0
            for (i in 0..3) sum += p[j*4+i]*x[i]
            hidden[j] = tanh(p[32+j]+sum)
        }
        var max = Double.NEGATIVE_INFINITY
        for (k in 0..2) {
            var sum = 0.0
            for (j in 0..7) sum += p[40+k*8+j]*hidden[j]
            scores[k] = p[64+k]+sum
            if (scores[k] > max) max = scores[k]
        }
        var total = 0.0
        for (k in 0..2) { scores[k] = exp(scores[k]-max); total += scores[k] }
        for (k in 0..2) scores[k] /= total
    }

    private fun step(s: AdaptiveExample) {
        val (h,q)=forward(s.x); q[s.label]-=1.0
        val dh=DoubleArray(8) { j -> (1-h[j]*h[j])*(0..2).sumOf { k -> p[40+k*8+j]*q[k] } }
        for(k in 0..2) { p[64+k]-=.08*q[k]; for(j in 0..7) p[40+k*8+j]-=.08*q[k]*h[j] }
        for(j in 0..7) { p[32+j]-=.08*dh[j]; for(i in 0..3) p[j*4+i]-=.08*dh[j]*s.x[i] }
    }
    fun encode() = "YVORA_ADAPTIVE_V2\n" + p.joinToString(" ")
    companion object {
        fun decode(raw: String): AdaptiveModel {
            val lines=raw.trim().lines(); require(lines.size==2 && lines[0]=="YVORA_ADAPTIVE_V2")
            return AdaptiveModel(lines[1].split(' ').map { it.toDouble() }.toDoubleArray())
        }
        fun train(samples: List<AdaptiveExample>): AdaptiveModel {
            require(samples.isNotEmpty() && samples.size<=500 && samples.none { it.validation })
            val rng=Random(42)
            val p=DoubleArray(67)
            for(i in 0..31) p[i]=(rng.nextDouble()*2-1)*sqrt(6.0/12)
            for(i in 40..63) p[i]=(rng.nextDouble()*2-1)*sqrt(6.0/11)
            val model=AdaptiveModel(p)
            repeat(300) {
                if(Thread.currentThread().isInterrupted) throw InterruptedException()
                for(s in samples.shuffled(rng)) model.step(s)
            }
            return decode(model.encode())
        }
    }
}

internal data class AdaptiveMetrics(val accuracy: Double, val recall: List<Double>)
internal data class AdaptiveResult(val candidate: AdaptiveModel, val metrics: AdaptiveMetrics, val accepted: Boolean)
internal object AdaptiveLearning {
    fun evaluate(model: AdaptiveModel, data: List<AdaptiveExample>): AdaptiveMetrics {
        require(data.isNotEmpty() && data.all { it.validation })
        val counts=IntArray(3); val hits=IntArray(3)
        for(s in data) { counts[s.label]++; val q=model.predict(s.x); if(q.indices.maxByOrNull { q[it] }==s.label) hits[s.label]++ }
        require(counts.all { it>0 })
        return AdaptiveMetrics(hits.sum().toDouble()/data.size, counts.indices.map { hits[it].toDouble()/counts[it] })
    }
    fun accepts(candidate: AdaptiveMetrics, baseline: AdaptiveMetrics?): Boolean =
        candidate.accuracy>=.8 && candidate.recall.all { it>=.8 } &&
            (baseline==null || (candidate.accuracy>=baseline.accuracy && candidate.recall.indices.all { candidate.recall[it]>=baseline.recall[it] }))
    fun train(data: List<AdaptiveExample>, previous: AdaptiveModel?): AdaptiveResult {
        require(data.size<=500 && data.map { it.x }.distinct().size==data.size) { "Duplicate features or dataset too large" }
        val train=data.filterNot { it.validation }; val validation=data.filter { it.validation }
        require((0..2).all { k -> train.count { it.label==k }>=10 && validation.count { it.label==k }>=5 }) { "Need 10 training and 5 validation samples per class" }
        val candidate=AdaptiveModel.train(train); val metrics=evaluate(candidate,validation)
        return AdaptiveResult(candidate,metrics,accepts(metrics,previous?.let { evaluate(it,validation) }))
    }
}
