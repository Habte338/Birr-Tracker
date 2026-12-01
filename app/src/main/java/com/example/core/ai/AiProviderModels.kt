package com.example.core.ai

import com.example.core.logging.SecureLogger
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.TimeoutCancellationException

enum class AiProvider(
  val storageKey: String,
  val displayName: String,
  val defaultModel: String,
  val keyHint: String,
) {
  GEMINI(
    storageKey = "gemini",
    displayName = "Gemini",
    defaultModel = "gemini-3.5-flash-lite",
    keyHint = "Optional AIza... key (free Firebase AI tier works without a key)",
  ),
  OPENAI(
    storageKey = "openai",
    displayName = "OpenAI (ChatGPT)",
    defaultModel = "gpt-4o-mini",
    keyHint = "sk-proj-... or sk-...",
  ),
  DEEPSEEK(
    storageKey = "deepseek",
    displayName = "DeepSeek",
    defaultModel = "deepseek-chat",
    keyHint = "sk-...",
  ),
  CLAUDE(
    storageKey = "claude",
    displayName = "Claude (Anthropic)",
    defaultModel = "claude-3-5-haiku-latest",
    keyHint = "sk-ant-...",
  );

  companion object {
    const val GEMINI_FIREBASE_FREE_MODEL = "gemini-3.5-flash-lite"
    const val GEMINI_FIREBASE_FREE_LITE_MODEL = "gemini-3.5-flash-lite"
    const val GEMINI_DIRECT_FREE_MODEL = "gemini-3.5-flash-lite"

    val FREE_GEMINI_MODELS: Set<String> =
      setOf(
        GEMINI_FIREBASE_FREE_MODEL,
        GEMINI_FIREBASE_FREE_LITE_MODEL,
        GEMINI_DIRECT_FREE_MODEL,
      )

    val DEFAULT_ORDER: List<AiProvider> = listOf(GEMINI, OPENAI, DEEPSEEK, CLAUDE)

    fun fromStorageKey(key: String?): AiProvider? =
      entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }

    fun decodeOrder(raw: String?): List<AiProvider> {
      if (raw.isNullOrBlank()) return DEFAULT_ORDER
      val parsed =
        raw.split(',')
          .mapNotNull { fromStorageKey(it) }
          .distinct()
      val missing = DEFAULT_ORDER.filter { it !in parsed }
      return parsed + missing
    }

    fun encodeOrder(order: List<AiProvider>): String {
      val normalized = (order.distinct() + DEFAULT_ORDER).distinct()
      return normalized.joinToString(",") { it.storageKey }
    }
  }
}

data class AiProviderPreferences(
  val providerOrder: List<AiProvider> = AiProvider.DEFAULT_ORDER,
  val enabledProviders: Set<AiProvider> = setOf(AiProvider.GEMINI),
)

data class AiProviderConfigUi(
  val provider: AiProvider,
  val isEnabled: Boolean,
  val hasSavedKey: Boolean,
  val maskedKeyPreview: String?,
  val activeModelName: String,
  val isFreeTierOnly: Boolean,
  val priorityIndex: Int,
)

enum class AiFailureKind(val label: String) {
  INVALID_KEY("Invalid API key"),
  QUOTA_EXCEEDED("Quota exceeded"),
  APP_CHECK_FAILED("App Check failed"),
  TIMEOUT("Request timed out"),
  NETWORK_UNAVAILABLE("No network connection"),
  SERVER_ERROR("Server error"),
  MODEL_UNAVAILABLE("Model unavailable"),
  EMPTY_RESPONSE("Empty AI response"),
  PARSE_ERROR("Malformed AI response"),
  NOT_CONFIGURED("Not configured"),
  UNKNOWN("Provider request error"),
}

data class AiProviderAttemptError(
  val provider: AiProvider,
  val modelName: String,
  val kind: AiFailureKind,
  val detail: String,
) {
  fun toBulletLine(): String = "• ${provider.displayName} ($modelName): ${kind.label} — $detail"
}

class AiAllProvidersFailedException(
  override val message: String,
  val attempts: List<AiProviderAttemptError>,
) : IllegalStateException(message)

data class AiExecutionResult(
  val text: String,
  val provider: AiProvider,
  val modelName: String,
  val failedAttempts: List<AiProviderAttemptError> = emptyList(),
) {
  fun attributionLabel(): String =
    if (failedAttempts.isEmpty()) {
      "Answered by ${provider.displayName} ($modelName)"
    } else {
      val skipped = failedAttempts.joinToString(", ") { it.provider.displayName }
      "Answered by ${provider.displayName} ($modelName) · Fallback after $skipped"
    }
}

data class AiKeyTestResult(
  val provider: AiProvider,
  val modelName: String,
  val isSuccess: Boolean,
  val message: String,
)

class AiHttpException(
  val statusCode: Int,
  val provider: AiProvider,
  val modelName: String,
  val responseBodySnippet: String,
) : IOException("HTTP $statusCode from ${provider.displayName} ($modelName): $responseBodySnippet")

object AiErrorClassifier {

