package com.example.engine

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "ByoApiClient"

class ByoApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun validateEndpointUrl(rawUrl: String): String {
        val cleaned = rawUrl.trim().trimEnd('/')
        val parsed = cleaned.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Enter a valid endpoint URL (e.g. https://openrouter.ai/api/v1).")
        val host = parsed.host.lowercase()
        val isLocalLoopback = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        if (parsed.scheme == "http" && !isLocalLoopback) {
            throw IllegalArgumentException("Remote endpoints must use HTTPS. HTTP is only allowed for localhost/Ollama.")
        }
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            throw IllegalArgumentException("Only HTTPS (or local loopback HTTP) URLs are supported.")
        }
        return cleaned
    }

    suspend fun testConnection(baseUrl: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validBase = validateEndpointUrl(baseUrl)
            withTimeout(20_000L) {
                val reqBuilder = Request.Builder()
                    .url("$validBase/models")
                    .get()
                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Endpoint returned HTTP ${resp.code}: ${resp.message}")
                    }
                    "Connected to $validBase (HTTP ${resp.code})"
                }
            }
        }
    }

    suspend fun generateChatCompletion(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validBase = validateEndpointUrl(baseUrl)
            require(modelId.isNotBlank()) { "Specify a model ID for your BYO endpoint." }

            val bodyJson = JSONObject().apply {
                put("model", modelId.trim())
                put("temperature", 0.2)
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().put("role", "system").put("content", systemPrompt))
                        put(JSONObject().put("role", "user").put("content", userPrompt))
                    }
                )
            }

            withTimeout(60_000L) {
                val reqBuilder = Request.Builder()
                    .url("$validBase/chat/completions")
                    .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("X-Title", "RecruitTape")

                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "BYO chat completion failed with HTTP ${resp.code}")
                        val msg = runCatching {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        }.getOrNull().orEmpty()
                        throw IllegalStateException(
                            "BYO API error (HTTP ${resp.code})${if (msg.isNotBlank()) ": $msg" else ""}"
                        )
                    }

                    val json = JSONObject(raw)
                    val content = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                        .trim()
                    if (content.isBlank()) {
                        throw IllegalStateException("BYO endpoint returned an empty completion.")
                    }
                    content
                }
            }
        }
    }

    suspend fun transcribeWavSegment(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        wavFile: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validBase = validateEndpointUrl(baseUrl)
            require(modelId.isNotBlank()) { "Specify a BYO Whisper model ID." }
            require(wavFile.exists() && wavFile.length() > 44L) { "Audio segment file is empty." }

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    wavFile.name,
                    wavFile.asRequestBody("audio/wav".toMediaType())
                )
                .addFormDataPart("model", modelId.trim())
                .addFormDataPart("response_format", "json")
                .build()

            withTimeout(60_000L) {
                val reqBuilder = Request.Builder()
                    .url("$validBase/audio/transcriptions")
                    .post(multipart)
                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("BYO transcription failed (HTTP ${resp.code})")
                    }
                    JSONObject(raw).optString("text").trim()
                }
            }
        }
    }
}
