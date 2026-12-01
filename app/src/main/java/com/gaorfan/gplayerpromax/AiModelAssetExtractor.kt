package com.gaorfan.gplayerpromax

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * Extracts bundled offline AI models (`assets/ai_models/...`) once into app internal storage
 * (`filesDir/ai_models_v7/...`) using atomic temp-rename so Sherpa-ONNX & ONNX Runtime can
 * `mmap()` models directly from disk with zero duplicate RAM allocation and fast subsequent starts.
 */
internal object AiModelAssetExtractor {

    private const val ASSET_ROOT = "ai_models"
    private const val EXTRACT_DIR = "ai_models_v7"
    private val extractLock = Any()

    fun modelRootDir(context: Context): File =
        File(context.applicationContext.filesDir, EXTRACT_DIR)

    /** Ensures all files under `assets/ai_models/<relativeDir>` are extracted atomically. */
    fun ensureDirExtracted(context: Context, relativeDir: String, requiredFiles: List<String>): File? {
        val targetDir = File(modelRootDir(context), relativeDir)
        if (requiredFiles.all { isValidExtracted(File(targetDir, it)) }) {
            return targetDir
        }
        synchronized(extractLock) {
            if (requiredFiles.all { isValidExtracted(File(targetDir, it)) }) {
                return targetDir
            }
            if (!targetDir.isDirectory && !targetDir.mkdirs()) return null
            val assets = context.applicationContext.assets
            for (name in requiredFiles) {
                val dest = File(targetDir, name)
                if (isValidExtracted(dest)) continue
                val assetPath = "$ASSET_ROOT/$relativeDir/$name"
                val tmp = File(targetDir, "$name.extracting")
                try {
                    assets.open(assetPath).use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(128 * 1024)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    }
                    if (tmp.length() <= 0L) {
                        tmp.delete()
                        return null
                    }
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        tmp.delete()
                        return null
                    }
                } catch (_: Throwable) {
                    runCatching { tmp.delete() }
                    return null
                }
            }
            return if (requiredFiles.all { isValidExtracted(File(targetDir, it)) }) targetDir else null
        }
    }

    /** Checks whether a bundled asset exists in the APK without copying it yet. */
    fun isAssetBundled(context: Context, relativePath: String): Boolean {
        return runCatching {
            context.applicationContext.assets.open("$ASSET_ROOT/$relativePath").use { true }
        }.getOrDefault(false)
    }

    private fun isValidExtracted(file: File): Boolean = file.isFile && file.length() > 16L
}