  fun classifyThrowable(
    provider: AiProvider,
    modelName: String,
    error: Throwable,
  ): AiProviderAttemptError {
    if (error is AiHttpException) {
      return classifyHttpError(
        provider = provider,
        modelName = modelName,
        statusCode = error.statusCode,
        bodySnippet = error.responseBodySnippet,
      )
    }

    val safeMsg = SecureLogger.redactSecrets(error.localizedMessage ?: error.message).trim()
    val lower = safeMsg.lowercase()

    return when {
      error is TimeoutCancellationException || error is SocketTimeoutException || lower.contains("timeout") || lower.contains("timed out") ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.TIMEOUT,
          detail = "No response before timeout limit.",
        )

      error is UnknownHostException ||
        error is ConnectException ||
        error is NoRouteToHostException ||
        lower.contains("unable to resolve host") ||
        lower.contains("failed to connect") ||
        lower.contains("network error") ||
        lower.contains("network is unreachable") ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.NETWORK_UNAVAILABLE,
          detail = "No internet connection or DNS lookup failed.",
        )

      lower.contains("app check") ||
        lower.contains("appcheck") ||
        lower.contains("attestation") ||
        (lower.contains("403") && provider == AiProvider.GEMINI && !lower.contains("api_key_invalid")) ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.APP_CHECK_FAILED,
          detail =
            "Firebase App Check verification failed (403). Add debug token / verify SHA-256 & reCAPTCHA in Firebase Console, or add a personal Gemini API key.",
        )

      lower.contains("api_key_invalid") ||
        lower.contains("api key not valid") ||
        lower.contains("invalid api key") ||
        lower.contains("incorrect api key") ||
        lower.contains("authentication_error") ||
        lower.contains("unauthorized") ||
        lower.contains("401") ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.INVALID_KEY,
          detail = "API key is invalid or revoked.",
        )

      lower.contains("429") ||
        lower.contains("quota") ||
        lower.contains("resource_exhausted") ||
        lower.contains("rate limit") ||
        lower.contains("insufficient_quota") ||
        lower.contains("credit balance") ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.QUOTA_EXCEEDED,
          detail = "Quota or rate limit exceeded (429).",
        )

      lower.contains("500") ||
        lower.contains("502") ||
        lower.contains("503") ||
        lower.contains("504") ||
        lower.contains("529") ||
        lower.contains("overloaded") ||
        lower.contains("unavailable") ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.SERVER_ERROR,
          detail = safeMsg.ifBlank { "Upstream AI server temporarily unavailable." },
        )

      else ->
        AiProviderAttemptError(
          provider = provider,
          modelName = modelName,
          kind = AiFailureKind.UNKNOWN,
          detail = safeMsg.ifBlank { "${error::class.java.simpleName} occurred." },
        )
    }
  }

  fun classifyHttpError(
    provider: AiProvider,
    modelName: String,
    statusCode: Int,
    bodySnippet: String,
  ): AiProviderAttemptError {
    val cleanSnippet = SecureLogger.redactSecrets(bodySnippet).trim().take(180)
    val lower = cleanSnippet.lowercase()
    return when (statusCode) {
      400 ->
        if (lower.contains("api_key_invalid") || lower.contains("api key not valid")) {
          AiProviderAttemptError(
            provider,
            modelName,
            AiFailureKind.INVALID_KEY,
            "Invalid API key ($statusCode).",
          )
        } else {
          AiProviderAttemptError(
            provider,
            modelName,
            AiFailureKind.UNKNOWN,
            "Bad request (400): ${cleanSnippet.ifEmpty { "Check model/request payload." }}",
          )
        }
      401 ->
        AiProviderAttemptError(
          provider,
          modelName,
          AiFailureKind.INVALID_KEY,
          "Invalid or unauthorized API key (401).",
        )
      403 ->
        if (lower.contains("app check") || lower.contains("appcheck") || lower.contains("attestation")) {
          AiProviderAttemptError(
            provider,
            modelName,
            AiFailureKind.APP_CHECK_FAILED,
            "Firebase App Check rejected request (403).",
          )
        } else {
          AiProviderAttemptError(
            provider,
            modelName,
            AiFailureKind.INVALID_KEY,
            "Access denied / invalid key permissions (403): ${cleanSnippet.ifEmpty { "Verify API key & billing." }}",
          )
        }
      404 ->
        AiProviderAttemptError(
          provider,
          modelName,
          AiFailureKind.MODEL_UNAVAILABLE,
          "Model '$modelName' not found or deprecated (404): ${cleanSnippet.ifEmpty { "Update to a supported model." }}",
        )
      429 ->
        AiProviderAttemptError(
          provider,
          modelName,
          AiFailureKind.QUOTA_EXCEEDED,
          "Quota or rate limit exceeded (429): ${cleanSnippet.ifEmpty { "Try again later or use fallback provider." }}",
        )
      in 500..599 ->
        AiProviderAttemptError(
          provider,
          modelName,
          AiFailureKind.SERVER_ERROR,
          "Provider server error (HTTP $statusCode): ${cleanSnippet.ifEmpty { "Service temporarily overloaded." }}",
        )
      else ->
        AiProviderAttemptError(
          provider,
          modelName,
          AiFailureKind.UNKNOWN,
          "HTTP $statusCode: ${cleanSnippet.ifEmpty { "Request rejected." }}",
        )
    }
  }

  fun formatCombinedFailure(attempts: List<AiProviderAttemptError>): String {
    if (attempts.isEmpty()) {
      return "No AI providers are enabled. Open AI Provider Settings to enable Gemini or configure an API key."
    }
    return buildString {
      appendLine("All configured AI providers failed:")
      attempts.forEach { attempt ->
        appendLine(attempt.toBulletLine())
      }
      append("Open Settings -> AI Providers to check keys, priority order, or App Check status.")
    }.trim()
  }
}
