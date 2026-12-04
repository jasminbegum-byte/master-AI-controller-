package com.example.data.ai

import com.example.domain.ElevenLabsVoice
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ElevenLabsSubscription(
    @Json(name = "tier") val tier: String? = null,
    @Json(name = "character_count") val characterCount: Int = 0,
    @Json(name = "character_limit") val characterLimit: Int = 0
)

@JsonClass(generateAdapter = true)
data class ElevenLabsUserResponse(
    @Json(name = "subscription") val subscription: ElevenLabsSubscription? = null
)

@JsonClass(generateAdapter = true)
data class ElevenLabsVoiceDto(
    @Json(name = "voice_id") val voiceId: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "category") val category: String? = null,
    @Json(name = "preview_url") val previewUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class ElevenLabsVoicesResponse(
    @Json(name = "voices") val voices: List<ElevenLabsVoiceDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ElevenLabsTtsRequest(
    @Json(name = "text") val text: String,
    @Json(name = "model_id") val modelId: String = "eleven_multilingual_v2",
    @Json(name = "voice_settings") val voiceSettings: Map<String, Double> = mapOf(
        "stability" to 0.5,
        "similarity_boost" to 0.75
    )
)

interface ElevenLabsRetrofitService {
    @GET("v1/user")
    suspend fun getUser(@Header("xi-api-key") apiKey: String): Response<ElevenLabsUserResponse>

    @GET("v1/voices")
    suspend fun getVoices(@Header("xi-api-key") apiKey: String): Response<ElevenLabsVoicesResponse>

    @POST("v1/text-to-speech/{voice_id}")
    suspend fun textToSpeech(
        @Header("xi-api-key") apiKey: String,
        @Path("voice_id") voiceId: String,
        @Body body: ElevenLabsTtsRequest
    ): Response<ResponseBody>
}

class ElevenLabsClient {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private fun createService(baseUrl: String): ElevenLabsRetrofitService {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ElevenLabsRetrofitService::class.java)
    }

    suspend fun testAndFetchUsage(baseUrl: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key is not configured."))
        }
        try {
            val service = createService(baseUrl.ifBlank { "https://api.elevenlabs.io/" })
            val resp = service.getUser(apiKey)
            if (resp.isSuccessful) {
                val sub = resp.body()?.subscription
                val usage = if (sub != null) {
                    "Tier: ${sub.tier ?: "standard"} | Quota: ${sub.characterCount}/${sub.characterLimit} chars"
                } else {
                    "Connected to ElevenLabs"
                }
                Result.success(usage)
            } else {
                val errBody = resp.errorBody()?.string()?.take(200).orEmpty()
                Result.failure(IllegalStateException("HTTP ${resp.code()}: ${errBody.ifBlank { resp.message() }}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchVoices(baseUrl: String, apiKey: String): Result<List<ElevenLabsVoice>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key missing."))
        }
        try {
            val service = createService(baseUrl.ifBlank { "https://api.elevenlabs.io/" })
            val resp = service.getVoices(apiKey)
            if (resp.isSuccessful) {
                val voices = resp.body()?.voices.orEmpty().map {
                    ElevenLabsVoice(
                        voiceId = it.voiceId,
                        name = it.name,
                        category = it.category ?: "premade",
                        previewUrl = it.previewUrl
                    )
                }
                Result.success(voices)
            } else {
                Result.failure(IllegalStateException("HTTP ${resp.code()}: ${resp.message()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun synthesizeSpeech(
        baseUrl: String,
        apiKey: String,
        voiceId: String,
        text: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key missing."))
        }
        if (voiceId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No ElevenLabs voice selected."))
        }
        try {
            val service = createService(baseUrl.ifBlank { "https://api.elevenlabs.io/" })
            val resp = service.textToSpeech(
                apiKey = apiKey,
                voiceId = voiceId,
                body = ElevenLabsTtsRequest(text = text)
            )
            if (resp.isSuccessful) {
                val bytes = resp.body()?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("Empty audio body returned."))
                Result.success(bytes)
            } else {
                val errBody = resp.errorBody()?.string()?.take(240).orEmpty()
                Result.failure(IllegalStateException("ElevenLabs HTTP ${resp.code()}: ${errBody.ifBlank { resp.message() }}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
