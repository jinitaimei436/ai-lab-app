package com.example.engine.corpus

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

enum class CorpusSplitMode(val label: String, val code: String) {
    BLANK_LINE("空行分段", "blank_line"),
    SEPARATOR("分隔符切分", "separator"),
    LINE("逐行切分", "line"),
    WHOLE("整篇保留", "whole"),
}

data class TextCleaningConfig(
    val removeUrls: Boolean = true,
    val removeHtml: Boolean = true,
    val normalizePunctuation: Boolean = true,
    val collapseBlankLines: Boolean = true,
    val minChars: Int = 8,
    val maxChars: Int = 0,
    val removePatterns: List<String> = DEFAULT_REMOVE_PATTERNS,
    val dropIfMatch: List<String> = DEFAULT_DROP_PATTERNS,
) {
    companion object {
        val DEFAULT_REMOVE_PATTERNS = listOf(
            "求月票|求推荐票|求订阅|求打赏",
            "（本章完）|\\(本章完\\)|本章完",
            "PS[:：].*$",
            "手机用户请访问.*",
        )
        val DEFAULT_DROP_PATTERNS = listOf(
            "加群\\d+",
            "免费阅读全文",
        )
    }
}

data class CorpusModuleRule(
    val tag: String = "",
    val repeatFactor: Float = 1.0f,
    val splitMode: CorpusSplitMode = CorpusSplitMode.BLANK_LINE,
    val separator: String = "---",
    val field: String = "",
    val template: String = "",
    val csvDelimiter: Char = ',',
)

data class CorpusPipelineConfig(
    val enabled: Boolean = true,
    val trainRatio: Float = 0.90f,
    val boundary: String = "===",
    val tagNewline: Boolean = true,
    val deduplicate: Boolean = true,
    val seed: Int = 42,
    val cleaning: TextCleaningConfig = TextCleaningConfig(),
)

data class CorpusModuleInput(
    val id: String,
    val name: String,
    val fileFormatHint: String,
    val rawContent: String,
    val rule: CorpusModuleRule,
)

enum class HealthTipSeverity {
    GOOD,
    WARNING,
    RISK,
}

data class CorpusHealthTip(
    val severity: HealthTipSeverity,
    val title: String,
    val detail: String,
)

data class ModuleAssemblyStat(
    val id: String,
    val name: String,
    val tag: String,
    val rawEntryCount: Int,
    val validEntryCount: Int,
    val trainEntries: Int,
    val valEntries: Int,
    val repeatFactor: Float,
    val finalChars: Int,
    val charSharePercent: Float,
    val badJsonlLines: Int = 0,
)

data class CorpusHealthReport(
    val moduleStats: List<ModuleAssemblyStat>,
    val totalBytes: Long,
    val trainBytes: Long,
    val valBytes: Long,
    val totalEntries: Int,
    val avgCharsPerEntry: Float,
    val totalChars: Int,
    val vocabSize: Int,
    val hanziVocabCount: Int,
    val rareCharCount: Int,
    val rareCharRatioPercent: Float,
    val tips: List<CorpusHealthTip>,
)

data class CorpusAssemblyResult(
    val trainText: String,
    val valText: String,
    val mixSummary: String,
    val healthReport: CorpusHealthReport,
)

object CorpusPreprocessorEngine {

    private val CANDIDATE_CHARSETS = listOf("UTF-8", "GB18030", "GBK", "Big5")

    private val RE_CONTROL_CHARS = Regex(
        "[\\x00-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f\\u200b-\\u200f\\u202a-\\u202e\\ufeff]",
    )
    private val RE_URL = Regex("(?:https?://|www\\.)[^\\s<>\"'\\u4e00-\\u9fff]+", RegexOption.IGNORE_CASE)
    private val RE_HTML_TAG = Regex("<[^>]+>")
    private val RE_MULTI_SPACES = Regex("[ \\t\\u3000]+")
    private val RE_MULTI_NEWLINES = Regex("\\n{3,}")
    private val RE_BLANK_LINE_SPLIT = Regex("\\n\\s*\\n+")
    private val RE_TEMPLATE_PLACEHOLDER = Regex("\\{([a-zA-Z0-9_\\u4e00-\\u9fff]+)\\}")

