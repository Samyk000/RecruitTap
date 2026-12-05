package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.domain.ModelDownloadGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "ModelDownloadManager"

class ModelDownloadManager(
    private val context: Context,
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository
) : ModelDownloadGateway {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    private fun safeModelFile(modelId: String, extension: String): File {
        val cleanId = modelId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val resolved = File(modelsDir, "$cleanId.$extension").canonicalFile
        val base = modelsDir.canonicalFile
        require(resolved.path.startsWith(base.path + File.separator)) {
            "Invalid model storage path"
        }
        return resolved
    }

    private fun safeExtractDir(modelId: String): File {
        val cleanId = modelId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val resolved = File(modelsDir, "${cleanId}_onnx").canonicalFile
        val base = modelsDir.canonicalFile
        require(resolved.path.startsWith(base.path + File.separator)) {
            "Invalid extract path"
        }
        return resolved
    }

    private fun extensionForKind(kind: String): String = when (kind) {
        ModelKind.WHISPER_GGML -> "bin"
        ModelKind.PARAKEET_ONNX -> "tar.bz2"
        else -> "gguf"
    }

    /**
     * Dispatches download to the Android Foreground Service so live progress
     * appears in the status bar and survives app minimization.
     */
    override fun startOrResumeDownload(model: LocalModelEntity) {
        if (activeJobs[model.id]?.isActive == true) return
        ModelDownloadForegroundService.startDownload(context, model.id, model.name)
    }

    override fun pauseDownload(modelId: String) {
        cancelActiveJob(modelId)
        ModelDownloadForegroundService.pauseDownload(context, modelId)
    }

    fun cancelActiveJob(modelId: String) {
        activeJobs.remove(modelId)?.cancel()
    }

    /**
     * Executes the resumable HTTP Range download, SHA-256 + header check,
     * automatic Parakeet .tar.bz2 extraction, and auto-selection if first of kind.
     */
    suspend fun executeDownload(
        model: LocalModelEntity,
        onProgress: (downloaded: Long, total: Long, phase: String, indeterminate: Boolean) -> Unit,
        onFinished: (success: Boolean, message: String?) -> Unit
    ) {
        if (activeJobs[model.id]?.isActive == true) return

        val ext = extensionForKind(model.kind)
        val finalFile = safeModelFile(model.id, ext)
        val partFile = File(finalFile.parentFile, "${finalFile.name}.part")

        val job = scope.launch {
            try {
                if (!model.downloadUrl.startsWith("https://")) {
                    throw IllegalArgumentException("Model downloads must use HTTPS.")
                }

                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                var totalBytes = model.sizeBytes
                val remainingBytes = (totalBytes - existingBytes).coerceAtLeast(0L)
                val extraExtractionHeadroom = if (model.kind == ModelKind.PARAKEET_ONNX) {
                    (totalBytes * 1.4).toLong()
                } else {
                    64L * 1024L * 1024L
                }
                val requiredFree = remainingBytes + extraExtractionHeadroom
                val availableBytes = runCatching { StatFs(modelsDir.absolutePath).availableBytes }
                    .getOrDefault(Long.MAX_VALUE)
                if (totalBytes > 0L && availableBytes < requiredFree) {
                    val needMb = (requiredFree / (1024L * 1024L)).coerceAtLeast(1L)
                    throw IllegalStateException(
                        "Not enough free storage to download ${model.name} (need ~$needMb MB available)."
                    )
                }
                repository.updateModelProgress(model.id, ModelStatus.DOWNLOADING, existingBytes, null)
                onProgress(existingBytes, totalBytes, "Connecting…", totalBytes <= 0L)

                val reqBuilder = Request.Builder().url(model.downloadUrl)
                if (existingBytes > 0L) {
                    reqBuilder.addHeader("Range", "bytes=$existingBytes-")
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    val isPartial = response.code == 206
                    if (!response.isSuccessful && !isPartial) {
                        throw IllegalStateException("Download failed (HTTP ${response.code})")
                    }

                    val body = response.body ?: throw IllegalStateException("Empty download stream")
                    val appendMode = isPartial && existingBytes > 0L
                    var downloaded = if (appendMode) existingBytes else 0L
                    val contentLen = body.contentLength()
                    if (contentLen > 0L) {
                        totalBytes = contentLen + if (appendMode) existingBytes else 0L
                        if (totalBytes != model.sizeBytes) {
                            repository.upsertModel(
                                model.copy(
                                    sizeBytes = totalBytes,
                                    status = ModelStatus.DOWNLOADING,
                                    downloadedBytes = downloaded,
                                    errorMessage = null
                                )
                            )
                        }
                    }

                    var lastEmitTime = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, appendMode).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 400L) {
                                    lastEmitTime = now
                                    repository.updateModelProgress(
                                        model.id,
                                        ModelStatus.DOWNLOADING,
                                        downloaded,
                                        null
                                    )
                                    onProgress(downloaded, totalBytes, "Downloading…", false)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isActive) {
                        repository.updateModelProgress(model.id, ModelStatus.PAUSED, downloaded, null)
                        onFinished(false, null)
                        return@launch
                    }

                    // Verify SHA-256 and file magic header
                    repository.updateModelProgress(model.id, ModelStatus.VERIFYING, downloaded, null)
                    onProgress(downloaded, totalBytes, "Verifying integrity…", true)

                    val computedSha = computeSha256(partFile)
                    val headerValid = verifyModelHeader(partFile, model.kind)
                    val hashMatches = model.expectedSha256.isBlank() ||
                        computedSha.equals(model.expectedSha256, ignoreCase = true)

                    if (!headerValid || !hashMatches) {
                        partFile.delete()
                        val reason = if (!headerValid) {
                            "Downloaded file failed ${model.kind} binary header check."
                        } else {
                            "SHA-256 checksum mismatch."
                        }
                        repository.markModelComplete(
                            id = model.id,
                            status = ModelStatus.FAILED,
                            filePath = null,
                            bytes = 0L,
                            verified = false,
                            error = reason
                        )
                        onFinished(false, reason)
                        return@launch
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    val finalSize = finalFile.length()
                    var storedPath = finalFile.absolutePath

                    // Extract Parakeet .tar.bz2 ONNX bundle into confined app-internal folder
                    if (model.kind == ModelKind.PARAKEET_ONNX && finalFile.name.endsWith(".tar.bz2")) {
                        onProgress(downloaded, totalBytes, "Extracting ONNX model files…", true)
                        val extractRoot = safeExtractDir(model.id)
                        val modelFolder = extractTarBz2Bundle(finalFile, extractRoot)
                        storedPath = modelFolder.absolutePath
                        // Free space by removing compressed tarball once verified extraction succeeded
                        runCatching { finalFile.delete() }
                    }

                    val updated = model.copy(
                        localFilePath = storedPath,
                        expectedSha256 = computedSha,
                        sizeBytes = finalSize,
                        downloadedBytes = finalSize,
                        status = ModelStatus.READY,
                        checksumVerified = true,
                        errorMessage = null
                    )
                    repository.upsertModel(updated)
                    autoSelectIfNeeded(updated)
                    onFinished(true, "Ready for offline use.")
                }
            } catch (ce: CancellationException) {
                val partialSize = if (partFile.exists()) partFile.length() else 0L
                repository.updateModelProgress(model.id, ModelStatus.PAUSED, partialSize, null)
                onFinished(false, null)
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Model download error for ${model.id}", e)
                val partialSize = if (partFile.exists()) partFile.length() else 0L
                val msg = e.localizedMessage ?: "Download interrupted"
                repository.updateModelProgress(model.id, ModelStatus.FAILED, partialSize, msg)
                onFinished(false, msg)
            } finally {
                activeJobs.remove(model.id)
            }
        }
        activeJobs[model.id] = job
        job.join()
    }

    private suspend fun autoSelectIfNeeded(model: LocalModelEntity) {
        val current = settingsRepository.getCurrentSettings()
        when (model.kind) {
            ModelKind.PARAKEET_ONNX, ModelKind.WHISPER_GGML -> {
                if (current.selectedLocalVoiceModelId.isBlank()) {
                    settingsRepository.setSelectedLocalVoiceModelId(model.id)
                }
            }
            ModelKind.LLM_GGUF -> {
                if (current.selectedLocalLlmModelId.isBlank()) {
                    settingsRepository.setSelectedLocalLlmModelId(model.id)
                }
            }
        }
    }

    /**
     * Safely extracts a .tar.bz2 Parakeet archive with zip-slip canonical path verification.
     * Returns the folder containing encoder/decoder/joiner .onnx and tokens.txt.
     */
    fun extractTarBz2Bundle(archiveFile: File, targetDir: File): File {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalFile

        FileInputStream(archiveFile).use { fis ->
            BufferedInputStream(fis, 64 * 1024).use { bis ->
                BZip2CompressorInputStream(bis).use { bzIn ->
                    TarArchiveInputStream(bzIn).use { tarIn ->
                        var entry = tarIn.nextEntry
                        while (entry != null) {
                            val outFile = File(canonicalRoot, entry.name).canonicalFile
                            require(
                                outFile.path == canonicalRoot.path ||
                                    outFile.path.startsWith(canonicalRoot.path + File.separator)
                            ) {
                                "Blocked unsafe archive entry: ${entry.name}"
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    tarIn.copyTo(fos, 64 * 1024)
                                }
                            }
                            entry = tarIn.nextEntry
                        }
                    }
                }
            }
        }

        // Locate the directory actually containing tokens.txt + *.onnx files
        val tokensFile = canonicalRoot.walkTopDown()
            .firstOrNull { it.isFile && it.name.equals("tokens.txt", ignoreCase = true) }
            ?: throw IllegalStateException("Extracted Parakeet archive is missing tokens.txt.")
        return tokensFile.parentFile ?: canonicalRoot
    }

    override suspend fun deleteModelFile(model: LocalModelEntity) = withContext(Dispatchers.IO) {
        pauseDownload(model.id)
        val ext = extensionForKind(model.kind)
        val defaultFile = safeModelFile(model.id, ext)
        val partFile = File(defaultFile.parentFile, "${defaultFile.name}.part")
        val extractDir = safeExtractDir(model.id)

        model.localFilePath?.let { path ->
            val f = File(path)
            runCatching { if (f.isDirectory) f.deleteRecursively() else f.delete() }
        }
        runCatching { defaultFile.delete() }
        runCatching { partFile.delete() }
        runCatching { if (extractDir.exists()) extractDir.deleteRecursively() }

        val current = settingsRepository.getCurrentSettings()
        if (current.selectedLocalVoiceModelId == model.id) {
            settingsRepository.setSelectedLocalVoiceModelId("")
        }
        if (current.selectedLocalLlmModelId == model.id) {
            settingsRepository.setSelectedLocalLlmModelId("")
        }

        if (model.id.startsWith("custom-")) {
            repository.deleteCustomModelRecord(model.id)
        } else {
            repository.markModelComplete(
                id = model.id,
                status = ModelStatus.NOT_DOWNLOADED,
                filePath = null,
                bytes = 0L,
                verified = false,
                error = null
            )
        }
    }

    /**
     * Imports an existing .bin (Whisper GGML), .tar.bz2 (Parakeet ONNX), or .gguf (Llama.cpp) file via SAF OpenDocument.
     */
    override suspend fun importLocalModelUri(uri: Uri): Result<LocalModelEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "imported_model_${System.currentTimeMillis()}.gguf"
            val lower = displayName.lowercase()
            val kind = when {
                lower.endsWith(".bin") -> ModelKind.WHISPER_GGML
                lower.endsWith(".tar.bz2") -> ModelKind.PARAKEET_ONNX
                lower.endsWith(".gguf") -> ModelKind.LLM_GGUF
                else -> throw IllegalArgumentException("Select a .bin (Whisper), .tar.bz2 (Parakeet), or .gguf (Llama.cpp) model file.")
            }

            val id = "custom-${System.currentTimeMillis()}"
            val ext = extensionForKind(kind)
            val destFile = safeModelFile(id, ext)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, 64 * 1024)
                }
            } ?: throw IllegalStateException("Cannot open selected model file.")

            if (!verifyModelHeader(destFile, kind)) {
                destFile.delete()
                throw IllegalArgumentException("Selected file does not match a valid $kind header.")
            }

            val sha = computeSha256(destFile)
            val fileSize = destFile.length()
            var storedPath = destFile.absolutePath
            if (kind == ModelKind.PARAKEET_ONNX) {
                val extractRoot = safeExtractDir(id)
                storedPath = extractTarBz2Bundle(destFile, extractRoot).absolutePath
                runCatching { destFile.delete() }
            }

            val entity = LocalModelEntity(
                id = id,
                kind = kind,
                name = displayName.substringBeforeLast('.'),
                family = when (kind) {
                    ModelKind.WHISPER_GGML -> "whisper.cpp (Imported)"
                    ModelKind.PARAKEET_ONNX -> "Parakeet ONNX (Imported)"
                    else -> "llama.cpp (Imported)"
                },
                quantization = when (kind) {
                    ModelKind.WHISPER_GGML -> "GGML"
                    ModelKind.PARAKEET_ONNX -> "ONNX"
                    else -> "GGUF"
                },
                sizeBytes = fileSize,
                expectedSha256 = sha,
                downloadUrl = "",
                localFilePath = storedPath,
                status = ModelStatus.READY,
                downloadedBytes = fileSize,
                minRamGb = if (fileSize > 1_200_000_000L) 8 else 4,
                description = "Imported locally from device storage.",
                isRecommended = false,
                checksumVerified = true
            )
            repository.upsertModel(entity)
            autoSelectIfNeeded(entity)
            entity
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun verifyModelHeader(file: File, kind: String): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        val magic = ByteArray(4)
        FileInputStream(file).use { it.read(magic) }
        val ascii = String(magic, Charsets.US_ASCII)
        return when (kind) {
            ModelKind.LLM_GGUF -> ascii == "GGUF"
            ModelKind.WHISPER_GGML -> ascii == "lmgg" || ascii == "ggml" || ascii == "GGML" || ascii == "ggjt"
            ModelKind.PARAKEET_ONNX -> ascii.startsWith("BZh")
            else -> true
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
