package com.example.engine

import android.content.res.AssetManager
import android.os.Build
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.llamatik.library.platform.LlamaBridge
import com.llamatik.library.platform.WhisperBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "LocalInferenceBridge"

/**
 * Thread-safe native runtime adapter supporting:
 * 1. Whisper.cpp (Llamatik WhisperBridge) for GGML speech models
 * 2. NVIDIA Parakeet TDT 0.6B (sherpa-onnx OfflineRecognizer, nemo_transducer) for ONNX speech models
 * 3. Llama.cpp (Llamatik LlamaBridge) for 2B–4B GGUF language models
 *
 * Native libraries are bundled for arm64-v8a, armeabi-v7a, x86, and x86_64.
 */
class LocalInferenceBridge {

    private val whisperMutex = Mutex()
    private val parakeetMutex = Mutex()
    private val llamaMutex = Mutex()

    @Volatile
    private var loadedWhisperPath: String? = null

    @Volatile
    private var loadedParakeetDir: String? = null

    @Volatile
    private var parakeetRecognizer: OfflineRecognizer? = null

    @Volatile
    private var loadedLlamaPath: String? = null

    private fun supportsLlamatikRuntime(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    // =========================================================================
    // 1. WHISPER.CPP (Direct Llamatik WhisperBridge)
    // =========================================================================

    suspend fun loadWhisperModel(modelFilePath: String): Result<Unit> = whisperMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(modelFilePath)
                require(file.exists() && file.length() > 1024L) {
                    "Whisper model file is missing or incomplete."
                }
                if (!supportsLlamatikRuntime()) {
                    throw IllegalStateException(
                        "Local Whisper.cpp requires Android 8.0+ (detected API ${Build.VERSION.SDK_INT}). Switch Voice to Cloud BYO in Settings."
                    )
                }
                if (loadedWhisperPath == file.absolutePath) return@runCatching
                if (loadedWhisperPath != null) {
                    runCatching { WhisperBridge.release() }
                    loadedWhisperPath = null
                }
                val ok = WhisperBridge.initModel(file.absolutePath)
                if (!ok) {
                    throw IllegalStateException("Whisper runtime failed to initialize ${file.name}. Ensure enough free RAM.")
                }
                loadedWhisperPath = file.absolutePath
            }.recoverCatching { err ->
                val root = err.cause ?: err
                Log.e(TAG, "Failed to load Whisper model", root)
                if (root is UnsatisfiedLinkError) {
                    throw IllegalStateException(
                        "Native whisper.cpp binary could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch Voice to Cloud BYO."
                    )
                }
                throw root
            }
        }
    }

    suspend fun transcribeWavFile(wavPath: String, language: String = "en"): Result<String> =
        whisperMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    require(!loadedWhisperPath.isNullOrBlank()) {
                        "No Whisper model is currently loaded into RAM."
                    }
                    WhisperBridge.transcribeWav(
                        wavPath = wavPath,
                        language = language,
                        initialPrompt = null
                    ).trim()
                }.recoverCatching { err ->
                    val root = err.cause ?: err
                    Log.e(TAG, "Whisper transcription failed", root)
                    throw root
                }
            }
        }

    suspend fun unloadWhisperModel() = whisperMutex.withLock {
        withContext(Dispatchers.IO) {
            if (loadedWhisperPath != null) {
                runCatching { WhisperBridge.release() }
                loadedWhisperPath = null
            }
        }
    }

    // =========================================================================
    // 2. NVIDIA PARAKEET TDT 0.6B (sherpa-onnx OfflineRecognizer)
    // =========================================================================

    suspend fun loadParakeetModel(modelDirPath: String): Result<Unit> = parakeetMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(modelDirPath)
                require(dir.exists() && dir.isDirectory) {
                    "Parakeet ONNX folder not found. Re-download Parakeet TDT 0.6B in Settings → Local Models."
                }
                val files = dir.listFiles()?.toList().orEmpty()
                val encoder = files.firstOrNull { it.name.startsWith("encoder") && it.name.endsWith(".onnx") }
                    ?: throw IllegalStateException("Missing encoder*.onnx inside Parakeet folder.")
                val decoder = files.firstOrNull { it.name.startsWith("decoder") && it.name.endsWith(".onnx") }
                    ?: throw IllegalStateException("Missing decoder*.onnx inside Parakeet folder.")
                val joiner = files.firstOrNull { it.name.startsWith("joiner") && it.name.endsWith(".onnx") }
                    ?: throw IllegalStateException("Missing joiner*.onnx inside Parakeet folder.")
                val tokens = files.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) }
                    ?: throw IllegalStateException("Missing tokens.txt inside Parakeet folder.")

                runCatching { parakeetRecognizer?.release() }
                parakeetRecognizer = null
                loadedParakeetDir = null

                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val transducerConfig = OfflineTransducerModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    joiner = joiner.absolutePath
                )
                val modelConfig = OfflineModelConfig(
                    transducer = transducerConfig,
                    tokens = tokens.absolutePath,
                    numThreads = threads,
                    debug = false,
                    provider = "cpu",
                    modelType = "nemo_transducer"
                )
                val featConfig = FeatureConfig(
                    sampleRate = 16000,
                    featureDim = 80
                )
                val recognizerConfig = OfflineRecognizerConfig(
                    featConfig = featConfig,
                    modelConfig = modelConfig,
                    decodingMethod = "greedy_search"
                )

                val assetMgr: AssetManager? = null
                val recognizer = OfflineRecognizer(assetManager = assetMgr, config = recognizerConfig)
                parakeetRecognizer = recognizer
                loadedParakeetDir = dir.absolutePath
            }.recoverCatching { err ->
                val root = err.cause ?: err
                Log.e(TAG, "Failed to load Parakeet ONNX model", root)
                if (root is UnsatisfiedLinkError) {
                    throw IllegalStateException(
                        "Native sherpa-onnx runtime could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch Voice to Cloud BYO."
                    )
                }
                throw root
            }
        }
    }

    suspend fun transcribeWavWithParakeet(wavPath: String): Result<String> = parakeetMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val recognizer = parakeetRecognizer
                    ?: throw IllegalStateException("Parakeet ONNX recognizer is not loaded.")
                val samples = read16kMonoWavAsFloats(File(wavPath))
                if (samples.isEmpty()) return@runCatching ""

                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(samples, 16000)
                    recognizer.decode(stream)
                    val result = recognizer.getResult(stream)
                    result.text.trim()
                } finally {
                    runCatching { stream.release() }
                }
            }.recoverCatching { err ->
                val root = err.cause ?: err
                Log.e(TAG, "Parakeet transcription failed", root)
                throw root
            }
        }
    }

    suspend fun unloadParakeetModel() = parakeetMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching { parakeetRecognizer?.release() }
            parakeetRecognizer = null
            loadedParakeetDir = null
        }
    }

    /**
     * Reads a 16-bit PCM mono WAV file (skipping the 44-byte header) into normalized floats [-1.0, 1.0].
     */
    private fun read16kMonoWavAsFloats(wavFile: File): FloatArray {
        if (!wavFile.exists() || wavFile.length() <= 44L) return FloatArray(0)
        val rawBytes = FileInputStream(wavFile).use { fis ->
            val skipped = fis.skip(44L)
            if (skipped < 44L) return FloatArray(0)
            fis.readBytes()
        }
        val sampleCount = rawBytes.size / 2
        if (sampleCount <= 0) return FloatArray(0)
        val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
        val floats = FloatArray(sampleCount)
        for (i in 0 until sampleCount) {
            floats[i] = buf.short.toFloat() / 32768.0f
        }
        return floats
    }

    // =========================================================================
    // 3. LLAMA.CPP (Direct Llamatik LlamaBridge)
    // =========================================================================

    suspend fun loadLlamaModel(modelFilePath: String): Result<Unit> = llamaMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(modelFilePath)
                require(file.exists() && file.length() > 1024L) {
                    "GGUF model file is missing or incomplete."
                }
                if (!supportsLlamatikRuntime()) {
                    throw IllegalStateException(
                        "Local llama.cpp requires Android 8.0+ (detected API ${Build.VERSION.SDK_INT}). Switch LLM to Cloud BYO in Settings."
                    )
                }
                if (loadedLlamaPath == file.absolutePath) return@runCatching
                if (loadedLlamaPath != null) {
                    runCatching { LlamaBridge.shutdown() }
                    loadedLlamaPath = null
                }
                val ok = LlamaBridge.initGenerateModel(file.absolutePath)
                if (!ok) {
                    throw IllegalStateException("llama.cpp failed to load ${file.name}. Ensure sufficient free RAM.")
                }
                loadedLlamaPath = file.absolutePath
            }.recoverCatching { err ->
                val root = err.cause ?: err
                Log.e(TAG, "Failed to load Llama GGUF model", root)
                if (root is UnsatisfiedLinkError) {
                    throw IllegalStateException(
                        "Native llama.cpp binary could not load on CPU ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). Switch LLM to Cloud BYO."
                    )
                }
                throw root
            }
        }
    }

    suspend fun generateLlamaCompletion(prompt: String): Result<String> = llamaMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(!loadedLlamaPath.isNullOrBlank()) {
                    "No local GGUF LLM is currently loaded into RAM."
                }
                val output = LlamaBridge.generate(prompt).trim()
                if (output.isBlank()) {
                    throw IllegalStateException("Local LLM returned an empty response.")
                }
                output
            }.recoverCatching { err ->
                val root = err.cause ?: err
                Log.e(TAG, "Local LLM generation failed", root)
                throw root
            }
        }
    }

    suspend fun unloadLlamaModel() = llamaMutex.withLock {
        withContext(Dispatchers.IO) {
            if (loadedLlamaPath != null) {
                runCatching { LlamaBridge.shutdown() }
                loadedLlamaPath = null
            }
        }
    }

    fun isWhisperLoaded(): Boolean = !loadedWhisperPath.isNullOrBlank()
    fun isParakeetLoaded(): Boolean = parakeetRecognizer != null
    fun isLlamaLoaded(): Boolean = !loadedLlamaPath.isNullOrBlank()
}
