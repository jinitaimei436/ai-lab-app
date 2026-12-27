package com.example.engine.gpt

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

data class StepTrainMetrics(
    val loss: Float,
    val layerGradNorms: FloatArray,
    val globalGradNorm: Float,
    val effectiveLr: Float,
)

data class GeneratedStepDetail(
    val tokenId: Int,
    val tokenText: String,
    val topCandidates: List<Pair<String, Float>>,
)

data class GenerationResult(
    val promptText: String,
    val generatedText: String,
    val steps: List<GeneratedStepDetail>,
)

/**
 * Authentic pure-Kotlin multi-core Decoder-only Transformer (GPT-style) engine capable of
 * real 1M–2M parameter training from scratch on Android CPUs with exact analytical
 * backpropagation, pre-RMSNorm, multi-head causal self-attention, GELU MLP, global
 * gradient clipping, and decoupled AdamW optimization.
 */
class MicroGptModel(
    val config: MicroGptConfig,
    initialWeights: FloatArray? = null,
    seed: Long = 1337L,
) : AutoCloseable {

    val params: FloatArray = if (initialWeights != null && initialWeights.size == config.totalParams) {
        initialWeights.copyOf()
    } else {
        FloatArray(config.totalParams).also { initializeWeights(it, seed) }
    }

    private val grads = FloatArray(config.totalParams)
    private val adamM = FloatArray(config.totalParams)
    private val adamV = FloatArray(config.totalParams)
    private var adamStep = 0

    // Pre-allocated forward activation & scratch buffers (zero GC churn across 10,000+ steps)
    private val maxT = config.contextLen
    private val d = config.dModel
    private val f = config.dFf
    private val h = config.nHeads
    private val hd = config.headDim
    private val v = config.vocabSize
    private val lCount = config.nLayers

    private val xEmb = FloatArray(maxT * d)
    private val layerIn = Array(lCount) { FloatArray(maxT * d) }
    private val rms1 = Array(lCount) { FloatArray(maxT) }
    private val norm1 = Array(lCount) { FloatArray(maxT * d) }
    private val qBuf = Array(lCount) { FloatArray(maxT * d) }
    private val kBuf = Array(lCount) { FloatArray(maxT * d) }
    private val vBuf = Array(lCount) { FloatArray(maxT * d) }
    private val attnProbs = Array(lCount) { FloatArray(h * maxT * maxT) }
    private val attnCtx = Array(lCount) { FloatArray(maxT * d) }
    private val midResidual = Array(lCount) { FloatArray(maxT * d) }
    private val rms2 = Array(lCount) { FloatArray(maxT) }
    private val norm2 = Array(lCount) { FloatArray(maxT * d) }
    private val ffnPre = Array(lCount) { FloatArray(maxT * f) }
    private val ffnAct = Array(lCount) { FloatArray(maxT * f) }

    private val xFinalIn = FloatArray(maxT * d)
    private val rmsFinal = FloatArray(maxT)
    private val xFinalNorm = FloatArray(maxT * d)
    private val logits = FloatArray(maxT * v)

    // Backward scratch buffers
    private val dLogits = FloatArray(maxT * v)
    private val dX = FloatArray(maxT * d)
    private val dTmp1 = FloatArray(maxT * d)
    private val dTmp2 = FloatArray(maxT * d)
    private val dQ = FloatArray(maxT * d)
    private val dK = FloatArray(maxT * d)
    private val dV = FloatArray(maxT * d)
    private val dFfnAct = FloatArray(maxT * f)
    private val dFfnPre = FloatArray(maxT * f)

    private val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    private val executor = Executors.newFixedThreadPool(workerCount)

    private fun initializeWeights(buf: FloatArray, seed: Long) {
        val rng = Random(seed)
        fun gaussian(std: Float): Float {
            // Box-Muller transform
            val u1 = rng.nextDouble().coerceIn(1e-7, 1.0 - 1e-7)
            val u2 = rng.nextDouble()
            return (sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2) * std).toFloat()
        }

        val embStd = 0.04f
        for (i in 0 until config.wteSize) buf[config.wteOffset + i] = gaussian(embStd)
        for (i in 0 until config.wpeSize) buf[config.wpeOffset + i] = gaussian(0.02f)

        val projStd = (1.0 / sqrt(d.toDouble())).toFloat() * 0.55f
        val residStd = projStd / sqrt((2.0 * lCount)).toFloat()
        val ffnInStd = (1.0 / sqrt(d.toDouble())).toFloat() * 0.65f
        val ffnOutStd = (1.0 / sqrt(f.toDouble())).toFloat() / sqrt((2.0 * lCount)).toFloat()

        for (l in 0 until lCount) {
            for (i in 0 until d) buf[config.ln1Gamma(l) + i] = 1.0f
            for (i in 0 until d * d) buf[config.wq(l) + i] = gaussian(projStd)
            for (i in 0 until d * d) buf[config.wk(l) + i] = gaussian(projStd)
            for (i in 0 until d * d) buf[config.wv(l) + i] = gaussian(projStd)
            for (i in 0 until d * d) buf[config.wo(l) + i] = gaussian(residStd)
            for (i in 0 until d) buf[config.ln2Gamma(l) + i] = 1.0f
            for (i in 0 until d * f) buf[config.w1(l) + i] = gaussian(ffnInStd)
            for (i in 0 until f) buf[config.b1(l) + i] = 0f
            for (i in 0 until f * d) buf[config.w2(l) + i] = gaussian(ffnOutStd)
            for (i in 0 until d) buf[config.b2(l) + i] = 0f
        }

        for (i in 0 until d) buf[config.lnFGammaOffset + i] = 1.0f
        val lmStd = (1.0 / sqrt(d.toDouble())).toFloat() * 0.35f
        for (i in 0 until d * v) buf[config.lmHeadWOffset + i] = gaussian(lmStd)
        for (i in 0 until v) buf[config.lmHeadBOffset + i] = 0f
    }

    /**
     * Executes one full Forward + Analytical Backward + Gradient Clip + AdamW step.
     */
    fun trainStep(
        inputIds: IntArray,
        targetIds: IntArray,
        seqLen: Int,
        baseLr: Float,
        currentStep: Int,
        totalSteps: Int,
        weightDecay: Float = 0.01f,
    ): StepTrainMetrics {
        val tLen = seqLen.coerceIn(1, maxT)
        grads.fill(0f)

        // 1. Forward pass
        forwardInternal(inputIds, tLen)

        // 2. Softmax Cross-Entropy Loss & dLogits
        var totalLoss = 0.0
        val invT = 1.0f / tLen.toFloat()
        for (t in 0 until tLen) {
            val rowOff = t * v
            var maxLogit = Float.NEGATIVE_INFINITY
            for (j in 0 until v) {
                val lv = logits[rowOff + j]
                if (lv > maxLogit) maxLogit = lv
            }
            var sumExp = 0.0
            for (j in 0 until v) {
                val e = exp((logits[rowOff + j] - maxLogit).toDouble())
                dLogits[rowOff + j] = e.toFloat()
                sumExp += e
            }
            val invSum = (1.0 / sumExp).toFloat()
            val target = targetIds[t].coerceIn(0, v - 1)
            val targetProb = (dLogits[rowOff + target] * invSum).coerceIn(1e-7f, 1f)
            totalLoss += -ln(targetProb.toDouble())

            for (j in 0 until v) {
                val p = dLogits[rowOff + j] * invSum
                dLogits[rowOff + j] = (if (j == target) p - 1f else p) * invT
            }
        }
        val avgLoss = (totalLoss / tLen.toDouble()).toFloat()

        // 3. Backward pass: LM Head (xFinalNorm [T, D] * lmHeadW [D, V] + lmHeadB [V])
        dTmp1.fill(0f, 0, tLen * d)
        linearBackward(
            x = xFinalNorm,
            dY = dLogits,
            wOffset = config.lmHeadWOffset,
            bOffset = config.lmHeadBOffset,
            dXOut = dTmp1,
            tLen = tLen,
            inDim = d,
            outDim = v,
        )

        // Final RMSNorm backward -> dX [T, D]
        rmsNormBackward(
            x = xFinalIn,
            rms = rmsFinal,
            gammaOffset = config.lnFGammaOffset,
            dY = dTmp1,
            dXOut = dX,
            tLen = tLen,
        )

        // 4. Transformer blocks backward (reverse layer order)
        val layerGradNorms = FloatArray(lCount)
        val scale = (1.0 / sqrt(hd.toDouble())).toFloat()

        for (l in lCount - 1 downTo 0) {
            // --- MLP Sub-block backward ---
            // Output residual: nextIn = midResidual + W2(gelu(W1(norm2)))
            // dFfnAct = dX * W2^T ; dW2 += ffnAct^T * dX ; db2 += sum(dX)
            dFfnAct.fill(0f, 0, tLen * f)
            linearBackward(
                x = ffnAct[l],
                dY = dX,
                wOffset = config.w2(l),
                bOffset = config.b2(l),
                dXOut = dFfnAct,
                tLen = tLen,
                inDim = f,
                outDim = d,
            )

            // GELU backward
            val pre = ffnPre[l]
            for (i in 0 until tLen * f) {
                dFfnPre[i] = dFfnAct[i] * geluDeriv(pre[i])
            }

            // W1 backward -> dTmp1 = dNorm2
            dTmp1.fill(0f, 0, tLen * d)
            linearBackward(
                x = norm2[l],
                dY = dFfnPre,
                wOffset = config.w1(l),
                bOffset = config.b1(l),
                dXOut = dTmp1,
                tLen = tLen,
                inDim = d,
                outDim = f,
            )

            // RMSNorm 2 backward -> dTmp2, then add residual dX
            rmsNormBackward(
                x = midResidual[l],
                rms = rms2[l],
                gammaOffset = config.ln2Gamma(l),
                dY = dTmp1,
                dXOut = dTmp2,
                tLen = tLen,
            )
            for (i in 0 until tLen * d) {
                dX[i] += dTmp2[i]
            }

            // --- Self-Attention Sub-block backward ---
            // Wo backward: attnOut = attnCtx * Wo -> dTmp1 = dAttnCtx
            dTmp1.fill(0f, 0, tLen * d)
            linearBackward(
                x = attnCtx[l],
                dY = dX,
                wOffset = config.wo(l),
                bOffset = -1,
                dXOut = dTmp1,
                tLen = tLen,
                inDim = d,
                outDim = d,
            )

            // Multi-head causal attention backward -> dQ, dK, dV
            dQ.fill(0f, 0, tLen * d)
            dK.fill(0f, 0, tLen * d)
            dV.fill(0f, 0, tLen * d)
            val qL = qBuf[l]
            val kL = kBuf[l]
            val vL = vBuf[l]
            val pL = attnProbs[l]

            for (head in 0 until h) {
                val hOff = head * hd
                val pHeadBase = head * maxT * maxT
                val dP = FloatArray(tLen)

                for (t in 0 until tLen) {
                    val pRowBase = pHeadBase + t * maxT
                    val dORowBase = t * d + hOff

                    // dP[j] = dot(dO[t], V[j]) and dV[j] += P[t,j] * dO[t]
                    var dotPD = 0f
                    for (j in 0..t) {
                        val prob = pL[pRowBase + j]
                        val vRowBase = j * d + hOff
                        var dp = 0f
                        for (c in 0 until hd) {
                            val dVal = dTmp1[dORowBase + c]
                            dp += dVal * vL[vRowBase + c]
                            dV[vRowBase + c] += prob * dVal
                        }
                        dP[j] = dp
                        dotPD += prob * dp
                    }

                    // Softmax Jacobian & Q/K gradients
                    val qRowBase = t * d + hOff
                    for (j in 0..t) {
                        val prob = pL[pRowBase + j]
                        val dScore = prob * (dP[j] - dotPD) * scale
                        val kRowBase = j * d + hOff
                        for (c in 0 until hd) {
                            dQ[qRowBase + c] += dScore * kL[kRowBase + c]
                            dK[kRowBase + c] += dScore * qL[qRowBase + c]
                        }
                    }
                }
            }

            // Backprop Q, K, V projections into dTmp1 (= dNorm1)
            dTmp1.fill(0f, 0, tLen * d)
            linearBackward(norm1[l], dQ, config.wq(l), -1, dTmp1, tLen, d, d)
            linearBackward(norm1[l], dK, config.wk(l), -1, dTmp1, tLen, d, d)
            linearBackward(norm1[l], dV, config.wv(l), -1, dTmp1, tLen, d, d)

            // RMSNorm 1 backward -> dTmp2, then add residual dX
            rmsNormBackward(
                x = layerIn[l],
                rms = rms1[l],
                gammaOffset = config.ln1Gamma(l),
                dY = dTmp1,
                dXOut = dTmp2,
                tLen = tLen,
            )
            for (i in 0 until tLen * d) {
                dX[i] += dTmp2[i]
            }

            // Record this layer's L2 gradient norm for live monitoring UI
            val lStart = config.layerBase(l)
            val lEnd = lStart + config.layerBlockSize
            var sqSum = 0.0
            for (idx in lStart until lEnd) {
                val g = grads[idx]
                sqSum += g * g
            }
            layerGradNorms[l] = sqrt(sqSum).toFloat()
        }

        // 5. Embedding backward (wte & wpe)
        for (t in 0 until tLen) {
            val tokId = inputIds[t].coerceIn(0, v - 1)
            val wteOff = config.wteOffset + tokId * d
            val wpeOff = config.wpeOffset + t * d
            val dOff = t * d
            for (c in 0 until d) {
                val g = dX[dOff + c]
                grads[wteOff + c] += g
                grads[wpeOff + c] += g
            }
        }

        // 6. Global L2 Gradient Clipping (maxNorm = 1.0f) for long-run stability
        var globalSq = 0.0
        for (i in grads.indices) {
            val g = grads[i]
            if (!g.isFinite()) {
                grads[i] = 0f
            } else {
                globalSq += g * g
            }
        }
        val globalNorm = sqrt(globalSq).toFloat()
        val clipScale = if (globalNorm > 1.0f) 1.0f / globalNorm else 1.0f

        // 7. Cosine LR schedule with short warmup + AdamW Update
        val effLr = computeScheduledLr(baseLr, currentStep, totalSteps)
        adamStep++
        val beta1 = 0.9f
        val beta2 = 0.999f
        val eps = 1e-8f
        val bc1 = 1f - beta1.pow(adamStep)
        val bc2 = 1f - beta2.pow(adamStep)

        val wdDecay = effLr * weightDecay
        for (i in params.indices) {
            val g = grads[i] * clipScale
            val m = beta1 * adamM[i] + (1f - beta1) * g
            val vv = beta2 * adamV[i] + (1f - beta2) * g * g
            adamM[i] = m
            adamV[i] = vv
            val mHat = m / bc1
            val vHat = vv / bc2
            // Decoupled weight decay on matrix weights
            params[i] -= effLr * (mHat / (sqrt(vHat) + eps)) + wdDecay * params[i]
        }

        return StepTrainMetrics(
            loss = avgLoss,
            layerGradNorms = layerGradNorms,
            globalGradNorm = globalNorm,
            effectiveLr = effLr,
        )
    }

    /**
     * Fast forward-only loss evaluation for validation curve (Val Loss).
     */
    fun evaluateLoss(inputIds: IntArray, targetIds: IntArray, seqLen: Int): Float {
        val tLen = seqLen.coerceIn(1, maxT)
        forwardInternal(inputIds, tLen)
        var totalLoss = 0.0
        for (t in 0 until tLen) {
            val rowOff = t * v
            var maxL = Float.NEGATIVE_INFINITY
            for (j in 0 until v) {
                val lv = logits[rowOff + j]
                if (lv > maxL) maxL = lv
            }
            var sumExp = 0.0
            for (j in 0 until v) {
                sumExp += exp((logits[rowOff + j] - maxL).toDouble())
            }
            val target = targetIds[t].coerceIn(0, v - 1)
            val logProb = (logits[rowOff + target] - maxL) - ln(sumExp)
            totalLoss += -logProb
        }
        return (totalLoss / tLen.toDouble()).toFloat()
    }

    /**
     * Real autoregressive text generation with Temperature & Top-K sampling, recording
     * each generated token's Top-5 probability distribution for inspection.
     */
    fun generate(
        tokenizer: MicroTokenizer,
        prompt: String,
        maxNewTokens: Int = 36,
        temperature: Float = 0.85f,
        topK: Int = 12,
        rng: Random = Random.Default,
    ): GenerationResult {
        val encodedPrompt = tokenizer.encodeString(prompt)
        val seq = ArrayList<Int>(encodedPrompt.size + maxNewTokens)
        if (encodedPrompt.isEmpty()) {
            seq.add(MicroTokenizer.BOS_ID)
        } else {
            encodedPrompt.forEach { seq.add(it) }
        }

        val stepDetails = ArrayList<GeneratedStepDetail>(maxNewTokens)
        val genBuilder = StringBuilder(maxNewTokens)
        val windowBuf = IntArray(maxT)
        val effT = temperature.coerceIn(0.15f, 2.0f)
        val effK = topK.coerceIn(1, v)

        for (step in 0 until maxNewTokens) {
            val winStart = (seq.size - maxT).coerceAtLeast(0)
            val winLen = seq.size - winStart
            for (i in 0 until winLen) {
                windowBuf[i] = seq[winStart + i]
            }

            forwardInternal(windowBuf, winLen)
            val lastRowOff = (winLen - 1) * v

            // Temperature-scaled Softmax over valid non-special tokens (plus newline/chars)
            var maxL = Float.NEGATIVE_INFINITY
            for (id in MicroTokenizer.SPECIAL_COUNT until v) {
                val lv = logits[lastRowOff + id] / effT
                if (lv > maxL) maxL = lv
            }
            val probs = FloatArray(v)
            var sumExp = 0.0
            for (id in MicroTokenizer.SPECIAL_COUNT until v) {
                val e = exp(((logits[lastRowOff + id] / effT) - maxL).toDouble())
                probs[id] = e.toFloat()
                sumExp += e
            }
            val invSum = (1.0 / sumExp.coerceAtLeast(1e-12)).toFloat()
            for (id in MicroTokenizer.SPECIAL_COUNT until v) {
                probs[id] *= invSum
            }

            // Pick Top-K indices
            val ranked = (MicroTokenizer.SPECIAL_COUNT until v)
                .map { id -> id to probs[id] }
                .sortedByDescending { it.second }

            val topCandidates = ranked.take(5).map { (id, p) ->
                tokenizer.tokenLabel(id) to p
            }

            val topKPool = ranked.take(effK)
            val poolSum = topKPool.sumOf { it.second.toDouble() }.coerceAtLeast(1e-12)
            var r = rng.nextDouble() * poolSum
            var chosenId = topKPool.first().first
            for ((id, p) in topKPool) {
                r -= p
                if (r <= 0.0) {
                    chosenId = id
                    break
                }
            }

            seq.add(chosenId)
            val tokStr = if (chosenId in MicroTokenizer.SPECIAL_COUNT until v) {
                tokenizer.idToChar[chosenId].toString()
            } else {
                ""
            }
            genBuilder.append(tokStr)
            stepDetails.add(
                GeneratedStepDetail(
                    tokenId = chosenId,
                    tokenText = tokStr,
                    topCandidates = topCandidates,
                ),
            )
        }

        return GenerationResult(
            promptText = prompt,
            generatedText = genBuilder.toString(),
            steps = stepDetails,
        )
    }

    private fun forwardInternal(inputIds: IntArray, tLen: Int) {
        // 1. Embeddings: wte[id] + wpe[pos]
        for (t in 0 until tLen) {
            val tokId = inputIds[t].coerceIn(0, v - 1)
            val wteOff = config.wteOffset + tokId * d
            val wpeOff = config.wpeOffset + t * d
            val dstOff = t * d
            for (c in 0 until d) {
                xEmb[dstOff + c] = params[wteOff + c] + params[wpeOff + c]
            }
        }

        var currentX = xEmb
        val scale = (1.0 / sqrt(hd.toDouble())).toFloat()

        // 2. Transformer Decoder Blocks
        for (l in 0 until lCount) {
            // Save input to layerIn[l]
            currentX.copyInto(layerIn[l], 0, 0, tLen * d)

            // Pre-RMSNorm 1
            rmsNormForward(layerIn[l], config.ln1Gamma(l), norm1[l], rms1[l], tLen)

            // Q, K, V projections
            linearForward(norm1[l], config.wq(l), -1, qBuf[l], tLen, d, d)
            linearForward(norm1[l], config.wk(l), -1, kBuf[l], tLen, d, d)
            linearForward(norm1[l], config.wv(l), -1, vBuf[l], tLen, d, d)

            // Multi-head Causal Self-Attention
            val qL = qBuf[l]
            val kL = kBuf[l]
            val vL = vBuf[l]
            val pL = attnProbs[l]
            val ctxL = attnCtx[l]
            ctxL.fill(0f, 0, tLen * d)

            for (head in 0 until h) {
                val hOff = head * hd
                val pHeadBase = head * maxT * maxT
                for (t in 0 until tLen) {
                    val qRowBase = t * d + hOff
                    val pRowBase = pHeadBase + t * maxT

                    var maxScore = Float.NEGATIVE_INFINITY
                    for (j in 0..t) {
                        val kRowBase = j * d + hOff
                        var dot = 0f
                        for (c in 0 until hd) {
                            dot += qL[qRowBase + c] * kL[kRowBase + c]
                        }
                        val s = dot * scale
                        pL[pRowBase + j] = s
                        if (s > maxScore) maxScore = s
                    }
                    var sumExp = 0.0
                    for (j in 0..t) {
                        val e = exp((pL[pRowBase + j] - maxScore).toDouble())
                        pL[pRowBase + j] = e.toFloat()
                        sumExp += e
                    }
                    val invSum = (1.0 / sumExp).toFloat()
                    val outRowBase = t * d + hOff
                    for (j in 0..t) {
                        val wProb = pL[pRowBase + j] * invSum
                        pL[pRowBase + j] = wProb
                        val vRowBase = j * d + hOff
                        for (c in 0 until hd) {
                            ctxL[outRowBase + c] += wProb * vL[vRowBase + c]
                        }
                    }
                }
            }

            // Wo projection + Residual -> midResidual[l]
            linearForward(ctxL, config.wo(l), -1, midResidual[l], tLen, d, d)
            val lIn = layerIn[l]
            val mid = midResidual[l]
            for (i in 0 until tLen * d) {
                mid[i] += lIn[i]
            }

            // Pre-RMSNorm 2
            rmsNormForward(mid, config.ln2Gamma(l), norm2[l], rms2[l], tLen)

            // MLP: W1 -> GELU -> W2 + Residual -> xFinalIn (reused as next layer input)
            linearForward(norm2[l], config.w1(l), config.b1(l), ffnPre[l], tLen, d, f)
            val pre = ffnPre[l]
            val act = ffnAct[l]
            for (i in 0 until tLen * f) {
                act[i] = gelu(pre[i])
            }
            linearForward(act, config.w2(l), config.b2(l), xFinalIn, tLen, f, d)
            for (i in 0 until tLen * d) {
                xFinalIn[i] += mid[i]
            }
            currentX = xFinalIn
        }

        // 3. Final RMSNorm & LM Head
        rmsNormForward(xFinalIn, config.lnFGammaOffset, xFinalNorm, rmsFinal, tLen)
        linearForward(xFinalNorm, config.lmHeadWOffset, config.lmHeadBOffset, logits, tLen, d, v)
    }

    private fun rmsNormForward(
        x: FloatArray,
        gammaOffset: Int,
        yOut: FloatArray,
        rmsOut: FloatArray,
        tLen: Int,
    ) {
        val invD = 1.0f / d.toFloat()
        for (t in 0 until tLen) {
            val base = t * d
            var sq = 0f
            for (c in 0 until d) {
                val xv = x[base + c]
                sq += xv * xv
            }
            val rms = sqrt(sq * invD + 1e-5f)
            rmsOut[t] = rms
            val invRms = 1.0f / rms
            for (c in 0 until d) {
                yOut[base + c] = x[base + c] * invRms * params[gammaOffset + c]
            }
        }
    }

    private fun rmsNormBackward(
        x: FloatArray,
        rms: FloatArray,
        gammaOffset: Int,
        dY: FloatArray,
        dXOut: FloatArray,
        tLen: Int,
    ) {
        val invD = 1.0f / d.toFloat()
        for (t in 0 until tLen) {
            val base = t * d
            val r = rms[t]
            val invR = 1.0f / r
            var dotUX = 0f
            for (c in 0 until d) {
                val xv = x[base + c]
                val dy = dY[base + c]
                grads[gammaOffset + c] += dy * xv * invR
                dotUX += (dy * params[gammaOffset + c]) * xv
            }
            val coeff = dotUX * invD * invR * invR
            for (c in 0 until d) {
                val u = dY[base + c] * params[gammaOffset + c]
                dXOut[base + c] = (u - x[base + c] * coeff) * invR
            }
        }
    }

    /**
     * Cache-friendly i-k-j row-major Linear Forward: Y[t, o] = b[o] + sum_i X[t, i] * W[i, o].
     * Parallelizes across sequence rows when work size justifies multi-core dispatch.
     */
    private fun linearForward(
        x: FloatArray,
        wOffset: Int,
        bOffset: Int,
        yOut: FloatArray,
        tLen: Int,
        inDim: Int,
        outDim: Int,
    ) {
        val ops = tLen.toLong() * inDim * outDim
        if (ops < 250_000L || workerCount <= 1) {
            linearForwardRange(x, wOffset, bOffset, yOut, 0, tLen, inDim, outDim)
            return
        }
        val chunk = (tLen + workerCount - 1) / workerCount
        val tasks = ArrayList<Callable<Unit>>(workerCount)
        var start = 0
        while (start < tLen) {
            val s = start
            val e = (start + chunk).coerceAtMost(tLen)
            tasks.add(Callable { linearForwardRange(x, wOffset, bOffset, yOut, s, e, inDim, outDim) })
            start = e
        }
        executor.invokeAll(tasks)
    }

    private fun linearForwardRange(
        x: FloatArray,
        wOffset: Int,
        bOffset: Int,
        yOut: FloatArray,
        tStart: Int,
        tEnd: Int,
        inDim: Int,
        outDim: Int,
    ) {
        for (t in tStart until tEnd) {
            val yBase = t * outDim
            if (bOffset >= 0) {
                for (o in 0 until outDim) yOut[yBase + o] = params[bOffset + o]
            } else {
                for (o in 0 until outDim) yOut[yBase + o] = 0f
            }
            val xBase = t * inDim
            for (i in 0 until inDim) {
                val xVal = x[xBase + i]
                val wRow = wOffset + i * outDim
                for (o in 0 until outDim) {
                    yOut[yBase + o] += xVal * params[wRow + o]
                }
            }
        }
    }

    /**
     * Exact analytical Linear Backward accumulating into grads[wOffset], grads[bOffset], and dXOut.
     * Parallelizes across input dimension rows for dW and across t rows for dX cleanly with zero races!
     */
    private fun linearBackward(
        x: FloatArray,
        dY: FloatArray,
        wOffset: Int,
        bOffset: Int,
        dXOut: FloatArray,
        tLen: Int,
        inDim: Int,
        outDim: Int,
    ) {
        // db[o] += sum_t dY[t, o]
        if (bOffset >= 0) {
            for (t in 0 until tLen) {
                val dyBase = t * outDim
                for (o in 0 until outDim) {
                    grads[bOffset + o] += dY[dyBase + o]
                }
            }
        }

        val ops = tLen.toLong() * inDim * outDim
        if (ops < 250_000L || workerCount <= 1) {
            // dX[t, i] += sum_o dY[t, o] * W[i, o]  and  dW[i, o] += sum_t X[t, i] * dY[t, o]
            linearBackwardDxRange(dY, wOffset, dXOut, 0, tLen, inDim, outDim)
            linearBackwardDwRange(x, dY, wOffset, tLen, 0, inDim, outDim)
            return
        }

        // Parallel dX by t-slices (disjoint writes to dXOut[t, :])
        val tChunk = (tLen + workerCount - 1) / workerCount
        val dxTasks = ArrayList<Callable<Unit>>(workerCount)
        var tStart = 0
        while (tStart < tLen) {
            val s = tStart
            val e = (tStart + tChunk).coerceAtMost(tLen)
            dxTasks.add(Callable { linearBackwardDxRange(dY, wOffset, dXOut, s, e, inDim, outDim) })
            tStart = e
        }
        executor.invokeAll(dxTasks)

        // Parallel dW by i-slices (disjoint writes to grads[wOffset + i * outDim + :])
        val iChunk = (inDim + workerCount - 1) / workerCount
        val dwTasks = ArrayList<Callable<Unit>>(workerCount)
        var iStart = 0
        while (iStart < inDim) {
            val s = iStart
            val e = (iStart + iChunk).coerceAtMost(inDim)
            dwTasks.add(Callable { linearBackwardDwRange(x, dY, wOffset, tLen, s, e, outDim) })
            iStart = e
        }
        executor.invokeAll(dwTasks)
    }

    private fun linearBackwardDxRange(
        dY: FloatArray,
        wOffset: Int,
        dXOut: FloatArray,
        tStart: Int,
        tEnd: Int,
        inDim: Int,
        outDim: Int,
    ) {
        for (t in tStart until tEnd) {
            val dyBase = t * outDim
            val dxBase = t * inDim
            for (i in 0 until inDim) {
                val wRow = wOffset + i * outDim
                var acc = 0f
                for (o in 0 until outDim) {
                    acc += dY[dyBase + o] * params[wRow + o]
                }
                dXOut[dxBase + i] += acc
            }
        }
    }

    private fun linearBackwardDwRange(
        x: FloatArray,
        dY: FloatArray,
        wOffset: Int,
        tLen: Int,
        iStart: Int,
        iEnd: Int,
        outDim: Int,
    ) {
        val inDim = x.size / maxT
        for (i in iStart until iEnd) {
            val gRow = wOffset + i * outDim
            for (t in 0 until tLen) {
                val xVal = x[t * inDim + i]
                val dyBase = t * outDim
                for (o in 0 until outDim) {
                    grads[gRow + o] += xVal * dY[dyBase + o]
                }
            }
        }
    }

    private fun computeScheduledLr(baseLr: Float, step: Int, totalSteps: Int): Float {
        val warmup = (totalSteps / 15).coerceIn(5, 60)
        if (step < warmup) {
            return baseLr * ((step + 1).toFloat() / warmup.toFloat())
        }
        val progress = ((step - warmup).toFloat() / (totalSteps - warmup).coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
        val cosine = 0.5f * (1f + cos(PI * progress).toFloat())
        return baseLr * (0.12f + 0.88f * cosine)
    }

    override fun close() {
        executor.shutdownNow()
    }

    companion object {
        private const val GELU_C = 0.79788456f // sqrt(2 / PI)
        private const val GELU_A = 0.044715f

        private fun gelu(x: Float): Float {
            val s = GELU_C * (x + GELU_A * x * x * x)
            return 0.5f * x * (1f + tanh(s.toDouble()).toFloat())
        }

        private fun geluDeriv(x: Float): Float {
            val x2 = x * x
            val s = GELU_C * (x + GELU_A * x2 * x)
            val th = tanh(s.toDouble()).toFloat()
            val sech2 = 1f - th * th
            val ds = GELU_C * (1f + 3f * GELU_A * x2)
            return 0.5f * (1f + th) + 0.5f * x * sech2 * ds
        }
    }
}