    private val PUNCT_RULES: List<Pair<Regex, String>> = listOf(
        Regex("(?<!\\d),(?!\\d)") to "，",
        Regex("(?<!\\d)\\.(?!\\d)") to "。",
        Regex("\\?") to "？",
        Regex("!") to "！",
        Regex("(?<!\\d):(?!\\d)") to "：",
        Regex(";") to "；",
        Regex("\\(") to "（",
        Regex("\\)") to "）",
    )

    fun decodeBytesWithFallback(raw: ByteArray): Pair<String, String> {
        if (raw.isEmpty()) return "" to "UTF-8"

        if (raw.size >= 2) {
            val b0 = raw[0].toInt() and 0xFF
            val b1 = raw[1].toInt() and 0xFF
            if ((b0 == 0xFF && b1 == 0xFE) || (b0 == 0xFE && b1 == 0xFF)) {
                runCatching {
                    val decoded = decodeStrict(raw, StandardCharsets.UTF_16)
                    return stripBom(decoded) to "UTF-16"
                }
            }
        }

        for (name in CANDIDATE_CHARSETS) {
            val charset = runCatching { Charset.forName(name) }.getOrNull() ?: continue
            val decoded = runCatching { decodeStrict(raw, charset) }.getOrNull()
            if (decoded != null) {
                return stripBom(decoded) to name
            }
        }

        return stripBom(String(raw, StandardCharsets.UTF_8)) to "UTF-8(容错)"
    }

    private fun decodeStrict(raw: ByteArray, charset: Charset): String {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return decoder.decode(ByteBuffer.wrap(raw)).toString()
    }

    private fun stripBom(text: String): String {
        return if (text.isNotEmpty() && text[0] == '\uFEFF') text.substring(1) else text
    }

    class ChineseTextCleaner(private val cfg: TextCleaningConfig) {
        private val removeRegexes: List<Regex> = compilePatterns(cfg.removePatterns)
        private val dropRegexes: List<Regex> = compilePatterns(cfg.dropIfMatch)

        private fun compilePatterns(patterns: List<String>): List<Regex> {
            return patterns.mapNotNull { pat ->
                val trimmed = pat.trim()
                if (trimmed.isEmpty()) null
                else runCatching { Regex(trimmed, RegexOption.MULTILINE) }.getOrNull()
            }
        }

        fun clean(input: String): String? {
            if (input.isEmpty()) return null
            var text = input.replace("\r\n", "\n").replace("\r", "\n")

            if (cfg.removeHtml) {
                text = unescapeHtmlEntities(text)
                text = RE_HTML_TAG.replace(text, "")
            }

            if (cfg.removeUrls) {
                text = RE_URL.replace(text, "")
            }

            text = RE_CONTROL_CHARS.replace(text, "")

            for (regex in removeRegexes) {
                text = regex.replace(text, "")
            }

            for (regex in dropRegexes) {
                if (regex.containsMatchIn(text)) return null
            }

            if (cfg.normalizePunctuation) {
                for ((regex, repl) in PUNCT_RULES) {
                    text = regex.replace(text, repl)
                }
            }

            val normalizedLines = text.split("\n").map { line ->
                RE_MULTI_SPACES.replace(line, " ").trim()
            }
            text = if (cfg.collapseBlankLines) {
                normalizedLines.filter { it.isNotEmpty() }.joinToString("\n")
            } else {
                RE_MULTI_NEWLINES.replace(normalizedLines.joinToString("\n"), "\n\n").trim()
            }

            val len = text.length
            if (len < cfg.minChars) return null
            if (cfg.maxChars > 0 && len > cfg.maxChars) return null
            return text
        }
    }

