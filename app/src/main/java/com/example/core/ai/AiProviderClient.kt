package com.example.core.ai

import android.util.Base64
import com.example.core.firebase.AppCheckDiagnostics
import com.example.core.logging.SecureLogger
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AiTextRequest(
  val prompt: String,
  val systemInstruction: String = "You are a concise, accurate financial assistant.",
  val forceJson: Boolean = false,
  val firebaseSchema: Schema? = null,
  val maxOutputTokens: Int = 1024,
  val timeoutMs: Long = 35_000L,
)

data class AiGatewayResponse(
  val text: String,
  val modelName: String,
)

interface AiRemoteGateway {
  suspend fun generateWithFirebaseAi(
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse

  suspend fun generateAudioWithFirebaseAi(
    modelName: String,
    audioBytes: ByteArray,
    mimeType: String,
    prompt: String,
    firebaseSchema: Schema?,
    timeoutMs: Long,
  ): AiGatewayResponse

  suspend fun streamWithFirebaseAi(
    modelName: String,
    prompt: String,
  ): Flow<String>

  suspend fun generateWithGeminiRest(
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse

  suspend fun generateAudioWithGeminiRest(
    apiKey: String,
    modelName: String,
    audioBytes: ByteArray,
    mimeType: String,
    prompt: String,
    timeoutMs: Long,
  ): AiGatewayResponse

  suspend fun generateWithOpenAiCompatible(
    provider: AiProvider,
    endpointUrl: String,
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse

  suspend fun generateWithClaude(
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse

  suspend fun probeAppCheck(): String?
}

class DefaultAiRemoteGateway(
  private val okHttpClient: OkHttpClient,
) : AiRemoteGateway {

  override suspend fun generateWithFirebaseAi(
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse {
    val model =
      if (request.forceJson && request.firebaseSchema != null) {
        Firebase.ai.generativeModel(
          modelName = modelName,
          generationConfig =
            generationConfig {
              responseMimeType = "application/json"
              responseSchema = request.firebaseSchema
            },
        )
      } else {
        Firebase.ai.generativeModel(modelName = modelName)
      }
    val response =
      withTimeout(request.timeoutMs) {
        model.generateContent(request.prompt)
      }
    val text =
      response.text?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw IllegalStateException("Firebase AI ($modelName) returned an empty response.")
    return AiGatewayResponse(text = text, modelName = modelName)
  }

  override suspend fun generateAudioWithFirebaseAi(
    modelName: String,
    audioBytes: ByteArray,
    mimeType: String,
    prompt: String,
    firebaseSchema: Schema?,
    timeoutMs: Long,
  ): AiGatewayResponse {
    val model =
      Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig =
          generationConfig {
            responseMimeType = "application/json"
            if (firebaseSchema != null) {
              responseSchema = firebaseSchema
            }
          },
      )
    val payload =
      content {
        inlineData(audioBytes, mimeType)
        text(prompt)
      }
    val response = withTimeout(timeoutMs) { model.generateContent(payload) }
    val text =
      response.text?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw IllegalStateException("Firebase AI audio ($modelName) returned an empty response.")
    return AiGatewayResponse(text = text, modelName = modelName)
  }

  override suspend fun streamWithFirebaseAi(
    modelName: String,
    prompt: String,
  ): Flow<String> = flow {
    val model = Firebase.ai.generativeModel(modelName = modelName)
    model.generateContentStream(prompt).collect { chunk ->
      val piece = chunk.text.orEmpty()
      if (piece.isNotEmpty()) emit(piece)
    }
  }

  override suspend fun generateWithGeminiRest(
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse {
    val url =
      "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
    val generationConfigObj =
      JSONObject().apply {
        put("maxOutputTokens", request.maxOutputTokens)
        if (request.forceJson) {
          put("responseMimeType", "application/json")
        }
      }
    val payload =
      JSONObject().apply {
        put(
          "contents",
          JSONArray().put(
            JSONObject().put(
              "parts",
              JSONArray().put(JSONObject().put("text", "${request.systemInstruction}\n\n${request.prompt}")),
            )
          ),
        )
        put("generationConfig", generationConfigObj)
      }

    val httpRequest =
      Request.Builder()
        .url(url)
        .header("x-goog-api-key", apiKey)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()

    val bodyText = executeHttp(AiProvider.GEMINI, modelName, httpRequest, request.timeoutMs)
    val parsed = extractGeminiRestText(bodyText, modelName)
    return AiGatewayResponse(text = parsed, modelName = modelName)
  }

  override suspend fun generateAudioWithGeminiRest(
    apiKey: String,
    modelName: String,
    audioBytes: ByteArray,
    mimeType: String,
    prompt: String,
    timeoutMs: Long,
  ): AiGatewayResponse {
    val url =
      "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
    val b64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
    val parts =
      JSONArray()
        .put(
          JSONObject().put(
            "inlineData",
            JSONObject().put("mimeType", mimeType).put("data", b64),
          )
        )
        .put(JSONObject().put("text", prompt))

    val payload =
      JSONObject().apply {
        put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
      }

    val httpRequest =
      Request.Builder()
        .url(url)
        .header("x-goog-api-key", apiKey)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()

    val bodyText = executeHttp(AiProvider.GEMINI, modelName, httpRequest, timeoutMs)
    val parsed = extractGeminiRestText(bodyText, modelName)
    return AiGatewayResponse(text = parsed, modelName = modelName)
  }

  override suspend fun generateWithOpenAiCompatible(
    provider: AiProvider,
    endpointUrl: String,
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse {
    val systemText =
      if (request.forceJson) {
        "${request.systemInstruction} Return valid JSON only without Markdown code fences."
      } else {
        request.systemInstruction
      }
    val messages =
      JSONArray()
        .put(JSONObject().put("role", "system").put("content", systemText))
        .put(JSONObject().put("role", "user").put("content", request.prompt))

    val payload =
      JSONObject().apply {
        put("model", modelName)
        put("messages", messages)
        put("max_tokens", request.maxOutputTokens)
        if (request.forceJson) {
          put("response_format", JSONObject().put("type", "json_object"))
        }
      }

    val httpRequest =
      Request.Builder()
        .url(endpointUrl)
        .header("Authorization", "Bearer $apiKey")
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()

    val bodyText = executeHttp(provider, modelName, httpRequest, request.timeoutMs)
    val root = JSONObject(bodyText)
    val contentText =
      root.optJSONArray("choices")
        ?.optJSONObject(0)
        ?.optJSONObject("message")
        ?.optString("content", "")
        ?.trim()
        .orEmpty()
    if (contentText.isEmpty()) {
      throw IllegalStateException("${provider.displayName} ($modelName) returned an empty message.")
    }
    return AiGatewayResponse(text = contentText, modelName = modelName)
  }

  override suspend fun generateWithClaude(
    apiKey: String,
    modelName: String,
    request: AiTextRequest,
  ): AiGatewayResponse {
    val systemText =
      if (request.forceJson) {
        "${request.systemInstruction} Respond strictly with a raw JSON object and no Markdown formatting."
      } else {
        request.systemInstruction
      }
    val payload =
      JSONObject().apply {
        put("model", modelName)
        put("max_tokens", request.maxOutputTokens)
        put("system", systemText)
        put(
          "messages",
          JSONArray().put(JSONObject().put("role", "user").put("content", request.prompt)),
        )
      }

    val httpRequest =
      Request.Builder()
        .url("https://api.anthropic.com/v1/messages")
        .header("x-api-key", apiKey)
        .header("anthropic-version", "2023-06-01")
        .header("content-type", "application/json")
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()

    val bodyText = executeHttp(AiProvider.CLAUDE, modelName, httpRequest, request.timeoutMs)
    val root = JSONObject(bodyText)
    val contentArray = root.optJSONArray("content")
    val sb = StringBuilder()
    if (contentArray != null) {
      for (i in 0 until contentArray.length()) {
        val block = contentArray.optJSONObject(i)
        if (block?.optString("type") == "text") {
          sb.append(block.optString("text", ""))
        }
      }
    }
    val text = sb.toString().trim()
    if (text.isEmpty()) {
      throw IllegalStateException("Claude ($modelName) returned an empty message.")
    }
    return AiGatewayResponse(text = text, modelName = modelName)
  }

  override suspend fun probeAppCheck(): String? {
    val result = AppCheckDiagnostics.probeAppCheckToken(forceRefresh = false)
    return if (result.isValid) null else result.summary
  }

  private suspend fun executeHttp(
    provider: AiProvider,
    modelName: String,
    request: Request,
    timeoutMs: Long,
  ): String =
    withTimeout(timeoutMs) {
      withContext(Dispatchers.IO) {
        val callClient =
          okHttpClient.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        callClient.newCall(request).execute().use { response ->
          val rawBody = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            throw AiHttpException(
              statusCode = response.code,
              provider = provider,
              modelName = modelName,
              responseBodySnippet = extractErrorSnippet(rawBody),
            )
          }
          rawBody
        }
      }
    }

  private fun extractGeminiRestText(bodyText: String, modelName: String): String {
    val root = JSONObject(bodyText)
    val parts =
      root.optJSONArray("candidates")
        ?.optJSONObject(0)
        ?.optJSONObject("content")
        ?.optJSONArray("parts")
    val sb = StringBuilder()
    if (parts != null) {
      for (i in 0 until parts.length()) {
        sb.append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
      }
    }
    return sb.toString().trim().takeIf { it.isNotEmpty() }
      ?: throw IllegalStateException("Gemini REST ($modelName) returned an empty response.")
  }

  private fun extractErrorSnippet(rawBody: String): String {
    if (rawBody.isBlank()) return ""
    return runCatching {
      val json = JSONObject(rawBody)
      val nested = json.optJSONObject("error")?.optString("message", "").orEmpty()
      nested.ifBlank { json.optString("message", rawBody) }
    }.getOrDefault(rawBody).take(220)
  }

  private companion object {
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  }
}

/**
 * Coordinates multi-provider AI execution across Gemini (free-tier models only), OpenAI,
 * DeepSeek, and Claude in user-configured priority order with automatic error classification and fallback.
 */
class AiProviderClient(
  private val keyStorage: AiKeySecureStorage,
  private val remoteGateway: AiRemoteGateway,
) {

  suspend fun testProviderKey(
    provider: AiProvider,
    candidateKey: String,
  ): AiKeyTestResult {
    val trimmedKey = candidateKey.trim()
    val testReq =
      AiTextRequest(
        prompt = "Reply with only the word OK.",
        systemInstruction = "Connectivity test.",
        forceJson = false,
        maxOutputTokens = 16,
        timeoutMs = 20_000L,
      )

    if (provider != AiProvider.GEMINI && trimmedKey.isEmpty()) {
      return AiKeyTestResult(
        provider = provider,
        modelName = provider.defaultModel,
        isSuccess = false,
        message = "Enter a ${provider.displayName} API key first.",
      )
    }

    return try {
      when (provider) {
        AiProvider.GEMINI -> {
          if (trimmedKey.isNotEmpty()) {
            val res =
              try {
                remoteGateway.generateWithGeminiRest(
                  apiKey = trimmedKey,
                  modelName = AiProvider.GEMINI_DIRECT_FREE_MODEL,
                  request = testReq,
                )
              } catch (primaryErr: Exception) {
                if (primaryErr is CancellationException && primaryErr !is TimeoutCancellationException) {
                  throw primaryErr
                }
                remoteGateway.generateWithGeminiRest(
                  apiKey = trimmedKey,
                  modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
                  request = testReq,
                )
              }
            AiKeyTestResult(
              provider = provider,
              modelName = res.modelName,
              isSuccess = true,
              message = "Key verified with free-tier Gemini model ${res.modelName}.",
            )
          } else {
            val appCheckWarning = remoteGateway.probeAppCheck()
            val res =
              try {
                remoteGateway.generateWithFirebaseAi(
                  modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
                  request = testReq,
                )
              } catch (primaryErr: Exception) {
                if (primaryErr is CancellationException && primaryErr !is TimeoutCancellationException) {
                  throw primaryErr
                }
                remoteGateway.generateWithFirebaseAi(
                  modelName = AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL,
                  request = testReq,
                )
              }
            val extra =
              if (appCheckWarning == null) "App Check token valid."
              else "Note: $appCheckWarning"
            AiKeyTestResult(
              provider = provider,
              modelName = res.modelName,
              isSuccess = true,
              message = "Firebase free-tier Gemini verified (${res.modelName}). $extra",
            )
          }
        }
        AiProvider.OPENAI -> {
          val res =
            remoteGateway.generateWithOpenAiCompatible(
              provider = AiProvider.OPENAI,
              endpointUrl = OPENAI_URL,
              apiKey = trimmedKey,
              modelName = AiProvider.OPENAI.defaultModel,
              request = testReq,
            )
          AiKeyTestResult(
            provider = provider,
            modelName = res.modelName,
            isSuccess = true,
            message = "OpenAI key verified with model ${res.modelName}.",
          )
        }
        AiProvider.DEEPSEEK -> {
          val res =
            remoteGateway.generateWithOpenAiCompatible(
              provider = AiProvider.DEEPSEEK,
              endpointUrl = DEEPSEEK_URL,
              apiKey = trimmedKey,
              modelName = AiProvider.DEEPSEEK.defaultModel,
              request = testReq,
            )
          AiKeyTestResult(
            provider = provider,
            modelName = res.modelName,
            isSuccess = true,
            message = "DeepSeek key verified with model ${res.modelName}.",
          )
        }
        AiProvider.CLAUDE -> {
          val res =
            remoteGateway.generateWithClaude(
              apiKey = trimmedKey,
              modelName = AiProvider.CLAUDE.defaultModel,
              request = testReq,
            )
          AiKeyTestResult(
            provider = provider,
            modelName = res.modelName,
            isSuccess = true,
            message = "Claude key verified with model ${res.modelName}.",
          )
        }
      }
    } catch (e: CancellationException) {
      if (e !is TimeoutCancellationException) throw e
      val classified = AiErrorClassifier.classifyThrowable(provider, provider.defaultModel, e)
      SecureLogger.w(TAG, "Key test timed out for ${provider.storageKey}: ${classified.detail}")
      AiKeyTestResult(provider, classified.modelName, false, "${classified.kind.label}: ${classified.detail}")
    } catch (e: Exception) {
      val modelUsed =
        if (provider == AiProvider.GEMINI && trimmedKey.isNotEmpty()) AiProvider.GEMINI_DIRECT_FREE_MODEL
        else provider.defaultModel
      val classified = AiErrorClassifier.classifyThrowable(provider, modelUsed, e)
      SecureLogger.e(TAG, "Key test failed for ${provider.storageKey} ($modelUsed): ${classified.detail}")
      AiKeyTestResult(provider, modelUsed, false, "${classified.kind.label}: ${classified.detail}")
    }
  }

  suspend fun executeWithFallback(
    preferences: AiProviderPreferences,
    request: AiTextRequest,
    responseValidator: (String) -> String? = { null },
  ): Result<AiExecutionResult> {
    val savedKeys = keyStorage.getAllSavedKeys()
    val candidates = orderedConfiguredProviders(preferences, savedKeys)
    if (candidates.isEmpty()) {
      val msg =
        "No active AI providers are configured. Enable Gemini (free tier) or save an OpenAI, DeepSeek, or Claude key in AI Provider Settings."
      SecureLogger.w(TAG, msg)
      return Result.failure(AiAllProvidersFailedException(msg, emptyList()))
    }

    val attempts = mutableListOf<AiProviderAttemptError>()

    for (provider in candidates) {
      if (provider == AiProvider.GEMINI) {
        val personalGeminiKey = savedKeys[AiProvider.GEMINI]
        if (!personalGeminiKey.isNullOrBlank()) {
          val directResult =
            attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_DIRECT_FREE_MODEL, attempts) {
              val res =
                remoteGateway.generateWithGeminiRest(
                  apiKey = personalGeminiKey,
                  modelName = AiProvider.GEMINI_DIRECT_FREE_MODEL,
                  request = request,
                )
              validateOrThrow(res, request.forceJson, responseValidator)
            }
          if (directResult != null) {
            return Result.success(
              AiExecutionResult(
                text = directResult.text,
                provider = AiProvider.GEMINI,
                modelName = directResult.modelName,
                failedAttempts = attempts.toList(),
              )
            )
          }
          val secondaryDirect =
            attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_MODEL, attempts) {
              val res =
                remoteGateway.generateWithGeminiRest(
                  apiKey = personalGeminiKey,
                  modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
                  request = request,
                )
              validateOrThrow(res, request.forceJson, responseValidator)
            }
          if (secondaryDirect != null) {
            return Result.success(
              AiExecutionResult(
                text = secondaryDirect.text,
                provider = AiProvider.GEMINI,
                modelName = secondaryDirect.modelName,
                failedAttempts = attempts.toList(),
              )
            )
          }
        }
        // Default / fallback free-tier Firebase Gemini path: gemini-3.8-flash -> gemini-3.5-flash-lite
        val primaryFirebase =
          attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_MODEL, attempts) {
            val res =
              remoteGateway.generateWithFirebaseAi(
                modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
                request = request,
              )
            validateOrThrow(res, request.forceJson, responseValidator)
          }
        if (primaryFirebase != null) {
          return Result.success(
            AiExecutionResult(
              text = primaryFirebase.text,
              provider = AiProvider.GEMINI,
              modelName = primaryFirebase.modelName,
              failedAttempts = attempts.toList(),
            )
          )
        }

        val liteFirebase =
          attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL, attempts) {
            val res =
              remoteGateway.generateWithFirebaseAi(
                modelName = AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL,
                request = request,
              )
            validateOrThrow(res, request.forceJson, responseValidator)
          }
        if (liteFirebase != null) {
          return Result.success(
            AiExecutionResult(
              text = liteFirebase.text,
              provider = AiProvider.GEMINI,
              modelName = liteFirebase.modelName,
              failedAttempts = attempts.toList(),
            )
          )
        }
      } else {
        val key = savedKeys[provider]
        if (key.isNullOrBlank()) continue
        val res =
          attemptSingle(provider, provider.defaultModel, attempts) {
            val raw =
              when (provider) {
                AiProvider.OPENAI ->
                  remoteGateway.generateWithOpenAiCompatible(
                    provider = AiProvider.OPENAI,
                    endpointUrl = OPENAI_URL,
                    apiKey = key,
                    modelName = AiProvider.OPENAI.defaultModel,
                    request = request,
                  )
                AiProvider.DEEPSEEK ->
                  remoteGateway.generateWithOpenAiCompatible(
                    provider = AiProvider.DEEPSEEK,
                    endpointUrl = DEEPSEEK_URL,
                    apiKey = key,
                    modelName = AiProvider.DEEPSEEK.defaultModel,
                    request = request,
                  )
                AiProvider.CLAUDE ->
                  remoteGateway.generateWithClaude(
                    apiKey = key,
                    modelName = AiProvider.CLAUDE.defaultModel,
                    request = request,
                  )
                AiProvider.GEMINI -> error("Handled above")
              }
            validateOrThrow(raw, request.forceJson, responseValidator)
          }
        if (res != null) {
          return Result.success(
            AiExecutionResult(
              text = res.text,
              provider = provider,
              modelName = res.modelName,
              failedAttempts = attempts.toList(),
            )
          )
        }
      }
    }

    val combined = AiErrorClassifier.formatCombinedFailure(attempts)
    SecureLogger.e(TAG, combined)
    return Result.failure(AiAllProvidersFailedException(combined, attempts))
  }

  suspend fun executeAudioWithGemini(
    preferences: AiProviderPreferences,
    audioBytes: ByteArray,
    mimeType: String,
    prompt: String,
    firebaseSchema: Schema?,
    timeoutMs: Long = 35_000L,
  ): Result<AiExecutionResult> {
    if (AiProvider.GEMINI !in preferences.enabledProviders) {
      return Result.failure(
        AiAllProvidersFailedException(
          "Voice audio parsing requires Gemini (multimodal audio), which is disabled in AI Provider Settings. Enable Gemini or type/dictate text below to use any enabled provider.",
          emptyList(),
        )
      )
    }

    val attempts = mutableListOf<AiProviderAttemptError>()
    val personalKey = keyStorage.getKey(AiProvider.GEMINI)
    if (!personalKey.isNullOrBlank()) {
      val direct =
        attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_DIRECT_FREE_MODEL, attempts) {
          val res =
            remoteGateway.generateAudioWithGeminiRest(
              apiKey = personalKey,
              modelName = AiProvider.GEMINI_DIRECT_FREE_MODEL,
              audioBytes = audioBytes,
              mimeType = mimeType,
              prompt = prompt,
              timeoutMs = timeoutMs,
            )
          res.copy(text = normalizeJsonPayload(res.text))
        }
      if (direct != null) {
        return Result.success(
          AiExecutionResult(direct.text, AiProvider.GEMINI, direct.modelName, attempts.toList())
        )
      }
    }

    val primaryFb =
      attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_MODEL, attempts) {
        val res =
          remoteGateway.generateAudioWithFirebaseAi(
            modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
            audioBytes = audioBytes,
            mimeType = mimeType,
            prompt = prompt,
            firebaseSchema = firebaseSchema,
            timeoutMs = timeoutMs,
          )
        res.copy(text = normalizeJsonPayload(res.text))
      }
    if (primaryFb != null) {
      return Result.success(
        AiExecutionResult(primaryFb.text, AiProvider.GEMINI, primaryFb.modelName, attempts.toList())
      )
    }

