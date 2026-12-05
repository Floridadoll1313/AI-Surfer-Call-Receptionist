package com.example.ai

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ChatMessage(
  val role: String,
  val content: String
)

@JsonClass(generateAdapter = true)
data class ChatCompletionRequest(
  val model: String = "gpt-4o-mini",
  val messages: List<ChatMessage>,
  val temperature: Double = 0.7
)

@JsonClass(generateAdapter = true)
data class ChatChoice(
  val index: Int = 0,
  val message: ChatMessage
)

@JsonClass(generateAdapter = true)
data class ChatCompletionResponse(
  val id: String?,
  val choices: List<ChatChoice>?
)

@JsonClass(generateAdapter = true)
data class WhisperTranscriptionResponse(
  val text: String?
)

interface OpenAiApi {
  @POST("v1/chat/completions")
  suspend fun createChatCompletion(
    @Header("Authorization") authorization: String,
    @Body request: ChatCompletionRequest
  ): ChatCompletionResponse

  @Multipart
  @POST("v1/audio/transcriptions")
  suspend fun transcribeAudio(
    @Header("Authorization") authorization: String,
    @Part file: MultipartBody.Part,
    @Part("model") model: RequestBody
  ): WhisperTranscriptionResponse
}

object OpenAiClient {
  private const val PLACEHOLDER_KEY = "OPENAI_API_KEY_DEFAULT_VALUE"

  private val logging = HttpLoggingInterceptor().apply {
    level = HttpLoggingInterceptor.Level.BASIC
    redactHeader("Authorization")
  }

  private val okHttpClient = OkHttpClient.Builder()
    .addInterceptor(logging)
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .build()

  val api: OpenAiApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://api.openai.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create())
      .build()
      .create(OpenAiApi::class.java)
  }

  fun sanitizeApiKey(rawKey: String?): String? {
    val raw = rawKey?.trim().orEmpty()
    return if (
      raw.isBlank() ||
      raw == PLACEHOLDER_KEY ||
      raw.startsWith("http://", ignoreCase = true) ||
      raw.startsWith("https://", ignoreCase = true) ||
      raw.startsWith("sb_", ignoreCase = true)
    ) {
      null
    } else {
      raw
    }
  }

  fun configuredBuildConfigKey(): String? = sanitizeApiKey(BuildConfig.OPENAI_API_KEY)

  fun hasConfiguredBuildConfigKey(): Boolean = configuredBuildConfigKey() != null

  fun resolveEffectiveApiKey(overrideKey: String?, useOpenAi: Boolean = true): String? {
    if (!useOpenAi) return null
    return sanitizeApiKey(overrideKey) ?: configuredBuildConfigKey()
  }

  suspend fun transcribeAudioBytes(
    apiKey: String,
    audioBytes: ByteArray,
    fileName: String = "call_audio.m4a",
    mimeType: String = "audio/mp4"
  ): Result<String> {
    return try {
      val audioBody = audioBytes.toRequestBody(mimeType.toMediaTypeOrNull())
      val filePart = MultipartBody.Part.createFormData("file", fileName, audioBody)
      val modelPart = "whisper-1".toRequestBody("text/plain".toMediaTypeOrNull())
      val response = api.transcribeAudio(
        authorization = "Bearer $apiKey",
        file = filePart,
        model = modelPart
      )
      val transcript = response.text?.trim().orEmpty()
      if (transcript.isBlank()) {
        Result.failure(IllegalStateException("Whisper returned an empty transcript."))
      } else {
        Result.success(transcript)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}
