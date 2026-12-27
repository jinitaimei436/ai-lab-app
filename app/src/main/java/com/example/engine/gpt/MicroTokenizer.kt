package com.example.engine.gpt

/**
 * Compact character-level Chinese/multilingual tokenizer built dynamically from one or more
 * local training corpora. Keeps special tokens at indices 0..3 and caps vocab cleanly for
 * fast on-device 1M–2M training even on multi-million-character files.
 */
class MicroTokenizer(
    val idToChar: CharArray,
) {
    val vocabSize: Int get() = idToChar.size

    private val charToId: HashMap<Char, Int> = HashMap<Char, Int>(idToChar.size * 2).apply {
        for (i in SPECIAL_COUNT until idToChar.size) {
            put(idToChar[i], i)
        }
    }

    fun encodeString(text: String): IntArray {
        val out = IntArray(text.length)
        for (i in text.indices) {
            out[i] = charToId[text[i]] ?: UNK_ID
        }
        return out
    }

    fun decodeIds(ids: IntArray, start: Int = 0, length: Int = ids.size - start): String {
        val sb = StringBuilder(length.coerceAtLeast(0))
        val end = (start + length).coerceAtMost(ids.size)
        for (i in start.coerceAtLeast(0) until end) {
            val id = ids[i]
            if (id in SPECIAL_COUNT until idToChar.size) {
                sb.append(idToChar[id])
            }
        }
        return sb.toString()
    }

    fun tokenLabel(id: Int): String {
        return when (id) {
            PAD_ID -> "<PAD>"
            BOS_ID -> "<BOS>"
            EOS_ID -> "<EOS>"
            UNK_ID -> "<UNK>"
            else -> if (id in SPECIAL_COUNT until idToChar.size) {
                val ch = idToChar[id]
                when (ch) {
                    '\n' -> "↵"
                    ' ' -> "␣"
                    else -> ch.toString()
                }
            } else {
                "?"
            }
        }
    }

    fun toJson(): String {
        val sb = StringBuilder(idToChar.size * 6)
        sb.append('[')
        for (i in SPECIAL_COUNT until idToChar.size) {
            if (i > SPECIAL_COUNT) sb.append(',')
            sb.append(idToChar[i].code)
        }
        sb.append(']')
        return sb.toString()
    }

    companion object {
        const val PAD_ID = 0
        const val BOS_ID = 1
        const val EOS_ID = 2
        const val UNK_ID = 3
        const val SPECIAL_COUNT = 4
        const val DEFAULT_MAX_VOCAB = 2048

        fun buildFromLineProviders(
            lineProviders: List<((String) -> Unit) -> Unit>,
            maxVocabSize: Int = DEFAULT_MAX_VOCAB,
        ): MicroTokenizer {
            val freq = HashMap<Char, Int>(4096)
            for (provider in lineProviders) {
                provider { line ->
                    for (ch in line) {
                        freq[ch] = (freq[ch] ?: 0) + 1
                    }
                    freq['\n'] = (freq['\n'] ?: 0) + 1
                }
            }

            val cap = (maxVocabSize - SPECIAL_COUNT).coerceAtLeast(16)
            val topChars = freq.entries
                .sortedByDescending { it.value }
                .take(cap)
                .map { it.key }

            val arr = CharArray(SPECIAL_COUNT + topChars.size)
            arr[PAD_ID] = '\u0000'
            arr[BOS_ID] = '\u0001'
            arr[EOS_ID] = '\u0002'
            arr[UNK_ID] = '\u0003'
            topChars.forEachIndexed { idx, ch ->
                arr[SPECIAL_COUNT + idx] = ch
            }
            return MicroTokenizer(arr)
        }

        fun fromJson(json: String): MicroTokenizer? {
            val trimmed = json.trim()
            if (trimmed.length < 2 || trimmed.first() != '[' || trimmed.last() != ']') return null
            return runCatching {
                val inner = trimmed.substring(1, trimmed.length - 1).trim()
                val codes = if (inner.isEmpty()) {
                    emptyList()
                } else {
                    inner.split(',').map { it.trim().toInt() }
                }
                val chars = CharArray(SPECIAL_COUNT + codes.size)
                chars[PAD_ID] = '\u0000'
                chars[BOS_ID] = '\u0001'
                chars[EOS_ID] = '\u0002'
                chars[UNK_ID] = '\u0003'
                codes.forEachIndexed { idx, code ->
                    chars[SPECIAL_COUNT + idx] = code.toChar()
                }
                MicroTokenizer(chars)
            }.getOrNull()
        }
    }
}
