package com.example.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ExternalProviderAdapters {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun testHttpEndpoint(endpointUrl: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Endpoint URL is required."))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("API key is required."))
        }
        if (!endpointUrl.startsWith("https://") && !endpointUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Endpoint must start with https:// or http://"))
        }
        try {
            val req = Request.Builder()
                .url(endpointUrl)
                .get()
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("HTTP ${resp.code} OK (${endpointUrl.take(40)})")
                } else {
                    Result.failure(IllegalStateException("HTTP ${resp.code}: ${resp.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitVideoJob(
        endpointUrl: String,
        apiKey: String,
        prompt: String,
        imageBase64: String? = null,
        durationSeconds: Int = 6
    ): Result<String> = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Waiting for external video provider URL & API key in Provider Connections.")
            )
        }
        try {
            val payload = JSONObject().apply {
                put("prompt", prompt)
                put("duration_seconds", durationSeconds)
                put("mode", if (imageBase64 != null) "image_to_video" else "text_to_video")
                if (imageBase64 != null) put("reference_image_base64", imageBase64)
            }
            val req = Request.Builder()
                .url(endpointUrl)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .addHeader("Authorization", "Bearer $apiKey")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Result.success(body.ifBlank { "Submitted (HTTP ${resp.code})" })
                } else {
                    Result.failure(IllegalStateException("Video provider HTTP ${resp.code}: ${body.take(180)}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
