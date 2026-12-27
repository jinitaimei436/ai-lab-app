package com.example.data.local

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Stores and loads compact binary Float32 checkpoint files for 1M–2M local models
 * inside app-private storage (filesDir/model_weights).
 */
class WeightStorageManager(context: Context) {

    private val weightsDir: File = File(context.filesDir, "model_weights").apply {
        if (!exists()) mkdirs()
    }

    fun weightFileFor(experimentId: String): File {
        val safeId = experimentId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(weightsDir, "$safeId.bin")
    }

    /**
     * Atomically writes a flat Float32 weight buffer to disk using a temp file swap.
     */
    fun saveWeights(experimentId: String, weights: FloatArray): String {
        val targetFile = weightFileFor(experimentId)
        val tmpFile = File(weightsDir, "${targetFile.name}.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmpFile), 65536)).use { out ->
            out.writeInt(MAGIC_HEADER)
            out.writeInt(FORMAT_VERSION)
            out.writeInt(weights.size)
            for (value in weights) {
                out.writeFloat(value)
            }
            out.flush()
        }
        if (targetFile.exists()) {
            targetFile.delete()
        }
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
        return targetFile.absolutePath
    }

    /**
     * Reads a previously saved Float32 checkpoint buffer, or returns null if missing/corrupt.
     */
    fun loadWeights(filePath: String): FloatArray? {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file), 65536)).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC_HEADER) return null
                val version = input.readInt()
                if (version != FORMAT_VERSION) return null
                val count = input.readInt()
                if (count <= 0 || count > MAX_ALLOWED_PARAMS) return null
                FloatArray(count) { input.readFloat() }
            }
        }.getOrNull()
    }

    fun deleteWeights(filePath: String) {
        if (filePath.isBlank()) return
        runCatching {
            val file = File(filePath)
            if (file.exists() && file.parentFile?.canonicalPath == weightsDir.canonicalPath) {
                file.delete()
            }
        }
    }

    fun fileSizeBytes(filePath: String): Long {
        if (filePath.isBlank()) return 0L
        val file = File(filePath)
        return if (file.exists() && file.isFile) file.length() else 0L
    }

    fun totalStorageBytes(): Long {
        return weightsDir.listFiles()
            ?.filter { it.isFile && it.extension == "bin" }
            ?.sumOf { it.length() }
            ?: 0L
    }

    companion object {
        private const val MAGIC_HEADER = 0x41494C42 // "AILB"
        private const val FORMAT_VERSION = 1
        private const val MAX_ALLOWED_PARAMS = 20_000_000
    }
}