    val liteFb =
      attemptSingle(AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL, attempts) {
        val res =
          remoteGateway.generateAudioWithFirebaseAi(
            modelName = AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL,
            audioBytes = audioBytes,
            mimeType = mimeType,
            prompt = prompt,
            firebaseSchema = firebaseSchema,
            timeoutMs = timeoutMs,
          )
        res.copy(text = normalizeJsonPayload(res.text))
      }
    if (liteFb != null) {
      return Result.success(
        AiExecutionResult(liteFb.text, AiProvider.GEMINI, liteFb.modelName, attempts.toList())
      )
    }

    val combined = AiErrorClassifier.formatCombinedFailure(attempts)
    SecureLogger.e(TAG, "Voice audio parsing failed across Gemini models: $combined")
    return Result.failure(AiAllProvidersFailedException(combined, attempts))
  }

  fun resolveCandidateProviders(preferences: AiProviderPreferences): List<AiProvider> =
    orderedConfiguredProviders(preferences, keyStorage.getAllSavedKeys())

  /**
   * Streams from the first provider if Gemini Firebase AI Logic is selected and no personal key is
   * overriding it; otherwise falls back automatically across all ordered configured providers and
   * emits partial + attributed completion.
   */
  suspend fun streamOrFallback(
    preferences: AiProviderPreferences,
    prompt: String,
    systemInstruction: String,
    onStreamingChunk: suspend (textSoFar: String, provider: AiProvider, modelName: String) -> Unit,
  ): Result<AiExecutionResult> =
    streamOrFallback(
      preferences = preferences,
      request =
        AiTextRequest(
          prompt = prompt,
          systemInstruction = systemInstruction,
          forceJson = false,
          maxOutputTokens = 1024,
          timeoutMs = 35_000L,
        ),
      onStreamingChunk = onStreamingChunk,
    )

  suspend fun streamOrFallback(
    preferences: AiProviderPreferences,
    request: AiTextRequest,
    onStreamingChunk: suspend (textSoFar: String, provider: AiProvider, modelName: String) -> Unit,
  ): Result<AiExecutionResult> {
    val savedKeys = keyStorage.getAllSavedKeys()
    val candidates = orderedConfiguredProviders(preferences, savedKeys)
    if (candidates.isEmpty()) {
      val msg =
        "No active AI providers are configured. Enable Gemini or add an OpenAI, DeepSeek, or Claude key in AI Provider Settings."
      return Result.failure(AiAllProvidersFailedException(msg, emptyList()))
    }

    val attempts = mutableListOf<AiProviderAttemptError>()

    for (provider in candidates) {
      if (provider == AiProvider.GEMINI && savedKeys[AiProvider.GEMINI].isNullOrBlank()) {
        for (freeModel in listOf(
          AiProvider.GEMINI_FIREBASE_FREE_MODEL,
          AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL,
        )) {
          val accumulated = StringBuilder()
          try {
            withTimeout(45_000L) {
              remoteGateway.streamWithFirebaseAi(freeModel, request.prompt).collect { chunk ->
                accumulated.append(chunk)
                onStreamingChunk(accumulated.toString(), AiProvider.GEMINI, freeModel)
              }
            }
            val text = accumulated.toString().trim()
            if (text.isNotEmpty()) {
              return Result.success(
                AiExecutionResult(
                  text = text,
                  provider = AiProvider.GEMINI,
                  modelName = freeModel,
                  failedAttempts = attempts.toList(),
                )
              )
            }
            attempts.add(
              AiProviderAttemptError(
                AiProvider.GEMINI,
                freeModel,
                AiFailureKind.EMPTY_RESPONSE,
                "Stream completed with empty output.",
              )
            )
          } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            val classified = AiErrorClassifier.classifyThrowable(AiProvider.GEMINI, freeModel, e)
            SecureLogger.e(TAG, "Streaming timeout for $freeModel: ${classified.detail}", e)
            attempts.add(classified)
          } catch (e: Exception) {
            val classified = AiErrorClassifier.classifyThrowable(AiProvider.GEMINI, freeModel, e)
            SecureLogger.e(TAG, "Streaming failed for $freeModel: ${classified.detail}", e)
            attempts.add(classified)
          }
        }
      } else {
        // Non-streaming fallback / personal Gemini key / OpenAI / DeepSeek / Claude
        val singleResult =
          executeWithFallback(
            preferences = AiProviderPreferences(listOf(provider), setOf(provider)),
            request = request,
          )
        if (singleResult.isSuccess) {
          val ok = singleResult.getOrThrow()
          return Result.success(
            ok.copy(failedAttempts = attempts + ok.failedAttempts)
          )
        } else {
          val err = singleResult.exceptionOrNull()
          if (err is AiAllProvidersFailedException) {
            attempts.addAll(err.attempts)
          }
        }
      }
    }

    val combined = AiErrorClassifier.formatCombinedFailure(attempts)
    SecureLogger.e(TAG, combined)
    return Result.failure(AiAllProvidersFailedException(combined, attempts))
  }

  private fun orderedConfiguredProviders(
    preferences: AiProviderPreferences,
    savedKeys: Map<AiProvider, String>,
  ): List<AiProvider> {
    val normalizedOrder = AiProvider.decodeOrder(AiProvider.encodeOrder(preferences.providerOrder))
    return normalizedOrder.filter { provider ->
      if (provider !in preferences.enabledProviders) return@filter false
      if (provider == AiProvider.GEMINI) true else !savedKeys[provider].isNullOrBlank()
    }
  }

  private inline fun attemptSingle(
    provider: AiProvider,
    modelName: String,
    attempts: MutableList<AiProviderAttemptError>,
    block: () -> AiGatewayResponse,
  ): AiGatewayResponse? {
    return try {
      block()
    } catch (e: CancellationException) {
      if (e !is TimeoutCancellationException) throw e
      val classified = AiErrorClassifier.classifyThrowable(provider, modelName, e)
      SecureLogger.e(TAG, classified.toBulletLine(), e)
      attempts.add(classified)
      null
    } catch (e: Exception) {
      val classified = AiErrorClassifier.classifyThrowable(provider, modelName, e)
      SecureLogger.e(TAG, classified.toBulletLine(), e)
      attempts.add(classified)
      null
    }
  }

  private fun validateOrThrow(
    response: AiGatewayResponse,
    forceJson: Boolean,
    validator: (String) -> String?,
  ): AiGatewayResponse {
    val normalized = if (forceJson) normalizeJsonPayload(response.text) else response.text.trim()
    if (normalized.isEmpty()) {
      throw IllegalStateException("Empty response from ${response.modelName}.")
    }
    val err = validator(normalized)
    if (err != null) {
      throw IllegalArgumentException(err)
    }
    return response.copy(text = normalized)
  }

  companion object {
    private const val TAG = "AiProviderClient"
    private const val OPENAI_URL = "https://api.openai.com/v1/chat/completions"
    private const val DEEPSEEK_URL = "https://api.deepseek.com/v1/chat/completions"

    fun normalizeJsonPayload(raw: String): String {
      val trimmed = raw.trim()
      if (!trimmed.startsWith("```")) return trimmed
      val lines = trimmed.lines()
      val withoutStart =
        if (lines.firstOrNull()?.trimStart()?.startsWith("```") == true) lines.drop(1) else lines
      val withoutEnd =
        if (withoutStart.lastOrNull()?.trim()?.startsWith("```") == true) {
          withoutStart.dropLast(1)
        } else {
          withoutStart
        }
      return withoutEnd.joinToString("\n").trim()
    }
  }
}
