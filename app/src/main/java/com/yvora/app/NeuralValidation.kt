package com.yvora.app

// Rows are deliberately a different type from AdaptiveExample: never train on this set.
internal data class NeuralTestExample(val x: List<Double>, val label: Int) {
    init { require(x.size==4 && x.all { it.isFinite() && it in 0.0..1.0 } && label in 0..2) }
    fun row()=(x.map { it.toString() }+label.toString()).joinToString(",")
    companion object {
        fun parse(row:String):NeuralTestExample {
            val f=row.split(','); require(f.size==5)
            return NeuralTestExample(f.take(4).map { it.toDouble() },f[4].toInt())
        }
    }
}
internal data class NeuralValidationReport(val matrix: List<List<Int>>) {
    val total=matrix.sumOf { it.sum() }
    val correct=(0..2).sumOf { matrix[it][it] }
    val abstained=matrix.sumOf { it[3] }
    val falseSwipes=matrix[0][1]+matrix[0][2]
    val wrongDirection=matrix[1][2]+matrix[2][1]
    val missedSwipes=matrix[1][0]+matrix[1][3]+matrix[2][0]+matrix[2][3]
    val otherCount=matrix[0].sum()
    val swipeCount=matrix[1].sum()+matrix[2].sum()
    val accuracy=correct.toDouble()/total
    val recall=(0..2).map { matrix[it][it].toDouble()/matrix[it].sum() }
    val falseSwipeRate=falseSwipes.toDouble()/otherCount
    val missedSwipeRate=missedSwipes.toDouble()/swipeCount
}
internal object NeuralValidation {
    // Rows = known label other/right/left. Columns = prediction other/right/left/abstain.
    // Uses shadow confidence gate; this is classifier-window evaluation, not live dispatch.
    fun classify(scores:DoubleArray):Int {
        require(scores.size==3 && scores.all { it.isFinite() && it in 0.0..1.0 } &&
            kotlin.math.abs(scores.sum()-1.0)<=1e-6)
        var best=0
        for(i in 1..2) if(scores[i]>scores[best]) best=i
        var second=0.0
        for(i in 0..2) if(i!=best && scores[i]>second) second=scores[i]
        return if(scores[best]>=.8 && scores[best]-second>=.2) best else 3
    }
    fun evaluate(model:AdaptiveModel, test:List<NeuralTestExample>, development:List<AdaptiveExample>):NeuralValidationReport {
        require(test.size<=300 && test.map { it.x }.distinct().size==test.size) { "Duplicate test vectors or limit exceeded" }
        require((0..2).all { k -> test.count { it.label==k }>=20 }) { "Need 20 separate test windows per class" }
        val seen=development.map { it.x }.toHashSet()
        require(test.none { it.x in seen }) { "Test/development overlap" }
        val matrix=Array(3){IntArray(4)}
        for(s in test) matrix[s.label][classify(model.predict(s.x))]++
        return NeuralValidationReport(matrix.map { it.toList() })
    }
}
