package com.example.engine.gpt

/**
 * Exact architecture & flat FloatArray parameter offset specification for our pure-Kotlin
 * 1M–2M Decoder-only Transformer (GPT-style).
 */
data class MicroGptConfig(
    val vocabSize: Int,
    val dModel: Int,
    val nLayers: Int,
    val nHeads: Int,
    val contextLen: Int,
    val dFf: Int = dModel * 4,
) {
    init {
        require(dModel % nHeads == 0) { "dModel ($dModel) must be divisible by nHeads ($nHeads)" }
    }

    val headDim: Int get() = dModel / nHeads

    // Flat contiguous offsets inside params / grads / adamM / adamV
    val wteOffset: Int = 0
    val wteSize: Int = vocabSize * dModel

    val wpeOffset: Int = wteOffset + wteSize
    val wpeSize: Int = contextLen * dModel

    val layerBlockSize: Int =
        dModel +               // ln1Gamma
            4 * dModel * dModel + // wq, wk, wv, wo
            dModel +           // ln2Gamma
            dModel * dFf +     // w1
            dFf +              // b1
            dFf * dModel +     // w2
            dModel             // b2

    val layersStartOffset: Int = wpeOffset + wpeSize

    val lnFGammaOffset: Int = layersStartOffset + nLayers * layerBlockSize
    val lmHeadWOffset: Int = lnFGammaOffset + dModel
    val lmHeadBOffset: Int = lmHeadWOffset + dModel * vocabSize

    val totalParams: Int = lmHeadBOffset + vocabSize

    fun layerBase(layer: Int): Int = layersStartOffset + layer * layerBlockSize
    fun ln1Gamma(layer: Int): Int = layerBase(layer)
    fun wq(layer: Int): Int = ln1Gamma(layer) + dModel
    fun wk(layer: Int): Int = wq(layer) + dModel * dModel
    fun wv(layer: Int): Int = wk(layer) + dModel * dModel
    fun wo(layer: Int): Int = wv(layer) + dModel * dModel
    fun ln2Gamma(layer: Int): Int = wo(layer) + dModel * dModel
    fun w1(layer: Int): Int = ln2Gamma(layer) + dModel
    fun b1(layer: Int): Int = w1(layer) + dModel * dFf
    fun w2(layer: Int): Int = b1(layer) + dFf
    fun b2(layer: Int): Int = w2(layer) + dFf * dModel
}