    fun unescapeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var out = text
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&hellip;", "…")
        out = Regex("&#(x?[0-9a-fA-F]+);").replace(out) { m ->
            val rawCode = m.groupValues[1]
            val codePoint = if (rawCode.startsWith("x", ignoreCase = true)) {
                rawCode.substring(1).toIntOrNull(16)
            } else {
                rawCode.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                m.value
            }
        }
        return out.replace("&amp;", "&")
    }

    fun parseEntries(
        content: String,
        formatHint: String,
        rule: CorpusModuleRule,
    ): Pair<List<String>, Int> {
        val ext = normalizeFormatHint(formatHint)
        return when (ext) {
            ".csv" -> parseCsv(content, rule) to 0
            ".json" -> parseJson(content, rule) to 0
            ".jsonl", ".ndjson" -> parseJsonl(content, rule)
            else -> parseTxtOrMd(content, rule) to 0
        }
    }

    fun normalizeFormatHint(hint: String): String {
        val lower = hint.lowercase().trim()
        return when {
            lower.endsWith(".jsonl") || lower.contains("jsonl") || lower.endsWith(".ndjson") -> ".jsonl"
            lower.endsWith(".json") || lower == "json" -> ".json"
            lower.endsWith(".csv") || lower.contains("csv") -> ".csv"
            lower.endsWith(".md") || lower.contains("markdown") -> ".md"
            else -> ".txt"
        }
    }

    fun parseTxtOrMd(content: String, rule: CorpusModuleRule): List<String> {
        val text = content.replace("\r\n", "\n").replace("\r", "\n")
        return when (rule.splitMode) {
            CorpusSplitMode.SEPARATOR -> {
                val sep = rule.separator.ifEmpty { "---" }
                text.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
            }
            CorpusSplitMode.LINE -> {
                text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            }
            CorpusSplitMode.WHOLE -> {
                val trimmed = text.trim()
                if (trimmed.isNotEmpty()) listOf(trimmed) else emptyList()
            }
            CorpusSplitMode.BLANK_LINE -> {
                RE_BLANK_LINE_SPLIT.split(text).map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
    }

    fun parseCsv(content: String, rule: CorpusModuleRule): List<String> {
        val rows = readCsvRows(content, rule.csvDelimiter)
        if (rows.size < 2) return emptyList()
        val headers = rows.first().map { it.trim() }
        val entries = ArrayList<String>(rows.size - 1)
        for (i in 1 until rows.size) {
            val cols = rows[i]
            val map = LinkedHashMap<String, Any?>(headers.size)
            for (c in headers.indices) {
                val h = headers[c]
                if (h.isNotEmpty()) {
                    map[h] = cols.getOrNull(c) ?: ""
                }
            }
            extractFromRecord(map, rule.field, rule.template)?.let { entries.add(it) }
        }
        return entries
    }

    private fun readCsvRows(content: String, delimiter: Char): List<List<String>> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = normalized.length

        while (i < n) {
            val ch = normalized[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && normalized[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow)
                        }
                        currentRow = ArrayList()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow)
            }
        }
        return rows
    }

    fun parseJson(content: String, rule: CorpusModuleRule): List<String> {
        val parsed = runCatching { SimpleJsonParser(content).parseValue() }.getOrNull() ?: return emptyList()
        val records: List<Any?> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                val wrapped = listOf("data", "items", "records", "list")
                    .firstNotNullOfOrNull { k -> parsed[k] as? List<*> }
                wrapped ?: listOf(parsed)
            }
            else -> emptyList()
        }
        return records.mapNotNull { extractFromRecord(it, rule.field, rule.template) }
    }

    fun parseJsonl(content: String, rule: CorpusModuleRule): Pair<List<String>, Int> {
        val entries = ArrayList<String>()
        var badLines = 0
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val rec = runCatching { SimpleJsonParser(line).parseValue() }.getOrNull()
            if (rec == null) {
                badLines++
                continue
            }
            extractFromRecord(rec, rule.field, rule.template)?.let { entries.add(it) }
        }
        return entries to badLines
    }

    fun extractFromRecord(
        record: Any?,
        field: String,
        template: String,
    ): String? {
        if (record == null) return null
        if (record is String) return record.takeIf { it.isNotBlank() }
        val map = record as? Map<*, *> ?: return null

        val cleanTemplate = template.trim()
        if (cleanTemplate.isNotEmpty()) {
            val matches = RE_TEMPLATE_PLACEHOLDER.findAll(cleanTemplate).toList()
            if (matches.isNotEmpty()) {
                val values = HashMap<String, String>()
                for (m in matches) {
                    val key = m.groupValues[1]
                    val rawVal = map[key]?.toString()?.trim().orEmpty()
                    if (rawVal.isEmpty()) return null
                    values[key] = rawVal
                }
                var formatted = cleanTemplate
                for ((k, v) in values) {
                    formatted = formatted.replace("{$k}", v)
                }
                return formatted.takeIf { it.isNotBlank() }
            }
        }

        val cleanField = field.trim()
        if (cleanField.isNotEmpty()) {
            return map[cleanField]?.toString()?.takeIf { it.isNotBlank() }
        }

        val q = map["question"]?.toString()?.trim().orEmpty()
        val a = map["answer"]?.toString()?.trim().orEmpty()
        if (q.isNotEmpty() && a.isNotEmpty()) {
            return "问：$q\n答：$a"
        }

        val inst = map["instruction"]?.toString()?.trim().orEmpty()
        val out = map["output"]?.toString()?.trim().orEmpty()
        if (inst.isNotEmpty() && out.isNotEmpty()) {
            val inp = map["input"]?.toString()?.trim().orEmpty()
            return if (inp.isNotEmpty()) "问：$inst $inp\n答：$out" else "问：$inst\n答：$out"
        }

        val prompt = map["prompt"]?.toString()?.trim().orEmpty()
        val completion = map["completion"]?.toString()?.trim().orEmpty()
        if (prompt.isNotEmpty() && completion.isNotEmpty()) {
            return "$prompt$completion"
        }

        for (key in listOf("text", "content", "body", "sentence", "prompt")) {
            val v = map[key]?.toString()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    fun runModularPipeline(
        modules: List<CorpusModuleInput>,
        pipelineConfig: CorpusPipelineConfig = CorpusPipelineConfig(),
    ): CorpusAssemblyResult {
        val rng = Random(pipelineConfig.seed)
        val trainRatio = pipelineConfig.trainRatio.coerceIn(0.05f, 0.99f)
        val boundary = pipelineConfig.boundary.trim()
        val cleaner = ChineseTextCleaner(pipelineConfig.cleaning)

        val trainPool = ArrayList<String>()
        val valPool = ArrayList<String>()
        val tempStats = ArrayList<ModuleAssemblyStat>()

        for (mod in modules) {
            val factor = mod.rule.repeatFactor.coerceIn(0.1f, 5.0f)
            val (rawEntries, badJsonl) = parseEntries(mod.rawContent, mod.fileFormatHint, mod.rule)

            var validEntries = if (pipelineConfig.enabled) {
                rawEntries.mapNotNull { cleaner.clean(it) }
            } else {
                rawEntries.map { it.trim() }.filter { it.isNotEmpty() }
            }

            if (validEntries.isEmpty() && rawEntries.isNotEmpty()) {
                validEntries = rawEntries.map { it.trim() }.filter { it.length >= 2 }
            }
            if (validEntries.isEmpty()) continue

            if (pipelineConfig.deduplicate) {
                validEntries = deduplicatePreserveOrder(validEntries)
            }

            val shuffled = validEntries.toMutableList()
            shuffled.shuffle(rng)

            val workingEntries: List<String>
            val trainFactor: Float
            if (factor < 1.0f) {
                workingEntries = applySampling(shuffled, factor, rng)
                trainFactor = 1.0f
            } else {
                workingEntries = shuffled
                trainFactor = factor
            }

            val modTrainRaw: List<String>
            val modValRaw: List<String>
            if (workingEntries.size <= 1) {
                modTrainRaw = workingEntries
                modValRaw = emptyList()
            } else {
                val splitIdx = (workingEntries.size * trainRatio).roundToInt()
                    .coerceIn(1, workingEntries.size - 1)
                modTrainRaw = workingEntries.subList(0, splitIdx)
                modValRaw = workingEntries.subList(splitIdx, workingEntries.size)
            }

            val modTrainSampled = if (trainFactor > 1.0f) {
                applySampling(modTrainRaw, trainFactor, rng)
            } else {
                modTrainRaw
            }

            val tag = mod.rule.tag.trim()
            val formattedTrain = modTrainSampled.map {
                formatEntry(it, tag, boundary, pipelineConfig.tagNewline)
            }
            val formattedVal = modValRaw.map {
                formatEntry(it, tag, boundary, pipelineConfig.tagNewline)
            }

            trainPool.addAll(formattedTrain)
            valPool.addAll(formattedVal)

            val finalChars = formattedTrain.sumOf { it.length } + formattedVal.sumOf { it.length }
            tempStats.add(
                ModuleAssemblyStat(
                    id = mod.id,
                    name = mod.name,
                    tag = tag,
                    rawEntryCount = rawEntries.size,
                    validEntryCount = validEntries.size,
                    trainEntries = formattedTrain.size,
                    valEntries = formattedVal.size,
                    repeatFactor = factor,
                    finalChars = finalChars,
                    charSharePercent = 0f,
                    badJsonlLines = badJsonl,
                ),
            )
        }

        trainPool.shuffle(rng)
        valPool.shuffle(rng)

        val trainText = if (trainPool.isNotEmpty()) trainPool.joinToString("\n") + "\n" else ""
        val valText = if (valPool.isNotEmpty()) valPool.joinToString("\n") + "\n" else ""

        val totalFinalChars = tempStats.sumOf { it.finalChars }.coerceAtLeast(1)
        val finalizedStats = tempStats.map { s ->
            s.copy(charSharePercent = (s.finalChars.toFloat() / totalFinalChars.toFloat()) * 100f)
        }

        val healthReport = buildHealthReport(
            moduleStats = finalizedStats,
            trainText = trainText,
            valText = valText,
        )

        val mixSummary = finalizedStats.joinToString(" + ") { s ->
            val tagPart = if (s.tag.isNotEmpty()) s.tag else ""
            "${s.name}$tagPart ${s.charSharePercent.roundToInt()}%"
        }

        return CorpusAssemblyResult(
            trainText = trainText,
            valText = valText,
            mixSummary = mixSummary,
            healthReport = healthReport,
        )
    }

    private fun buildHealthReport(
        moduleStats: List<ModuleAssemblyStat>,
        trainText: String,
        valText: String,
    ): CorpusHealthReport {
        val trainBytes = trainText.toByteArray(StandardCharsets.UTF_8).size.toLong()
        val valBytes = valText.toByteArray(StandardCharsets.UTF_8).size.toLong()
        val totalBytes = trainBytes + valBytes

        val charFreq = HashMap<Char, Int>(4096)
        for (ch in trainText) {
            charFreq[ch] = (charFreq[ch] ?: 0) + 1
        }
        for (ch in valText) {
            charFreq[ch] = (charFreq[ch] ?: 0) + 1
        }

        val totalChars = trainText.length + valText.length
        val vocabSize = charFreq.size
        val hanziCount = charFreq.keys.count { it in '\u4E00'..'\u9FFF' }
        val rareChars = charFreq.values.count { it == 1 }
        val rareRatio = if (vocabSize > 0) (rareChars.toFloat() / vocabSize.toFloat()) * 100f else 0f

        val totalEntries = moduleStats.sumOf { it.trainEntries + it.valEntries }
        val avgLen = if (totalEntries > 0) totalChars.toFloat() / totalEntries.toFloat() else 0f

        val tips = ArrayList<CorpusHealthTip>()

        if (totalBytes < 200L * 1024L) {
            tips.add(
                CorpusHealthTip(
                    severity = HealthTipSeverity.RISK,
                    title = "过拟合风险：语料总体积偏小（${formatByteSize(totalBytes)} < 200 KB）",
                    detail = "1M–2M 模型参数容量远大于当前文本量，极易死记硬背。建议批量导入更多底座语料，或控制训练步数避免过拟合。",
                ),
            )
        } else if (totalBytes > 20L * 1024L * 1024L) {
            tips.add(
                CorpusHealthTip(
                    severity = HealthTipSeverity.WARNING,
                    title = "容量与时长提醒：语料达 ${formatByteSize(totalBytes)}（> 20 MB）",
                    detail = "手机端 1M–2M 参数小模型容量有限且遍历一轮耗时较长。可适当提高核心风格模块的采样倍率，或分段训练。",
                ),
            )
        }

        if (vocabSize > 4500) {
            tips.add(
                CorpusHealthTip(
                    severity = HealthTipSeverity.WARNING,
                    title = "词表偏大：检测到 $vocabSize 个唯一字符（> 4,500）",
                    detail = "Embedding 层会消耗大量参数预算（训练器将自动按高频保留前 2,048 字）。建议开启全角标点统一，并清洗生僻字与杂乱外文符号。",
                ),
            )
        }

        if (rareRatio > 20.0f && vocabSize >= 50) {
            tips.add(
                CorpusHealthTip(
                    severity = HealthTipSeverity.WARNING,
                    title = "冷僻字占比偏高：${String.format("%.1f%%", rareRatio)} 字符仅出现 1 次",
                    detail = "共有 $rareChars 个字符在全部语料中只出现一次，建议检查是否混入生僻字、乱码或未清理的特殊符号。",
                ),
            )
        }

        if (moduleStats.size >= 2) {
            val dominant = moduleStats.maxByOrNull { it.charSharePercent }
            if (dominant != null && dominant.charSharePercent > 85.0f) {
                tips.add(
                    CorpusHealthTip(
                        severity = HealthTipSeverity.WARNING,
                        title = "模块配比失衡：「${dominant.name}」占总字符 ${String.format("%.1f%%", dominant.charSharePercent)}",
                        detail = "其他小体量风格模块容易被底座淹没，建议调高小模块的采样倍率（如 ×2.0 或 ×3.0）。",
                    ),
                )
            }
        }

        if (tips.isEmpty()) {
            tips.add(
                CorpusHealthTip(
                    severity = HealthTipSeverity.GOOD,
                    title = "体检通过：语料规模、词表分布与模块配比健康",
                    detail = "已完成深度清洗、防泄漏训练/验证切分与全局随机打乱，可直接送入 1M–2M 本地 GPT 模型训练。",
                ),
            )
        }

        return CorpusHealthReport(
            moduleStats = moduleStats,
            totalBytes = totalBytes,
            trainBytes = trainBytes,
            valBytes = valBytes,
            totalEntries = totalEntries,
            avgCharsPerEntry = avgLen,
            totalChars = totalChars,
            vocabSize = vocabSize,
            hanziVocabCount = hanziCount,
            rareCharCount = rareChars,
            rareCharRatioPercent = rareRatio,
            tips = tips,
        )
    }

    private fun deduplicatePreserveOrder(entries: List<String>): List<String> {
        val seen = HashSet<String>(entries.size)
        val unique = ArrayList<String>(entries.size)
        for (item in entries) {
            if (seen.add(item)) unique.add(item)
        }
        return unique
    }

    private fun applySampling(entries: List<String>, factor: Float, rng: Random): List<String> {
        if (entries.isEmpty() || factor <= 0f) return emptyList()
        if (abs(factor - 1.0f) < 1e-4f) return entries.toList()

        val whole = factor.toInt()
        val frac = factor - whole
        val result = ArrayList<String>((entries.size * factor).roundToInt().coerceAtLeast(1))
        repeat(whole) { result.addAll(entries) }
        if (frac > 1e-4f) {
            val extraCount = (entries.size * frac).roundToInt().coerceIn(0, entries.size)
            if (extraCount > 0) {
                val copy = entries.toMutableList()
                copy.shuffle(rng)
                result.addAll(copy.subList(0, extraCount))
            }
        }
        return result
    }

    private fun formatEntry(text: String, tag: String, boundary: String, tagNewline: Boolean): String {
        val body = if (tag.isNotEmpty()) {
            if (tagNewline) "$tag\n$text" else "$tag$text"
        } else {
            text
        }
        return if (boundary.isNotEmpty()) "$body\n$boundary" else body
    }

    fun formatByteSize(numBytes: Long): String {
        return when {
            numBytes < 1024L -> "$numBytes B"
            numBytes < 1024L * 1024L -> String.format("%.2f KB", numBytes / 1024.0)
            else -> String.format("%.2f MB", numBytes / (1024.0 * 1024.0))
        }
    }

    private class SimpleJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected EOF")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '$c' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') error("Expected key string at $pos")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at $pos")
                pos++
                map[key] = parseValue()
                skipWhitespace()
                if (pos >= src.length) error("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) error("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Incomplete unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expectLiteral(lit: String) {
            if (!src.startsWith(lit, pos)) error("Expected $lit at $pos")
            pos += lit.length
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos] <= ' ') pos++
        }
    }
}
