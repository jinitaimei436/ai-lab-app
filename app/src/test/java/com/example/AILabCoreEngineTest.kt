package com.example

import com.example.data.model.ChinchillaVolumeAnalyzer
import com.example.data.model.CorpusVolumeZone
import com.example.data.model.ModelPresets
import com.example.engine.corpus.CorpusModuleInput
import com.example.engine.corpus.CorpusModuleRule
import com.example.engine.corpus.CorpusPipelineConfig
import com.example.engine.corpus.CorpusPreprocessorEngine
import com.example.engine.corpus.CorpusSplitMode
import com.example.engine.corpus.HealthTipSeverity
import com.example.engine.corpus.TextCleaningConfig
import com.example.engine.gpt.MicroGptConfig
import com.example.engine.gpt.MicroGptModel
import com.example.engine.gpt.MicroTokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import kotlin.random.Random

class AILabCoreEngineTest {

    @Test
    fun corpusCleaner_handlesChinesePunctuationHtmlUrlsAndRegexRules() {
        val cleaner = CorpusPreprocessorEngine.ChineseTextCleaner(TextCleaningConfig(minChars = 5))
        val noisy = "<p>今天天气真好,温度3.14度,时间12:30!访问 https://example.com/a （本章完）求月票</p>"
        val cleaned = cleaner.clean(noisy)
        assertNotNull(cleaned)
        assertTrue(cleaned!!.contains("今天天气真好，温度3.14度，时间12:30！"))
        assertFalse(cleaned.contains("<p>"))
        assertFalse(cleaned.contains("https://"))
        assertFalse(cleaned.contains("本章完"))
        assertFalse(cleaned.contains("求月票"))

        val adDropped = cleaner.clean("欢迎免费阅读全文，加群123456领取福利！")
        assertNull(adDropped)
    }

    @Test
    fun corpusDecoder_detectsGbkAndUtf8Bom() {
        val sample = "床前明月光，疑是地上霜。"
        val gbkBytes = sample.toByteArray(Charset.forName("GBK"))
        val (decodedGbk, encName) = CorpusPreprocessorEngine.decodeBytesWithFallback(gbkBytes)
        assertEquals(sample, decodedGbk)
        assertTrue(encName.contains("GB", ignoreCase = true))

        val bomUtf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + sample.toByteArray(Charsets.UTF_8)
        val (decodedUtf8, _) = CorpusPreprocessorEngine.decodeBytesWithFallback(bomUtf8)
        assertEquals(sample, decodedUtf8)
    }

    @Test
    fun corpusPipeline_supportsMultiFormatAndPreventsTrainValLeakageOnUpsampling() {
        val wuxiaTxt = (1..10).joinToString("\n---\n") { i ->
            "江湖第${i}章：剑气纵横三万里，一剑光寒十九州。"
        }
        val chatJsonl = """
            {"question":"什么是注意力机制","answer":"让每个词动态关注上下文中最相关的信息"}
            {broken_json_line
            {"question":"什么是损失函数","answer":"衡量模型预测概率与真实答案之间的差距"}
            {"question":"什么是过拟合","answer":"语料太少导致模型死记硬背而失去泛化能力"}
            {"question":"什么是温度参数","answer":"控制采样概率分布的平滑程度与创造力"}
        """.trimIndent()
        val wikiCsv = """
            id,text
            1,"人工智能是研究如何让计算机模拟人类智能的学科。"
            2,"神经网络通过反向传播算法不断修正权重参数。"
        """.trimIndent()

        val result = CorpusPreprocessorEngine.runModularPipeline(
            modules = listOf(
                CorpusModuleInput(
                    id = "wuxia",
                    name = "武侠风格",
                    fileFormatHint = ".txt",
                    rawContent = wuxiaTxt,
                    rule = CorpusModuleRule(
                        tag = "[武侠]",
                        repeatFactor = 3.0f,
                        splitMode = CorpusSplitMode.SEPARATOR,
                        separator = "---",
                    ),
                ),
                CorpusModuleInput(
                    id = "chat",
                    name = "闲聊问答",
                    fileFormatHint = ".jsonl",
                    rawContent = chatJsonl,
                    rule = CorpusModuleRule(
                        tag = "[闲聊]",
                        repeatFactor = 2.0f,
                        template = "问：{question}\n答：{answer}",
                    ),
                ),
                CorpusModuleInput(
                    id = "wiki",
                    name = "百科",
                    fileFormatHint = ".csv",
                    rawContent = wikiCsv,
                    rule = CorpusModuleRule(
                        tag = "[百科]",
                        repeatFactor = 1.0f,
                        field = "text",
                    ),
                ),
            ),
            pipelineConfig = CorpusPipelineConfig(trainRatio = 0.80f, boundary = "===", seed = 42),
        )

        val trainBlocks = result.trainText.split("===").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val valBlocks = result.valText.split("===").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        assertTrue(trainBlocks.isNotEmpty())
        assertTrue(valBlocks.isNotEmpty())
        assertTrue("Train and Val blocks must be strictly disjoint!", trainBlocks.intersect(valBlocks).isEmpty())

        val chatStat = result.healthReport.moduleStats.first { it.id == "chat" }
        assertEquals(1, chatStat.badJsonlLines)
        assertEquals(4, chatStat.validEntryCount)

        assertTrue(result.healthReport.tips.any { it.severity == HealthTipSeverity.RISK })
    }

