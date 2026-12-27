package com.example.data.local

import android.content.Context
import com.example.engine.corpus.CorpusPreprocessorEngine
import java.io.BufferedInputStream
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

data class ImportedCorpusStats(
    val filePath: String,
    val previewContent: String,
    val charCount: Int,
    val uniqueCharCount: Int,
    val detectedFormat: String,
    val detectedEncoding: String = "UTF-8",
)

/**
 * Manages local training corpus files inside app-private storage (filesDir/corpora),
 * supporting automatic Chinese encoding detection (UTF-8 / UTF-16 / GB18030 / GBK / Big5)
 * and format preservation (.txt / .md / .csv / .json / .jsonl) for modular preprocessing.
 */
class CorpusStorageManager(context: Context) {

    private val corporaDir: File = File(context.filesDir, "corpora").apply {
        if (!exists()) mkdirs()
    }

    fun importStream(
        corpusId: String,
        inputStream: InputStream,
        fileName: String,
    ): ImportedCorpusStats {
        val safeId = corpusId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val ext = CorpusPreprocessorEngine.normalizeFormatHint(fileName)
        val outFile = File(corporaDir, "$safeId$ext")

        val buffered = BufferedInputStream(inputStream, 65536)
        buffered.mark(IN_MEMORY_DECODE_LIMIT + 1024)

        val memBuf = ByteArrayOutputStream(32768)
        val chunk = ByteArray(16384)
        var exceededLimit = false
        var read = buffered.read(chunk)
        while (read != -1) {
            if (memBuf.size() + read > IN_MEMORY_DECODE_LIMIT) {
                exceededLimit = true
                break
            }
            memBuf.write(chunk, 0, read)
            read = buffered.read(chunk)
        }

        val detectedEncoding: String
        val uniqueChars = HashSet<Char>(4096)
        val preview = StringBuilder(PREVIEW_LIMIT + 64)
        var totalChars = 0

        if (!exceededLimit) {
            val (decoded, enc) = CorpusPreprocessorEngine.decodeBytesWithFallback(memBuf.toByteArray())
            detectedEncoding = enc
            val normalized = decoded.replace("\r\n", "\n").replace("\r", "\n")
            outFile.writeText(normalized, StandardCharsets.UTF_8)
            totalChars = normalized.length
            for (ch in normalized) {
                uniqueChars.add(ch)
            }
            preview.append(normalized.take(PREVIEW_LIMIT))
        } else {
            detectedEncoding = "UTF-8(流式)"
            buffered.reset()
            InputStreamReader(buffered, StandardCharsets.UTF_8).buffered(65536).use { reader ->
                BufferedWriter(OutputStreamWriter(FileOutputStream(outFile), StandardCharsets.UTF_8), 65536).use { writer ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        writer.write(line)
                        writer.newLine()
                        totalChars += line.length + 1
                        for (ch in line) uniqueChars.add(ch)
                        uniqueChars.add('\n')
                        if (preview.length < PREVIEW_LIMIT) {
                            val remaining = PREVIEW_LIMIT - preview.length
                            preview.append(line.take(remaining))
                            if (preview.length < PREVIEW_LIMIT) preview.append('\n')
                        }
                        line = reader.readLine()
                    }
                    writer.flush()
                }
            }
        }

        val formatLabel = when (ext) {
            ".jsonl" -> "JSONL 语料"
            ".json" -> "JSON 语料"
            ".csv" -> "CSV 语料"
            ".md" -> "Markdown 语料"
            else -> "TXT 语料"
        }

        return ImportedCorpusStats(
            filePath = outFile.absolutePath,
            previewContent = preview.toString().trim(),
            charCount = totalChars,
            uniqueCharCount = uniqueChars.size,
            detectedFormat = formatLabel,
            detectedEncoding = detectedEncoding,
        )
    }

    fun saveRawText(corpusId: String, rawText: String): String {
        val safeId = corpusId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(corporaDir, "$safeId.txt")
        outFile.writeText(rawText, StandardCharsets.UTF_8)
        return outFile.absolutePath
    }

    fun readFullText(corpus: CorpusEntity): String {
        if (corpus.filePath.isNotBlank()) {
            val file = File(corpus.filePath)
            if (file.exists() && file.isFile) {
                return runCatching { file.readText(StandardCharsets.UTF_8) }
                    .getOrDefault(corpus.content)
            }
        }
        return corpus.content
    }

    fun forEachLine(corpus: CorpusEntity, consumer: (String) -> Unit) {
        if (corpus.filePath.isNotBlank()) {
            val file = File(corpus.filePath)
            if (file.exists() && file.isFile) {
                file.bufferedReader(StandardCharsets.UTF_8).useLines { seq ->
                    seq.forEach(consumer)
                }
                return
            }
        }
        corpus.content.lineSequence().forEach(consumer)
    }

    fun deleteCorpusFile(filePath: String) {
        if (filePath.isBlank()) return
        runCatching {
            val file = File(filePath)
            if (file.exists() && file.parentFile?.canonicalPath == corporaDir.canonicalPath) {
                file.delete()
            }
        }
    }

    companion object {
        const val PREVIEW_LIMIT = 2400
        private const val IN_MEMORY_DECODE_LIMIT = 16 * 1024 * 1024
    }
}
