package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.core.ai.AiAllProvidersFailedException
import com.example.core.ai.AiFailureKind
import com.example.core.ai.AiGatewayResponse
import com.example.core.ai.AiHttpException
import com.example.core.ai.AiKeySecureStorage
import com.example.core.ai.AiKeyTestResult
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderClient
import com.example.core.ai.AiProviderConfigUi
import com.example.core.ai.AiProviderPreferences
import com.example.core.ai.AiRemoteGateway
import com.example.core.ai.AiTextRequest
import com.example.core.firebase.AppCheckProbeResult
import com.example.core.firebase.AppCheckStatusInfo
import com.example.core.logging.SecureLogger
import com.example.core.security.MasterKeyCipher
import com.example.data.ai.AiStreamState
import com.example.data.ai.BirrAiRepository
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.SenderType
import com.example.ui.phase2.AiProviderSettingsScreen
import com.example.ui.theme.BirrTrackerTheme
import com.google.firebase.ai.type.Schema
import java.io.File
import java.math.BigDecimal
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class MultiProviderAiAndKeystoreTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun keyStorage_encryptsAtRest_masksKeys_and_secureLoggerRedactsSecrets() {
    val tempDir = Files.createTempDirectory("birr_ai_keystore_test").toFile()
    try {
      val keyFile = File(tempDir, AiKeySecureStorage.KEY_FILE_NAME)
      val storage = AiKeySecureStorage(keyFile, JvmAesGcmCipher())

      val geminiSecret = "AIzaSyExampleKey1234567890"
      val openAiSecret = "sk-proj-TestOpenAiKey987654321"
      val claudeSecret = "sk-ant-TestClaudeSecret654321"

      storage.saveKey(AiProvider.GEMINI, geminiSecret)
      storage.saveKey(AiProvider.OPENAI, openAiSecret)
      storage.saveKey(AiProvider.CLAUDE, claudeSecret)

      // Disk file must be encrypted (zero plaintext occurrence)
      val rawDiskString = keyFile.readBytes().decodeToString()
      assertFalse(rawDiskString.contains(openAiSecret))
      assertFalse(rawDiskString.contains(claudeSecret))
      assertFalse(rawDiskString.contains(geminiSecret))

      assertEquals(openAiSecret, storage.getKey(AiProvider.OPENAI))
      assertEquals(claudeSecret, storage.getKey(AiProvider.CLAUDE))
      assertEquals("sk-p••••4321", storage.getMaskedPreview(AiProvider.OPENAI))

      storage.clearKey(AiProvider.OPENAI)
      assertNull(storage.getKey(AiProvider.OPENAI))

      val redacted =
        SecureLogger.redactSecrets(
          "Error calling Gemini key $geminiSecret or OpenAI Bearer $openAiSecret"
        )
      assertFalse(redacted.contains("AIzaSy"))
      assertFalse(redacted.contains("sk-proj"))
      assertTrue(redacted.contains("[REDACTED_KEY]"))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun defaultFreeGeminiModel_answersAndAttributesProperly() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_free_gemini").toFile()
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      val gateway = FakeAiRemoteGateway()
      val client = AiProviderClient(storage, gateway)

      val result =
        client
          .executeWithFallback(
            preferences = AiProviderPreferences(),
            request = AiTextRequest(prompt = "Hello", forceJson = false),
          )
          .getOrThrow()

      assertEquals(AiProvider.GEMINI, result.provider)
      assertTrue(result.modelName in AiProvider.FREE_GEMINI_MODELS)
      assertFalse(AiProvider.FREE_GEMINI_MODELS.any { it.contains("2.5") })
      assertEquals(AiProvider.GEMINI_FIREBASE_FREE_MODEL, result.modelName)
      assertEquals("gemini-3.5-flash-lite", AiProvider.GEMINI_DIRECT_FREE_MODEL)
      assertEquals("Answered by Gemini (${AiProvider.GEMINI_FIREBASE_FREE_MODEL})", result.attributionLabel())

      // Verify personal Gemini key tests against gemini-3.5-flash-lite (not 2.5)
      val testRes = client.testProviderKey(AiProvider.GEMINI, "AIzaSyPersonalTestKey123456")
      assertTrue(testRes.isSuccess)
      assertEquals("gemini-3.5-flash-lite", testRes.modelName)
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun personalGeminiRestFailure_fallsBackToFirebaseAiFreeTierModel() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_rest_to_firebase").toFile()
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      storage.saveKey(AiProvider.GEMINI, "AIzaSyPersonalKeyFail404")

      val gateway =
        FakeAiRemoteGateway().apply {
          geminiRestFailure =
            AiHttpException(
              404,
              AiProvider.GEMINI,
              AiProvider.GEMINI_DIRECT_FREE_MODEL,
              "Model not found",
            )
          firebaseResponse = "Firebase AI Logic OK"
        }
      val client = AiProviderClient(storage, gateway)

      val result =
        client
          .executeWithFallback(
            preferences = AiProviderPreferences(),
            request = AiTextRequest(prompt = "Categorize transfer", forceJson = false),
          )
          .getOrThrow()

      assertEquals(AiProvider.GEMINI, result.provider)
      assertEquals(AiProvider.GEMINI_FIREBASE_FREE_MODEL, result.modelName)
      assertEquals("Firebase AI Logic OK", result.text)
      assertTrue(gateway.calledProviders.contains("gemini_rest"))
      assertTrue(gateway.calledProviders.contains("gemini"))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun fallbackUsesUserOrderedProviders_whenGeminiDisabledOrFails() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_fallback_test").toFile()
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      storage.saveKey(AiProvider.OPENAI, "sk-proj-test-openai-key")
      storage.saveKey(AiProvider.DEEPSEEK, "sk-test-deepseek-key")
      storage.saveKey(AiProvider.CLAUDE, "sk-ant-test-claude-key")

      val gateway =
        FakeAiRemoteGateway().apply {
          firebaseFailure =
            AiHttpException(403, AiProvider.GEMINI, AiProvider.GEMINI_FIREBASE_FREE_MODEL, "Firebase App Check token invalid")
          deepSeekFailure = SocketTimeoutException("Read timed out")
          openAiResponse =
            """{"transcript":"Paid 800 birr to Abeba for gym","detectedLanguage":"English","amountText":"800","transactionType":"EXPENSE","counterpartyOrMerchant":"Abeba","categoryName":"Gym","accountHint":"Telebirr","notes":"Monthly gym","confidenceLabel":"HIGH"}"""
        }
      val client = AiProviderClient(storage, gateway)

      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = TestScope(UnconfinedTestDispatcher()),
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val prefsRepo = UserPreferencesRepository(dataStore)
      prefsRepo.setAiProviderOrder(
        listOf(AiProvider.GEMINI, AiProvider.DEEPSEEK, AiProvider.OPENAI, AiProvider.CLAUDE)
      )
      prefsRepo.setAiProviderEnabled(AiProvider.GEMINI, true)
      prefsRepo.setAiProviderEnabled(AiProvider.DEEPSEEK, true)
      prefsRepo.setAiProviderEnabled(AiProvider.OPENAI, true)

      val aiRepo = BirrAiRepository(client, prefsRepo)
      val categories =
        listOf(
          Category(id = 1L, name = "Food", iconKey = "restaurant", colorHex = 0xFF0F5C46),
          Category(id = 2L, name = "Gym", iconKey = "fitness", colorHex = 0xFF0F5C46),
        )
      val accounts =
        listOf(
          Account(
            id = 1L,
            senderType = SenderType.TELEBIRR,
            senderKey = "127",
            maskedNumber = null,
            accountKey = "TELEBIRR:127",
            displayName = "Telebirr",
            currentBalance = BigDecimal("5000.00"),
            lastBalanceUpdatedAt = null,
          )
        )

      val draft =
        aiRepo
          .parseVoiceTranscript("Paid 800 birr to Abeba for gym", categories, accounts)
          .getOrThrow()

      // Attempted Gemini -> failed App Check 403 -> DeepSeek -> timed out -> OpenAI succeeded!
      assertEquals(listOf("gemini", "gemini", "deepseek", "openai"), gateway.calledProviders)
      assertEquals(AiProvider.OPENAI, draft.provider)
      assertEquals(AiProvider.OPENAI.defaultModel, draft.modelName)
      assertTrue(draft.attributionLabel.orEmpty().contains("Answered by OpenAI (ChatGPT)"))
      assertTrue(draft.attributionLabel.orEmpty().contains("Fallback after Gemini"))

      // Now disable Gemini completely and check DeepSeek works when not failing
      gateway.calledProviders.clear()
      gateway.deepSeekFailure = null
      gateway.deepSeekResponse = "Summary: ETB 800 spent at Gym."
      prefsRepo.setAiProviderEnabled(AiProvider.GEMINI, false)

      val streamStates = aiRepo.streamSpendingInsights("Summary?", accounts, emptyList(), categories).toList()
      val successState = streamStates.filterIsInstance<AiStreamState.Success>().last()
      assertEquals(AiProvider.DEEPSEEK, successState.provider)
      assertTrue(successState.attributionLabel.contains("Answered by DeepSeek"))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun allProvidersFail_returnsOneCombinedMessageListingEveryCause_withoutUnexpectedError() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_all_fail").toFile()
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      storage.saveKey(AiProvider.OPENAI, "sk-bad-openai")
      storage.saveKey(AiProvider.DEEPSEEK, "sk-exhausted-deepseek")
      storage.saveKey(AiProvider.CLAUDE, "sk-offline-claude")

      val gateway =
        FakeAiRemoteGateway().apply {
          firebaseFailure =
            IllegalStateException("403 Firebase App Check attestation rejected")
          openAiFailure =
            AiHttpException(401, AiProvider.OPENAI, AiProvider.OPENAI.defaultModel, "Incorrect API key provided")
          deepSeekFailure =
            AiHttpException(429, AiProvider.DEEPSEEK, AiProvider.DEEPSEEK.defaultModel, "Quota exceeded")
          claudeFailure = UnknownHostException("api.anthropic.com")
        }
      val client = AiProviderClient(storage, gateway)

      val prefs =
        AiProviderPreferences(
          providerOrder = listOf(AiProvider.GEMINI, AiProvider.OPENAI, AiProvider.DEEPSEEK, AiProvider.CLAUDE),
          enabledProviders = setOf(AiProvider.GEMINI, AiProvider.OPENAI, AiProvider.DEEPSEEK, AiProvider.CLAUDE),
        )

      val failure =
        client
          .executeWithFallback(prefs, AiTextRequest(prompt = "Analyze"))
          .exceptionOrNull() as AiAllProvidersFailedException

      val msg = failure.message
      assertFalse(msg.contains("unexpected error", ignoreCase = true))
      assertTrue(msg.contains("All configured AI providers failed"))
      assertTrue(msg.contains(AiFailureKind.APP_CHECK_FAILED.label))
      assertTrue(msg.contains(AiFailureKind.INVALID_KEY.label))
      assertTrue(msg.contains(AiFailureKind.QUOTA_EXCEEDED.label))
      assertTrue(msg.contains(AiFailureKind.NETWORK_UNAVAILABLE.label))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun aiProviderSettingsScreen_rendersTestSaveReorderAndSecurityNotice() {
    val configs =
      listOf(
        AiProviderConfigUi(AiProvider.GEMINI, true, false, null, AiProvider.GEMINI_FIREBASE_FREE_MODEL, true, 0),
        AiProviderConfigUi(AiProvider.OPENAI, false, false, null, AiProvider.OPENAI.defaultModel, false, 1),
        AiProviderConfigUi(AiProvider.DEEPSEEK, false, false, null, AiProvider.DEEPSEEK.defaultModel, false, 2),
        AiProviderConfigUi(AiProvider.CLAUDE, false, false, null, AiProvider.CLAUDE.defaultModel, false, 3),
      )
    var testedProvider: AiProvider? = null
    var testedKey: String? = null
    var savedProvider: AiProvider? = null
    var movedProvider: Pair<AiProvider, Int>? = null

    composeTestRule.setContent {
      BirrTrackerTheme {
        AiProviderSettingsScreen(
          providerConfigs = configs,
          testResults =
            mapOf(
              AiProvider.OPENAI to
                AiKeyTestResult(AiProvider.OPENAI, "gpt-4o-mini", true, "OpenAI key verified with model gpt-4o-mini.")
            ),
          testingProvider = null,
          appCheckStatus =
            AppCheckStatusInfo(
              isInitialized = true,
              isDebugBuild = true,
              activeProviderName = "DebugAppCheckProviderFactory (Test Build)",
              hasDebugTokenPersisted = true,
              hasRecaptchaSiteKey = true,
            ),
          appCheckProbeResult =
            AppCheckProbeResult(true, "DebugAppCheckProviderFactory", "Valid App Check token issued."),
          isProbingAppCheck = false,
          onTestKey = { p, k ->
            testedProvider = p
            testedKey = k
          },
          onSaveKey = { p, _ -> savedProvider = p },
          onClearKey = {},
          onToggleEnabled = { _, _ -> },
          onMoveProvider = { p, d -> movedProvider = p to d },
          onProbeAppCheck = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("gemini_active_model_badge")
      .assertTextContains(AiProvider.GEMINI_FIREBASE_FREE_MODEL, substring = true)
    composeTestRule.onNodeWithTag("app_check_probe_banner").assertIsDisplayed()

    val listNode = composeTestRule.onNodeWithTag("ai_provider_settings_list")
    listNode.performScrollToNode(hasTestTag("ai_move_up_deepseek"))
    composeTestRule.onNodeWithTag("ai_move_up_deepseek").performClick()
    assertEquals(AiProvider.DEEPSEEK to -1, movedProvider)

    listNode.performScrollToNode(hasTestTag("ai_provider_card_openai"))
    composeTestRule.onNodeWithTag("ai_key_input_openai").performTextInput("sk-proj-testkey")
    composeTestRule.onNodeWithTag("ai_test_btn_openai").performClick()
    assertEquals(AiProvider.OPENAI, testedProvider)
    assertEquals("sk-proj-testkey", testedKey)

    composeTestRule.onNodeWithTag("ai_save_btn_openai").performClick()
    assertEquals(AiProvider.OPENAI, savedProvider)

    listNode.performScrollToNode(hasTestTag("ai_security_notice_card"))
    composeTestRule.onNodeWithTag("ai_security_notice_card").assertIsDisplayed()
  }

  @Test
  fun aiProviderSettingsScreen_personalGeminiKey_doesNotDuplicateFallbackModelLabel() {
    val configs =
      listOf(
        AiProviderConfigUi(
          provider = AiProvider.GEMINI,
          isEnabled = true,
          hasSavedKey = true,
          maskedKeyPreview = "AIza••••5678",
          activeModelName = AiProvider.GEMINI_DIRECT_FREE_MODEL,
          isFreeTierOnly = true,
          priorityIndex = 0,
        )
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        AiProviderSettingsScreen(
          providerConfigs = configs,
          testResults = emptyMap(),
          testingProvider = null,
          appCheckStatus =
            AppCheckStatusInfo(
              isInitialized = true,
              isDebugBuild = true,
              activeProviderName = "DebugAppCheckProviderFactory (Test Build)",
              hasDebugTokenPersisted = true,
              hasRecaptchaSiteKey = true,
            ),
          appCheckProbeResult = null,
          isProbingAppCheck = false,
          onTestKey = { _, _ -> },
          onSaveKey = { _, _ -> },
          onClearKey = {},
          onToggleEnabled = { _, _ -> },
          onMoveProvider = { _, _ -> },
          onProbeAppCheck = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("gemini_active_model_badge")
      .assertTextContains(
        "Gemini Free-Tier Model: gemini-3.5-flash-lite (fallback: gemini-3.5-flash-lite (Firebase AI))"
      )
  }

  private class FakeAiRemoteGateway : AiRemoteGateway {
    val calledProviders = mutableListOf<String>()
    var firebaseFailure: Throwable? = null
    var geminiRestFailure: Throwable? = null
    var openAiFailure: Throwable? = null
    var deepSeekFailure: Throwable? = null
    var claudeFailure: Throwable? = null

    var firebaseResponse = "Free-tier Gemini OK"
    var openAiResponse = "OpenAI OK"
    var deepSeekResponse = "DeepSeek OK"
    var claudeResponse = "Claude OK"

    override suspend fun generateWithFirebaseAi(modelName: String, request: AiTextRequest): AiGatewayResponse {
      calledProviders += "gemini"
      firebaseFailure?.let { throw it }
      return AiGatewayResponse(firebaseResponse, modelName)
    }

    override suspend fun generateAudioWithFirebaseAi(
      modelName: String,
      audioBytes: ByteArray,
      mimeType: String,
      prompt: String,
      firebaseSchema: Schema?,
      timeoutMs: Long,
    ): AiGatewayResponse {
      calledProviders += "gemini_audio"
      firebaseFailure?.let { throw it }
      return AiGatewayResponse(firebaseResponse, modelName)
    }

    override suspend fun streamWithFirebaseAi(modelName: String, prompt: String): Flow<String> {
      calledProviders += "gemini_stream"
      firebaseFailure?.let { throw it }
      return flowOf(firebaseResponse)
    }

    override suspend fun generateWithGeminiRest(
      apiKey: String,
      modelName: String,
      request: AiTextRequest,
    ): AiGatewayResponse {
      calledProviders += "gemini_rest"
      (geminiRestFailure ?: firebaseFailure)?.let { throw it }
      return AiGatewayResponse(firebaseResponse, modelName)
    }

    override suspend fun generateAudioWithGeminiRest(
      apiKey: String,
      modelName: String,
      audioBytes: ByteArray,
      mimeType: String,
      prompt: String,
      timeoutMs: Long,
    ): AiGatewayResponse {
      calledProviders += "gemini_rest_audio"
      firebaseFailure?.let { throw it }
      return AiGatewayResponse(firebaseResponse, modelName)
    }

    override suspend fun generateWithOpenAiCompatible(
      provider: AiProvider,
      endpointUrl: String,
      apiKey: String,
      modelName: String,
      request: AiTextRequest,
    ): AiGatewayResponse {
      calledProviders += provider.storageKey
      if (provider == AiProvider.OPENAI) {
        openAiFailure?.let { throw it }
        return AiGatewayResponse(openAiResponse, modelName)
      } else {
        deepSeekFailure?.let { throw it }
        return AiGatewayResponse(deepSeekResponse, modelName)
      }
    }

    override suspend fun generateWithClaude(
      apiKey: String,
      modelName: String,
      request: AiTextRequest,
    ): AiGatewayResponse {
      calledProviders += "claude"
      claudeFailure?.let { throw it }
      return AiGatewayResponse(claudeResponse, modelName)
    }

    override suspend fun probeAppCheck(): String? = null
  }

  private class JvmAesGcmCipher : MasterKeyCipher {
    override val isHardwareKeystoreBacked: Boolean = false
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun encrypt(plaintext: ByteArray): ByteArray {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val encrypted = cipher.doFinal(plaintext)
      return ByteBuffer.allocate(4 + iv.size + encrypted.size).putInt(iv.size).put(iv).put(encrypted).array()
    }

    override fun decrypt(blob: ByteArray): ByteArray {
      val buffer = ByteBuffer.wrap(blob)
      val ivLen = buffer.int
      val iv = ByteArray(ivLen).also { buffer.get(it) }
      val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      return cipher.doFinal(encrypted)
    }
  }
}