    @Test
    fun microGptConfig_exactParamCountMatchesModelPresetsBreakdown() {
        val vocab = 1200
        for (preset in ModelPresets.all) {
            val breakdown = ModelPresets.calculateParamBreakdown(
                vocabSize = vocab,
                dModel = preset.dModel,
                nLayers = preset.nLayers,
                contextLen = preset.contextLen,
            )
            val cfg = MicroGptConfig(
                vocabSize = vocab,
                dModel = preset.dModel,
                nLayers = preset.nLayers,
                nHeads = preset.nHeads,
                contextLen = preset.contextLen,
            )
            assertEquals("Exact param count mismatch for ${preset.id}", breakdown.totalParams, cfg.totalParams.toLong())
        }
    }

    @Test
    fun microGptModel_trainsReducesLossAndGeneratesTop5Candidates() {
        val sampleText = "春眠不觉晓，处处闻啼鸟。夜来风雨声，花落知多少。\n".repeat(12)
        val tokenizer = MicroTokenizer.buildFromLineProviders(
            lineProviders = listOf { consumer -> sampleText.lineSequence().forEach(consumer) },
            maxVocabSize = 128,
        )
        val restoredTokenizer = MicroTokenizer.fromJson(tokenizer.toJson())
        assertNotNull(restoredTokenizer)
        assertEquals(tokenizer.vocabSize, restoredTokenizer!!.vocabSize)

        val encoded = tokenizer.encodeString(sampleText)
        val seqLen = 16
        val cfg = MicroGptConfig(
            vocabSize = tokenizer.vocabSize,
            dModel = 32,
            nLayers = 2,
            nHeads = 2,
            contextLen = seqLen,
        )

        MicroGptModel(config = cfg, seed = 7L).use { model ->
            val input = IntArray(seqLen) { encoded[it] }
            val target = IntArray(seqLen) { encoded[it + 1] }

            val initialLoss = model.evaluateLoss(input, target, seqLen)
            assertTrue(initialLoss.isFinite() && initialLoss > 0f)

            var lastLoss = initialLoss
            for (step in 1..25) {
                val metrics = model.trainStep(
                    inputIds = input,
                    targetIds = target,
                    seqLen = seqLen,
                    baseLr = 8e-3f,
                    currentStep = step,
                    totalSteps = 25,
                )
                assertTrue(metrics.loss.isFinite())
                lastLoss = metrics.loss
            }
            assertTrue("Expected loss to decrease ($initialLoss -> $lastLoss)", lastLoss < initialLoss)

            val gen = model.generate(
                tokenizer = tokenizer,
                prompt = "春眠",
                maxNewTokens = 10,
                temperature = 0.8f,
                topK = 5,
                rng = Random(42),
            )
            assertEquals(10, gen.steps.size)
            assertTrue(gen.steps.all { it.topCandidates.isNotEmpty() && it.topCandidates.size <= 5 })
        }
    }

    @Test
    fun chinchillaAnalyzer_classifiesOverfitOptimalAndTooLongZones() {
        val modelParams = 1_000_000L
        assertEquals(
            CorpusVolumeZone.SEVERE_OVERFIT,
            ChinchillaVolumeAnalyzer.analyze(5_000L, modelParams).zone,
        )
        assertEquals(
            CorpusVolumeZone.STANDARD_OPTIMAL,
            ChinchillaVolumeAnalyzer.analyze(1_200_000L, modelParams).zone,
        )
        assertEquals(
            CorpusVolumeZone.EXCESSIVE_DURATION,
            ChinchillaVolumeAnalyzer.analyze(25_000_000L, modelParams).zone,
        )
    }
}
