package com.example.data.ai

import com.example.core.ai.AiErrorClassifier
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderClient
import com.example.core.ai.AiProviderPreferences
import com.example.core.ai.AiTextRequest
import com.example.core.logging.SecureLogger
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.Money
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import com.google.firebase.ai.type.Schema
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.json.JSONObject

data class AiCategorySuggestion(
  val categoryName: String,
  val confidenceLabel: String,
  val rationale: String,
  val provider: AiProvider? = null,
  val modelName: String? = null,
  val attributionLabel: String? = null,
)

data class VoiceParsedDraft(
  val transcript: String,
  val detectedLanguage: String,
  val amount: BigDecimal,
  val transactionType: TransactionType,
  val counterpartyOrMerchant: String?,
  val matchedCategoryId: Long?,
  val matchedCategoryName: String,
  val matchedAccountId: Long?,
  val accountHint: String?,
  val notes: String?,
  val confidenceLabel: String,
  val statusBanner: String? = null,
  val provider: AiProvider? = null,
  val modelName: String? = null,
  val attributionLabel: String? = null,
)

object VoiceDraftJsonParser {
  fun parseJson(
    rawJson: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<VoiceParsedDraft> = runCatching {
    val cleanJson = AiProviderClient.normalizeJsonPayload(rawJson)
    val json = JSONObject(cleanJson)
    val transcript = json.optString("transcript", "").trim()
    val detectedLanguage = json.optString("detectedLanguage", "English").trim().ifEmpty { "English" }
    val amountText = json.optString("amountText", "").trim()
    val parsedAmount =
      Money.parseEtb(amountText)?.takeIf { it > BigDecimal.ZERO }
        ?: throw IllegalArgumentException(
          "Could not extract a positive ETB amount from voice input (got \"$amountText\")."
        )

    val rawType = json.optString("transactionType", "EXPENSE").trim().uppercase()
    val txType =
      if (rawType == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE

    val counterparty =
      json
        .optString("counterpartyOrMerchant", "")
        .trim()
        .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    val accountHint =
      json
        .optString("accountHint", "")
        .trim()
        .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    val notes =
      json
        .optString("notes", "")
        .trim()
        .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    val requestedCategory = json.optString("categoryName", "Other").trim()
    val confidence =
      json
        .optString("confidenceLabel", "MEDIUM")
        .trim()
        .uppercase()
        .takeIf { it == "HIGH" || it == "MEDIUM" || it == "LOW" }
        ?: "MEDIUM"

    val selectableCategories = categories.filter { !it.isInternalTransfer }.ifEmpty { categories }

    // Honor learned person/merchant rules first (e.g., "Abeba" -> "Gym") even if AI picked "Other".
    val learnedRuleCategory =
      matchRuleCategory(
        counterparty = counterparty,
        transcript = transcript,
        categories = selectableCategories,
        rules = rules,
      )

    val matchedCategory =
      learnedRuleCategory
        ?: selectableCategories.firstOrNull { it.name.equals(requestedCategory, ignoreCase = true) }
        ?: selectableCategories.firstOrNull {
          requestedCategory.isNotEmpty() &&
            (it.name.contains(requestedCategory, ignoreCase = true) ||
              requestedCategory.contains(it.name, ignoreCase = true))
        }
        ?: selectableCategories.firstOrNull { it.name.equals("Other", ignoreCase = true) }
        ?: selectableCategories.firstOrNull()

    val matchedAccount = resolveAccount(accountHint, accounts)

    VoiceParsedDraft(
      transcript = transcript.ifEmpty { counterparty ?: "Voice Entry" },
      detectedLanguage = detectedLanguage,
      amount = Money.normalizeScale(parsedAmount),
      transactionType = txType,
      counterpartyOrMerchant = counterparty,
      matchedCategoryId = matchedCategory?.id,
      matchedCategoryName = matchedCategory?.name ?: requestedCategory.ifEmpty { "Other" },
      matchedAccountId = matchedAccount?.id,
      accountHint = accountHint,
      notes = notes,
      confidenceLabel = confidence,
    )
  }

  private fun matchRuleCategory(
    counterparty: String?,
    transcript: String,
    categories: List<Category>,
    rules: List<CategoryRule>,
  ): Category? {
    if (rules.isEmpty()) return null
    val categoriesById = categories.associateBy { it.id }
    val haystack = listOfNotNull(counterparty, transcript).joinToString(" ")
    val enabled =
      rules.filter { it.isEnabled && it.isUserLearned }.sortedWith(compareBy({ it.priority }, { it.id }))
    for (rule in enabled) {
      val pattern = rule.pattern.trim()
      if (pattern.isEmpty()) continue
      val hit =
        when (rule.matchType) {
          RuleMatchType.COUNTERPARTY_EXACT ->
            (!counterparty.isNullOrBlank() && counterparty.equals(pattern, ignoreCase = true)) ||
              Regex("""\b${Regex.escape(pattern)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(haystack)
          RuleMatchType.BILLER,
          RuleMatchType.KEYWORD -> haystack.contains(pattern, ignoreCase = true)
          RuleMatchType.SENDER -> false
        }
      if (hit && categoriesById.containsKey(rule.categoryId)) {
        return categoriesById[rule.categoryId]
      }
    }
    return null
  }

  fun resolveAccount(accountHint: String?, accounts: List<Account>): Account? {
    val active = accounts.filter { !it.isArchived }
    if (active.isEmpty()) return null

    val hint = accountHint?.trim()?.lowercase().orEmpty()
    if (hint.isNotEmpty()) {
      val targetSender =
        when {
          hint.contains("telebirr") ||
            hint.contains("tele birr") ||
            hint.contains("ቴሌብር") ||
            hint.contains("127") -> SenderType.TELEBIRR
          hint.contains("cbe") ||
            hint.contains("commercial bank") ||
            hint.contains("ንግድ ባንክ") -> SenderType.CBE
          hint.contains("boa") ||
            hint.contains("abyssinia") ||
            hint.contains("አቢሲኒያ") -> SenderType.BOA
          hint.contains("cash") ||
            hint.contains("wallet") ||
            hint.contains("ጥሬ ገንዘብ") -> SenderType.CUSTOM
          else -> null
        }

      active.firstOrNull { acc ->
        acc.displayName.lowercase().contains(hint) ||
          hint.contains(acc.displayName.lowercase()) ||
          (!acc.maskedNumber.isNullOrBlank() && hint.contains(acc.maskedNumber.takeLast(4).lowercase()))
      }?.let { return it }

      if (targetSender != null) {
        active.firstOrNull { it.senderType == targetSender }?.let { return it }
      }
    }

    return active.firstOrNull { it.senderType == SenderType.TELEBIRR } ?: active.firstOrNull()
  }
}

data class PreparedAiPayload(
  val featureLabel: String,
  val targetProvider: AiProvider?,
  val targetProviderLabel: String,
  val effectivePreferences: AiProviderPreferences,
  val request: AiTextRequest,
  val audioBytes: ByteArray? = null,
  val audioMimeType: String? = null,
  val categories: List<Category> = emptyList(),
  val accounts: List<Account> = emptyList(),
  val rules: List<CategoryRule> = emptyList(),
)

sealed interface AiStreamState {
  data object Idle : AiStreamState

  data object Loading : AiStreamState

  data class Streaming(
    val text: String,
    val provider: AiProvider? = null,
    val modelName: String? = null,
  ) : AiStreamState

  data class Success(
    val text: String,
    val provider: AiProvider? = null,
    val modelName: String? = null,
    val attributionLabel: String = "",
  ) : AiStreamState

  data class Error(val message: String) : AiStreamState
}

@Singleton
class BirrAiRepository @Inject constructor(
  private val aiProviderClient: AiProviderClient,
  private val preferencesRepository: UserPreferencesRepository,
) {

  private val categoryJsonSchema =
    Schema.obj(
      properties =
        mapOf(
          "categoryName" to
            Schema.string(
              description = "Exact category name chosen from the provided category list"
            ),
          "confidenceLabel" to
            Schema.enumeration(
              values = listOf("HIGH", "MEDIUM", "LOW"),
              description = "Confidence level in the suggested category",
            ),
          "rationale" to
            Schema.string(description = "One concise sentence explaining why this category fits"),
        ),
      optionalProperties = emptyList(),
    )

  private val voiceDraftSchema =
    Schema.obj(
      properties =
        mapOf(
          "transcript" to
            Schema.string(
              description =
                "Clean verbatim transcription of what the user said in English or Amharic"
            ),
          "detectedLanguage" to
            Schema.string(
              description = "Detected spoken or written language such as English, Amharic, or Mixed"
            ),
          "amountText" to
            Schema.string(
              description = "Numeric ETB amount only without currency words, e.g. '350.00' or '1250'"
            ),
          "transactionType" to
            Schema.enumeration(
              values = listOf("EXPENSE", "INCOME"),
              description = "EXPENSE if money was spent/paid, INCOME if money was received/earned",
            ),
          "counterpartyOrMerchant" to
            Schema.string(
              description = "Merchant, person, cafe, or source name if mentioned"
            ),
          "categoryName" to
            Schema.string(
              description = "Best matching category name chosen strictly from the provided allowed categories list"
            ),
          "accountHint" to
            Schema.string(
              description = "Account or wallet mentioned such as Telebirr, CBE, BOA, or Cash if spoken"
            ),
          "notes" to
            Schema.string(description = "Short descriptive memo summarizing the item or purpose"),
          "confidenceLabel" to
            Schema.enumeration(
              values = listOf("HIGH", "MEDIUM", "LOW"),
              description = "Confidence in extracting the amount and category accurately",
            ),
        ),
      optionalProperties = listOf("counterpartyOrMerchant", "accountHint", "notes"),
    )

  private suspend fun loadPreferences(): AiProviderPreferences {
    val prefs =
      runCatching { preferencesRepository.aiProviderPreferences.first() }
        .getOrDefault(AiProviderPreferences())
    val optOuts =
      runCatching { preferencesRepository.aiPrivacyOptOutProviders.first() }
        .getOrDefault(emptySet())
    return if (optOuts.isEmpty()) prefs
    else prefs.copy(enabledProviders = prefs.enabledProviders - optOuts)
  }

  private fun resolveProviderDisplay(
    effectivePrefs: AiProviderPreferences,
    audioOnly: Boolean = false,
  ): Pair<AiProvider?, String> {
    if (audioOnly) {
      return if (AiProvider.GEMINI in effectivePrefs.enabledProviders) {
        AiProvider.GEMINI to "${AiProvider.GEMINI.displayName} (${AiProvider.GEMINI.defaultModel})"
      } else {
        null to "Gemini disabled or opted out (Audio requires Gemini)"
      }
    }
    val candidate = aiProviderClient.resolveCandidateProviders(effectivePrefs).firstOrNull()
    val label =
      if (candidate != null) "${candidate.displayName} (${candidate.defaultModel})"
      else "No active AI provider enabled (opted out or missing key)"
    return candidate to label
  }

  private fun anonymizeForAi(input: String): String =
    SecureLogger.redactSecrets(input)
      .replace(Regex("""\+?251[79]\d{8}"""), "[PHONE_REDACTED]")
      .replace(Regex("""\b0[79]\d{8}\b"""), "[PHONE_REDACTED]")

  suspend fun prepareVoiceAudioPayload(
    audioBytes: ByteArray,
    mimeType: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<PreparedAiPayload> {
    if (audioBytes.isEmpty()) {
      return Result.failure(IllegalArgumentException("Audio clip is empty."))
    }
    val prefs = loadPreferences()
    val (targetProvider, targetLabel) = resolveProviderDisplay(prefs, audioOnly = true)
    val prompt =
      anonymizeForAi(
        buildVoicePrompt(spokenText = null, categories = categories, accounts = accounts, rules = rules)
      )
    val request =
      AiTextRequest(
        prompt = prompt,
        systemInstruction =
          "Return ONLY a JSON object with keys: transcript, detectedLanguage, amountText, transactionType, counterpartyOrMerchant, categoryName, accountHint, notes, confidenceLabel.",
        forceJson = true,
        firebaseSchema = voiceDraftSchema,
        maxOutputTokens = 512,
        timeoutMs = 35_000L,
      )
    return Result.success(
      PreparedAiPayload(
        featureLabel = "Voice Audio Entry",
        targetProvider = targetProvider,
        targetProviderLabel = targetLabel,
        effectivePreferences = prefs,
        request = request,
        audioBytes = audioBytes,
        audioMimeType = mimeType,
        categories = categories,
        accounts = accounts,
        rules = rules,
      )
    )
  }

  suspend fun executePreparedVoiceAudio(prepared: PreparedAiPayload): Result<VoiceParsedDraft> {
    val bytes = prepared.audioBytes
    val mime = prepared.audioMimeType
    if (bytes == null || bytes.isEmpty() || mime.isNullOrBlank()) {
      return Result.failure(IllegalArgumentException("Audio clip is empty."))
    }
    val execResult =
      aiProviderClient.executeAudioWithGemini(
        preferences = prepared.effectivePreferences,
        audioBytes = bytes,
        mimeType = mime,
        prompt = prepared.request.prompt,
        firebaseSchema = prepared.request.firebaseSchema,
        timeoutMs = prepared.request.timeoutMs,
      )
    return execResult.fold(
      onSuccess = { outcome ->
        VoiceDraftJsonParser.parseJson(
          outcome.text,
          prepared.categories,
          prepared.accounts,
          prepared.rules,
        ).map { draft ->
          draft.copy(
            provider = outcome.provider,
            modelName = outcome.modelName,
            attributionLabel = outcome.attributionLabel(),
            statusBanner = outcome.attributionLabel(),
          )
        }
      },
      onFailure = { Result.failure(it) },
    )
  }

  /**
   * Parses recorded M4A/AAC audio (English or Amharic / አማርኛ) with free-tier Gemini multimodal.
   * Reports the answering model name or exact categorized error (App Check 403, Quota 429, etc.).
   */
  suspend fun parseVoiceAudio(
    audioBytes: ByteArray,
    mimeType: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<VoiceParsedDraft> {
    val prepared =
      prepareVoiceAudioPayload(audioBytes, mimeType, categories, accounts, rules)
        .getOrElse { return Result.failure(it) }
    return executePreparedVoiceAudio(prepared)
  }

  suspend fun prepareVoiceTranscriptPayload(
    spokenText: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
    featureLabel: String = "Voice Text Entry",
  ): Result<PreparedAiPayload> {
    val cleanText = spokenText.trim()
    if (cleanText.isEmpty()) {
      return Result.failure(IllegalArgumentException("Speak or enter a transaction phrase first."))
    }
    val prefs = loadPreferences()
    val (targetProvider, targetLabel) = resolveProviderDisplay(prefs)
    val prompt =
      anonymizeForAi(
        buildVoicePrompt(
          spokenText = cleanText,
          categories = categories,
          accounts = accounts,
          rules = rules,
        )
      )
    val request =
      AiTextRequest(
        prompt = prompt,
        systemInstruction =
          "Return ONLY a JSON object with keys: transcript, detectedLanguage, amountText, transactionType, counterpartyOrMerchant, categoryName, accountHint, notes, confidenceLabel.",
        forceJson = true,
        firebaseSchema = voiceDraftSchema,
        maxOutputTokens = 512,
        timeoutMs = 35_000L,
      )
    return Result.success(
      PreparedAiPayload(
        featureLabel = featureLabel,
        targetProvider = targetProvider,
        targetProviderLabel = targetLabel,
        effectivePreferences = prefs,
        request = request,
        categories = categories,
        accounts = accounts,
        rules = rules,
      )
    )
  }

  suspend fun executePreparedVoiceTranscript(prepared: PreparedAiPayload): Result<VoiceParsedDraft> {
    val execResult =
      aiProviderClient.executeWithFallback(
        preferences = prepared.effectivePreferences,
        request = prepared.request,
      ) { raw ->
        VoiceDraftJsonParser.parseJson(
          raw,
          prepared.categories,
          prepared.accounts,
          prepared.rules,
        ).exceptionOrNull()?.localizedMessage
      }
    return execResult.fold(
      onSuccess = { outcome ->
        VoiceDraftJsonParser.parseJson(
          outcome.text,
          prepared.categories,
          prepared.accounts,
          prepared.rules,
        ).map { draft ->
          draft.copy(
            provider = outcome.provider,
            modelName = outcome.modelName,
            attributionLabel = outcome.attributionLabel(),
            statusBanner = outcome.attributionLabel(),
          )
        }
      },
      onFailure = { Result.failure(it) },
    )
  }

  /**
   * Parses typed or dictated English/Amharic transaction text across ordered AI providers
   * (Gemini free tier -> OpenAI -> DeepSeek -> Claude).
   * If all providers fail, returns an itemized failure listing every attempted provider and error reason.
   */
  suspend fun parseVoiceTranscript(
    spokenText: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<VoiceParsedDraft> {
    val prepared =
      prepareVoiceTranscriptPayload(spokenText, categories, accounts, rules)
        .getOrElse { return Result.failure(it) }
    return executePreparedVoiceTranscript(prepared)
  }

  /** Explicit user-triggered offline fallback when no AI provider is available. */
  fun parseOfflineSmartFallback(
    spokenText: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<VoiceParsedDraft> =
    SmartTransactionTextParser.parseText(spokenText, categories, accounts, rules).map { draft ->
      draft.copy(statusBanner = "Filled offline via local Smart Parser (no cloud AI used).")
    }

  private fun buildVoicePrompt(
    spokenText: String?,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule>,
  ): String {
    val allowedCategories =
      categories.filter { !it.isInternalTransfer }.map { it.name }.ifEmpty { categories.map { it.name } }
    val accountSummary =
      if (accounts.isEmpty()) "Cash Wallet (no bank/Telebirr accounts imported yet)"
      else accounts.joinToString(", ") { "${it.displayName} [${it.senderType.name}]" }
    val categoriesById = categories.associateBy { it.id }
    val personHints =
      rules
        .filter { it.isEnabled && it.isUserLearned }
        .take(15)
        .mapNotNull { r -> categoriesById[r.categoryId]?.name?.let { "${r.pattern} -> $it" } }

    return buildString {
      appendLine(
        "You are an Ethiopian Birr (ETB / ብር) personal finance parser supporting English and Amharic (አማርኛ)."
      )
      appendLine(
        "Extract a single personal finance transaction from the user's ${if (spokenText == null) "audio clip" else "utterance"} and return valid JSON."
      )
      appendLine("Required JSON keys: transcript, detectedLanguage, amountText, transactionType (EXPENSE or INCOME), counterpartyOrMerchant, categoryName, accountHint, notes, confidenceLabel (HIGH, MEDIUM, or LOW).")
      appendLine("Rules:")
      appendLine("- Choose categoryName STRICTLY from: ${allowedCategories.joinToString(", ")}")
      appendLine("- Known accounts: $accountSummary")
      if (personHints.isNotEmpty()) {
        appendLine("- User's saved people/payee rules: ${personHints.joinToString("; ")}")
      }
      appendLine("- Ethiopian terms: Telebirr/ቴሌብር, CBE/ንግድ ባንክ, BOA/አቢሲኒያ, birr/ብር.")
      appendLine("- Return amountText as plain decimal digits only (e.g. '350.00' or '1200').")
      if (spokenText != null) {
        appendLine("- Transcript: \"$spokenText\"")
      }
    }
  }

  suspend fun prepareCategorySuggestionPayload(
    transaction: Transaction,
    categories: List<Category>,
    rules: List<CategoryRule> = emptyList(),
  ): PreparedAiPayload {
    val prefs = loadPreferences()
    val (targetProvider, targetLabel) = resolveProviderDisplay(prefs)
    val allowedNames = categories.map { it.name }
    val categoriesById = categories.associateBy { it.id }
    val personHints =
      rules
        .filter { it.isEnabled && it.isUserLearned }
        .take(10)
        .mapNotNull { r -> categoriesById[r.categoryId]?.name?.let { "${r.pattern} -> $it" } }

    val prompt =
      anonymizeForAi(
        buildString {
          appendLine("Categorize this Ethiopian ETB transaction and return JSON with keys: categoryName, confidenceLabel (HIGH/MEDIUM/LOW), rationale.")
          appendLine("Choose strictly ONE categoryName from: ${allowedNames.joinToString(", ")}")
          appendLine("Channel: ${transaction.rawSender}, Type: ${transaction.type.name}, Amount ETB: ${transaction.amount.toPlainString()}")
          appendLine("Counterparty: ${transaction.counterpartyName ?: "Unknown"}, Biller: ${transaction.billerName ?: "None"}, Package: ${transaction.packageName ?: "None"}")
          if (personHints.isNotEmpty()) {
            appendLine("User rules: ${personHints.joinToString("; ")}")
          }
        }
      )

    val request =
      AiTextRequest(
        prompt = prompt,
        systemInstruction =
          "Return strictly valid JSON: {\"categoryName\":\"...\",\"confidenceLabel\":\"HIGH|MEDIUM|LOW\",\"rationale\":\"...\"}.",
        forceJson = true,
        firebaseSchema = categoryJsonSchema,
        maxOutputTokens = 256,
        timeoutMs = 30_000L,
      )
    return PreparedAiPayload(
      featureLabel = "Category Suggestion",
      targetProvider = targetProvider,
      targetProviderLabel = targetLabel,
      effectivePreferences = prefs,
      request = request,
      categories = categories,
      rules = rules,
    )
  }

  suspend fun executePreparedCategorySuggestion(
    prepared: PreparedAiPayload,
  ): Result<AiCategorySuggestion> {
    val execResult =
      aiProviderClient.executeWithFallback(
        preferences = prepared.effectivePreferences,
        request = prepared.request,
      ) { raw ->
        runCatching {
          val obj = JSONObject(AiProviderClient.normalizeJsonPayload(raw))
          require(obj.optString("categoryName", "").isNotBlank()) {
            "Missing categoryName in JSON response"
          }
        }.exceptionOrNull()?.localizedMessage
      }

    return execResult.map { outcome ->
      val json = JSONObject(AiProviderClient.normalizeJsonPayload(outcome.text))
      AiCategorySuggestion(
        categoryName = json.getString("categoryName"),
        confidenceLabel = json.optString("confidenceLabel", "MEDIUM"),
        rationale = json.optString("rationale", "Matched transaction metadata."),
        provider = outcome.provider,
        modelName = outcome.modelName,
        attributionLabel = outcome.attributionLabel(),
      )
    }
  }

  suspend fun suggestCategory(
    transaction: Transaction,
    categories: List<Category>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<AiCategorySuggestion> {
    val prepared = prepareCategorySuggestionPayload(transaction, categories, rules)
    return executePreparedCategorySuggestion(prepared)
  }

  fun buildSpendingInsightsPromptPreview(
    userQuestion: String,
    accounts: List<Account>,
    transactions: List<Transaction>,
    categories: List<Category>,
  ): String {
    val categoriesById = categories.associateBy { it.id }
    val accountSummaries =
      accounts.joinToString("\n") { acc ->
        "- ${acc.displayName} (${acc.senderType.name}): balance ${acc.currency} ${acc.currentBalance?.toPlainString() ?: "unknown"}"
      }
    val recentTxSummaries =
      transactions.take(30).joinToString("\n") { tx ->
        val cat = tx.categoryId?.let { categoriesById[it]?.name } ?: "Uncategorized"
        "- [${tx.type.name}] ${tx.currency} ${tx.amount.toPlainString()} (fees ${tx.totalFees.toPlainString()}) | $cat | ${tx.counterpartyName ?: tx.billerName ?: "Unknown"} | excluded=${tx.isExcludedFromTotals}"
      }

    return anonymizeForAi(
      buildString {
        appendLine("You are the Birr Tracker personal finance assistant. Answer concisely in plain English with ETB amounts.")
        appendLine("Exclude transactions marked excluded=true from income and expense totals.")
        appendLine("Accounts:")
        appendLine(accountSummaries.ifBlank { "- None imported yet" })
        appendLine("Recent parsed ledger entries (up to 30):")
        appendLine(recentTxSummaries.ifBlank { "- No transactions parsed yet" })
        appendLine("User question: $userQuestion")
      }
    )
  }

  suspend fun prepareSpendingInsightsPayload(
    userQuestion: String,
    accounts: List<Account>,
    transactions: List<Transaction>,
    categories: List<Category>,
  ): PreparedAiPayload {
    val prefs = loadPreferences()
    val (targetProvider, targetLabel) = resolveProviderDisplay(prefs)
    val prompt =
      buildSpendingInsightsPromptPreview(
        userQuestion = userQuestion,
        accounts = accounts,
        transactions = transactions,
        categories = categories,
      )
    val request =
      AiTextRequest(
        prompt = prompt,
        systemInstruction =
          "You are the Birr Tracker personal finance assistant. Answer concisely in plain English with ETB amounts.",
        forceJson = false,
        maxOutputTokens = 1024,
        timeoutMs = 35_000L,
      )
    return PreparedAiPayload(
      featureLabel = "AI Spending Insights",
      targetProvider = targetProvider,
      targetProviderLabel = targetLabel,
      effectivePreferences = prefs,
      request = request,
      accounts = accounts,
      categories = categories,
    )
  }

  fun executePreparedSpendingInsights(prepared: PreparedAiPayload): Flow<AiStreamState> =
    flow {
        emit(AiStreamState.Loading)
        val outcome =
          aiProviderClient.streamOrFallback(
            preferences = prepared.effectivePreferences,
            request = prepared.request,
            onStreamingChunk = { textSoFar, provider, modelName ->
              emit(AiStreamState.Streaming(textSoFar, provider, modelName))
            },
          )

        outcome.fold(
          onSuccess = { ok ->
            emit(
              AiStreamState.Success(
                text = ok.text,
                provider = ok.provider,
                modelName = ok.modelName,
                attributionLabel = ok.attributionLabel(),
              )
            )
          },
          onFailure = { error ->
            if (error is CancellationException) throw error
            SecureLogger.e(TAG, "Insights execution failed across configured providers", error)
            emit(
              AiStreamState.Error(
                error.localizedMessage
                  ?: AiErrorClassifier.formatCombinedFailure(emptyList())
              )
            )
          },
        )
      }
      .catch { error ->
        if (error is CancellationException) throw error
        SecureLogger.e(TAG, "Unexpected flow failure in insights stream", error)
        val classified =
          AiErrorClassifier.classifyThrowable(
            provider = AiProvider.GEMINI,
            modelName = AiProvider.GEMINI_FIREBASE_FREE_MODEL,
            error = error,
          )
        emit(AiStreamState.Error("${classified.kind.label}: ${classified.detail}"))
      }

  fun streamSpendingInsights(
    userQuestion: String,
    accounts: List<Account>,
    transactions: List<Transaction>,
    categories: List<Category>,
  ): Flow<AiStreamState> =
    flow {
      emit(AiStreamState.Loading)
      val prepared = prepareSpendingInsightsPayload(userQuestion, accounts, transactions, categories)
      executePreparedSpendingInsights(prepared).collect { emit(it) }
    }

  private companion object {
    const val TAG = "BirrAiRepo"
  }
}
