package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.AiGatewayResponse
import com.example.core.ai.AiKeySecureStorage
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderClient
import com.example.core.ai.AiRemoteGateway
import com.example.core.ai.AiTextRequest
import com.example.core.security.AnimationMode
import com.example.core.security.BiometricHardwareStatus
import com.example.core.security.LockoutPolicy
import com.example.core.security.MasterKeyCipher
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.data.ai.BirrAiRepository
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.remote.CloudSyncGuard
import com.example.data.remote.CloudSyncRepository
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.ui.features.MoreHubScreen
import com.example.ui.features.SettingsHubScreen
import com.example.ui.phase2.PendingAiActionKind
import com.example.ui.phase2.PendingAiConfirmation
import com.example.ui.phase2.Phase2UiState
import com.example.ui.phase2.ReviewSyncAiTab
import com.example.ui.phase3.AiPayloadConfirmationDialog
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase7.AppLockScreen
import com.example.ui.phase7.AppLockUiState
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.phase7.SetPinDialog
import com.example.ui.theme.BirrTrackerTheme
import com.example.ui.theme.LocalAnimationMode
import com.example.ui.theme.LocalReduceMotion
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class Stage2Step1Test {

  @get:Rule
  val composeTestRule = createComposeRule()

  // --- Item 1: PIN length 4 to 7 digits ---

  @Test
  fun item1_pinHashManager_accepts4To7Digits_rejects3And8Digits() {
    assertEquals(4, PinHashManager.MIN_PIN_LENGTH)
    assertEquals(7, PinHashManager.MAX_PIN_LENGTH)

    assertTrue(PinHashManager.isValidPinFormat("1234"))
    assertTrue(PinHashManager.isValidPinFormat("1234567"))
    assertFalse(PinHashManager.isValidPinFormat("123"))
    assertFalse(PinHashManager.isValidPinFormat("12345678"))

    val rec7 = PinHashManager.hashPin("1234567")
    assertTrue(PinHashManager.verifyPin("1234567", rec7.hashB64, rec7.saltB64))
    assertFalse(PinHashManager.verifyPin("1234560", rec7.hashB64, rec7.saltB64))

    // Verify legacy 4..6 digit PINs still verify cleanly
    val rec6 = PinHashManager.hashPin("123456")
    assertTrue(PinHashManager.verifyPin("123456", rec6.hashB64, rec6.saltB64))
  }

  @Test
  fun item1_setPinDialog_validates3And8Digits_andSaves7DigitPin() {
    var savedPin: String? = null
    composeTestRule.setContent {
      BirrTrackerTheme {
        SetPinDialog(
          onDismiss = {},
          onSave = { pin ->
            savedPin = pin
            null
          },
        )
      }
    }

    // 3 digits rejected
    composeTestRule.onNodeWithTag("set_pin_input").performTextReplacement("123")
    composeTestRule.onNodeWithTag("confirm_pin_input").performTextReplacement("123")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_error").assertIsDisplayed()
    assertNull(savedPin)

    // 8 digits rejected (input exceeds MAX_PIN_LENGTH = 7, so state stays at 3 digits and fails validation)
    composeTestRule.onNodeWithTag("set_pin_input").performTextReplacement("12345678")
    composeTestRule.onNodeWithTag("confirm_pin_input").performTextReplacement("12345678")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_error").assertIsDisplayed()
    assertNull(savedPin)

    // 7 digits accepted and saved
    composeTestRule.onNodeWithTag("set_pin_input").performTextReplacement("1234567")
    composeTestRule.onNodeWithTag("confirm_pin_input").performTextReplacement("1234567")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("1234567", savedPin)

    // 4 digits also accepted and saved
    savedPin = null
    composeTestRule.onNodeWithTag("set_pin_input").performTextReplacement("2580")
    composeTestRule.onNodeWithTag("confirm_pin_input").performTextReplacement("2580")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("2580", savedPin)
  }

  @Test
  fun item1_appLockScreen_rendersConfigured7DigitPinPrompt() {
    composeTestRule.setContent {
      BirrTrackerTheme {
        AppLockScreen(
          state =
            AppLockUiState(
              isLocked = true,
              securityConfig =
                SecuritySettingsConfig(
                  appLockEnabled = true,
                  pinHashB64 = "hash",
                  pinSaltB64 = "salt",
                  pinLength = 7,
                ),
            ),
          biometricStatus = BiometricHardwareStatus.NO_HARDWARE,
          onDigitPressed = {},
          onBackspace = {},
          onClearPin = {},
          onRequestBiometric = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Enter your 7-digit PIN to access your Birr ledger.").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pin_dots_row").assertIsDisplayed()
  }

  // --- Item 2: Auto-lock 15-minute (900 s) option ---

  @Test
  fun item2_autoLockTimeout_persists900s_andSelects15MinChip() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_autolock_900").toFile()
    val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val repo = UserPreferencesRepository(dataStore)
      repo.saveAppPin("2580", enableAppLock = true)
      repo.setAutoLockTimeoutSeconds(900)

      val cfg = repo.securitySettings.first()
      assertEquals(900, cfg.autoLockTimeoutSeconds)

      val t0 = 1_700_000_000_000L
      assertFalse(LockoutPolicy.shouldAutoLockOnResume(cfg, t0, t0 + 899_000L))
      assertTrue(LockoutPolicy.shouldAutoLockOnResume(cfg, t0, t0 + 900_000L))
    } finally {
      dsScope.cancel()
      tempDir.deleteRecursively()
    }

    var selectedTimeout: Int? = null
    composeTestRule.setContent {
      BirrTrackerTheme {
        SecuritySettingsTab(
          state =
            BirrTrackerUiState(
              securitySettings =
                SecuritySettingsConfig(
                  appLockEnabled = true,
                  pinHashB64 = "hash",
                  pinSaltB64 = "salt",
                  autoLockTimeoutSeconds = 30,
                ),
              notificationSettings = NotificationSettingsConfig(),
            ),
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = { selectedTimeout = it },
          onLockNow = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("timeout_chip_900"))
    composeTestRule.onNodeWithTag("timeout_chip_900").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithText("15 min").assertIsDisplayed()
    composeTestRule.onNodeWithTag("timeout_chip_900").performClick()
    composeTestRule.waitForIdle()
    assertEquals(900, selectedTimeout)
  }

  // --- Item 3: Unified Settings entry under More + 6 groups + Reports + backup & ai_privacy routes ---

  @Test
  fun item3_moreHubAndSettingsHub_routeAll6Groups_reportsBackupAndAiPrivacyDirectly() {
    val moreDestinations = mutableListOf<String>()
    val settingsDestinations = mutableListOf<String>()
    var showSettings by mutableStateOf(false)

    composeTestRule.setContent {
      BirrTrackerTheme {
        if (!showSettings) {
          MoreHubScreen(
            onNavigateSubFeature = { key ->
              moreDestinations += key
              if (key == "settings") showSettings = true
            },
          )
        } else {
          SettingsHubScreen(
            securitySettings = SecuritySettingsConfig(),
            cloudSyncEnabled = true,
            onSelectAnimationMode = {},
            onToggleCloudSync = {},
            onNavigateDestination = { settingsDestinations += it },
            onBack = { showSettings = false },
          )
        }
      }
    }

    // More hub has Encrypted Backup & AI Privacy directly + unified Settings
    composeTestRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("hub_item_backup"))
    composeTestRule.onNodeWithTag("hub_item_backup").performClick()
    composeTestRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("hub_item_ai_privacy"))
    composeTestRule.onNodeWithTag("hub_item_ai_privacy").performClick()
    composeTestRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("hub_item_settings"))
    composeTestRule.onNodeWithTag("hub_item_settings").performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf("backup", "ai_privacy", "settings"), moreDestinations)

    // Settings hub renders all 6 required groups + Reports & Export + Backup + AI Privacy
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_appearance"))
    composeTestRule.onNodeWithText("Appearance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_security"))
    composeTestRule.onNodeWithText("Security").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_accounts_sms"))
    composeTestRule.onNodeWithText("Accounts & SMS").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_ai"))
    composeTestRule.onNodeWithText("AI").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_item_ai_privacy"))
    composeTestRule.onNodeWithTag("settings_item_ai_privacy").performClick()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_notifications"))
    composeTestRule.onNodeWithText("Notifications").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_backup_data"))
    composeTestRule.onNodeWithText("Backup & Data").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_item_backup"))
    composeTestRule.onNodeWithTag("settings_item_backup").performClick()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_item_reports"))
    composeTestRule.onNodeWithTag("settings_item_reports").performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf("ai_privacy", "backup", "reports"), settingsDestinations)
  }

  // --- Item 4: Cloud sync on/off ---

  @Test
  fun item4_cloudSyncPreferenceAndGuard_blocksUploadWhenOff_andDisablesSyncButton() = runBlocking {
    val context: Context = ApplicationProvider.getApplicationContext()
    val tempDir = Files.createTempDirectory("birr_cloud_sync_guard").toFile()
    val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    val db = Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java).allowMainThreadQueries().build()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val prefs = UserPreferencesRepository(dataStore)
      // Default is ON
      assertTrue(prefs.cloudSyncEnabled.first())
      assertTrue(CloudSyncGuard.isSyncEnabled(prefs))

      val app =
        FirebaseApp.getApps(context).firstOrNull()
          ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
              .setApiKey("AIzaSyDummyKeyForRobolectricTest")
              .setApplicationId("1:1234567890:android:abcdef")
              .setProjectId("birr-tracker-test")
              .build(),
          )
      val auth = FirebaseAuth.getInstance(app)
      auth.signOut()
      val firestore = FirebaseFirestore.getInstance(app)
      val repo =
        CloudSyncRepository(
          db = firestore,
          auth = auth,
          accountDao = db.accountDao(),
          categoryDao = db.categoryDao(),
          categoryRuleDao = db.categoryRuleDao(),
          transactionDao = db.transactionDao(),
          budgetDao = db.budgetDao(),
          loanDao = db.loanDao(),
          databaseSeeder = DatabaseSeeder(db.categoryDao(), db.categoryRuleDao()),
          preferencesRepository = prefs,
        )

      // When ON and unauthenticated, sync attempts requireSignedInOwner and fails
      assertTrue(repo.syncAndRestoreLedger("uid-123").isFailure)

      // Turn Cloud Sync OFF -> guard prevents any upload/sync/auth/DB work cleanly
      prefs.setCloudSyncEnabled(false)
      assertFalse(prefs.cloudSyncEnabled.first())
      assertFalse(CloudSyncGuard.isSyncEnabled(prefs))

      val syncOffResult = repo.syncAndRestoreLedger("uid-123").getOrThrow()
      assertEquals(0, syncOffResult.uploadedCount)
      assertEquals(0, syncOffResult.restoredCount)
      assertEquals(0, db.categoryDao().count())

      val pushOffResult = repo.pushDirtyChangesOnly("uid-123").getOrThrow()
      assertEquals(0, pushOffResult.uploadedCount)
      assertFalse(pushOffResult.preferencesSynced)
    } finally {
      db.close()
      dsScope.cancel()
      tempDir.deleteRecursively()
    }

    var toggledTo: Boolean? = null
    composeTestRule.setContent {
      BirrTrackerTheme {
        ReviewSyncAiTab(
          currentUserId = "uid-123",
          state = Phase2UiState(cloudSyncEnabled = false),
          onSyncCloud = {},
          onAskGemini = {},
          onSuggestCategoryWithAi = {},
          onApplyCategory = { _, _ -> },
          onToggleCloudSync = { toggledTo = it },
        )
      }
    }

    composeTestRule.onNodeWithText("Sync off").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sync_cloud_button").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("cloud_sync_enabled_switch").performClick()
    composeTestRule.waitForIdle()
    assertEquals(true, toggledTo)
  }

  // --- Item 5: AI payload preview with confirm (same request object + cancel sends nothing + opt-out) ---

  @Test
  fun item5_aiPrepareAndConfirm_sendsExactPreparedRequestObject_andRespectsOptOut() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_confirm_obj").toFile()
    val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      storage.saveKey(AiProvider.OPENAI, "sk-proj-test-openai-key")
      val gateway = RecordingGateway().apply {
        openAiResponse = """{"categoryName":"Food","confidenceLabel":"HIGH","rationale":"Lunch cafe"}"""
      }
      val client = AiProviderClient(storage, gateway)
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val prefsRepo = UserPreferencesRepository(dataStore)
      prefsRepo.setAiProviderOrder(listOf(AiProvider.GEMINI, AiProvider.OPENAI, AiProvider.DEEPSEEK, AiProvider.CLAUDE))
      prefsRepo.setAiProviderEnabled(AiProvider.GEMINI, true)
      prefsRepo.setAiProviderEnabled(AiProvider.OPENAI, true)
      // Opt out Gemini -> next allowed configured provider must be OpenAI
      prefsRepo.setAiPrivacyOptOut(AiProvider.GEMINI, true)

      val aiRepo = BirrAiRepository(client, prefsRepo)
      val tx =
        Transaction(
          id = 10L,
          accountId = 1L,
          amount = BigDecimal("180.00"),
          totalDebited = BigDecimal("180.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          counterpartyName = "Cafe 0911223344",
          dedupeHash = "hash10",
          timestamp = 1_700_000_000_000L,
          rawSender = "Telebirr",
          parseConfidence = ParseConfidence.HIGH,
        )
      val categories = listOf(Category(id = 1L, name = "Food", iconKey = "restaurant", colorHex = 0xFF0F5C46))

      // Step 1: Prepare payload (NOTHING sent yet)
      val prepared = aiRepo.prepareCategorySuggestionPayload(tx, categories)
      assertTrue(gateway.calledProviders.isEmpty())
      assertTrue(gateway.capturedRequests.isEmpty())
      assertEquals(AiProvider.OPENAI, prepared.targetProvider)
      assertFalse(prepared.request.prompt.contains("0911223344"))
      assertTrue(prepared.request.prompt.contains("[PHONE_REDACTED]"))

      // Step 2: Execute prepared payload -> exact same AiTextRequest instance is sent
      val outcome = aiRepo.executePreparedCategorySuggestion(prepared).getOrThrow()
      assertEquals("Food", outcome.categoryName)
      assertEquals(AiProvider.OPENAI, outcome.provider)
      assertEquals(listOf("openai"), gateway.calledProviders)
      assertEquals(1, gateway.capturedRequests.size)
      assertSame(prepared.request, gateway.capturedRequests.single())
    } finally {
      dsScope.cancel()
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun item5_aiConfirmDialog_cancelSendsNothing_sendExecutesExactPayload() = runBlocking {
    val tempDir = Files.createTempDirectory("birr_ai_dialog_ui").toFile()
    val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    try {
      val storage = AiKeySecureStorage(File(tempDir, "keys.bin"), JvmAesGcmCipher())
      val gateway = RecordingGateway().apply {
        firebaseResponse = """{"transcript":"Lunch 250","detectedLanguage":"English","amountText":"250","transactionType":"EXPENSE","counterpartyOrMerchant":"Tomoca","categoryName":"Food","accountHint":"Cash","notes":"Coffee","confidenceLabel":"HIGH"}"""
      }
      val client = AiProviderClient(storage, gateway)
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val prefsRepo = UserPreferencesRepository(dataStore)
      val aiRepo = BirrAiRepository(client, prefsRepo)
      val categories = listOf(Category(id = 1L, name = "Food", iconKey = "restaurant", colorHex = 0xFF0F5C46))
      val accounts =
        listOf(
          Account(
            id = 1L,
            senderType = SenderType.CUSTOM,
            senderKey = "CASH",
            maskedNumber = null,
            accountKey = "CUSTOM:CASH",
            displayName = "Cash Wallet",
            currentBalance = BigDecimal("1000.00"),
            lastBalanceUpdatedAt = null,
          )
        )

      val prepared = aiRepo.prepareVoiceTranscriptPayload("Spent 250 birr at Tomoca", categories, accounts).getOrThrow()
      var activeConfirmation by mutableStateOf<PendingAiConfirmation?>(
        PendingAiConfirmation(payload = prepared, kind = PendingAiActionKind.VoiceTranscript)
      )
      var sendCount = 0

      composeTestRule.setContent {
        BirrTrackerTheme {
          activeConfirmation?.let { pending ->
            AiPayloadConfirmationDialog(
              confirmation = pending,
              onCancel = { activeConfirmation = null },
              onConfirmSend = {
                sendCount++
                val toSend = pending.payload
                activeConfirmation = null
                runBlocking { aiRepo.executePreparedVoiceTranscript(toSend) }
              },
            )
          }
        }
      }

      // Dialog displays provider name & exact payload; nothing sent yet
      composeTestRule.onNodeWithTag("ai_confirm_send_dialog").assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_confirm_provider_name").assertIsDisplayed()
      composeTestRule.onNodeWithText(prepared.targetProviderLabel).assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_confirm_payload_text").assertIsDisplayed()
      assertTrue(gateway.capturedRequests.isEmpty())

      // Press Cancel -> nothing sent
      composeTestRule.onNodeWithTag("ai_confirm_cancel_btn").performClick()
      composeTestRule.waitForIdle()
      assertEquals(0, sendCount)
      assertTrue(gateway.capturedRequests.isEmpty())
      assertEquals(0, composeTestRule.onAllNodesWithTag("ai_confirm_send_dialog").fetchSemanticsNodes().size)

      // Re-open with same prepared payload and press Send -> exact same AiTextRequest sent
      activeConfirmation = PendingAiConfirmation(payload = prepared, kind = PendingAiActionKind.VoiceTranscript)
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("ai_confirm_send_btn").performClick()
      composeTestRule.waitForIdle()
      assertEquals(1, sendCount)
      assertEquals(1, gateway.capturedRequests.size)
      assertSame(prepared.request, gateway.capturedRequests.single())
    } finally {
      dsScope.cancel()
      tempDir.deleteRecursively()
    }
  }

  // --- Item 6: Animation setting Full / Reduced / Off ---

  @Test
  fun item6_animationMode_followsSystemDefault_persistsAll3Modes_andWiresReduceMotion() = runBlocking {
    // System reduce motion helper behavior when unset (animationMode == null)
    val unsetConfig = SecuritySettingsConfig(animationMode = null, reduceMotionEnabled = false)
    assertEquals(AnimationMode.FULL, unsetConfig.effectiveAnimationMode(systemReduceMotion = false))
    assertFalse(unsetConfig.isReduceMotionActive(systemReduceMotion = false))
    assertEquals(AnimationMode.REDUCED, unsetConfig.effectiveAnimationMode(systemReduceMotion = true))
    assertTrue(unsetConfig.isReduceMotionActive(systemReduceMotion = true))

    val tempDir = Files.createTempDirectory("birr_anim_mode").toFile()
    val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
      val repo = UserPreferencesRepository(dataStore)
      assertNull(repo.securitySettings.first().animationMode)

      repo.setAnimationMode(AnimationMode.REDUCED)
      val reducedCfg = repo.securitySettings.first()
      assertEquals(AnimationMode.REDUCED, reducedCfg.animationMode)
      assertTrue(reducedCfg.reduceMotionEnabled)

      repo.setAnimationMode(AnimationMode.OFF)
      val offCfg = repo.securitySettings.first()
      assertEquals(AnimationMode.OFF, offCfg.animationMode)
      assertTrue(offCfg.reduceMotionEnabled)

      repo.setAnimationMode(AnimationMode.FULL)
      val fullCfg = repo.securitySettings.first()
      assertEquals(AnimationMode.FULL, fullCfg.animationMode)
      assertFalse(fullCfg.reduceMotionEnabled)
    } finally {
      dsScope.cancel()
      tempDir.deleteRecursively()
    }

    var observedMode: AnimationMode? = null
    var observedReduceMotion: Boolean? = null
    var modeOverride by mutableStateOf<AnimationMode?>(AnimationMode.OFF)
    var selectedChipMode: AnimationMode? = null

    composeTestRule.setContent {
      BirrTrackerTheme(animationModeOverride = modeOverride) {
        observedMode = LocalAnimationMode.current
        observedReduceMotion = LocalReduceMotion.current
        SecuritySettingsTab(
          state =
            BirrTrackerUiState(
              securitySettings = SecuritySettingsConfig(animationMode = modeOverride),
              notificationSettings = NotificationSettingsConfig(),
            ),
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = {},
          onLockNow = {},
          onSelectAnimationMode = { selectedChipMode = it },
        )
      }
    }

    assertEquals(AnimationMode.OFF, observedMode)
    assertEquals(true, observedReduceMotion)

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("anim_mode_reduced"))
    composeTestRule.onNodeWithTag("anim_mode_reduced").performClick()
    composeTestRule.waitForIdle()
    assertEquals(AnimationMode.REDUCED, selectedChipMode)

    composeTestRule.onNodeWithTag("anim_mode_full").performClick()
    composeTestRule.waitForIdle()
    assertEquals(AnimationMode.FULL, selectedChipMode)

    modeOverride = AnimationMode.FULL
    composeTestRule.waitForIdle()
    assertEquals(AnimationMode.FULL, observedMode)
    assertEquals(false, observedReduceMotion)
  }

  private class RecordingGateway : AiRemoteGateway {
    val calledProviders = mutableListOf<String>()
    val capturedRequests = mutableListOf<AiTextRequest>()
    var firebaseResponse = "Firebase AI OK"
    var openAiResponse = "OpenAI OK"

    override suspend fun generateWithFirebaseAi(modelName: String, request: AiTextRequest): AiGatewayResponse {
      calledProviders += "gemini"
      capturedRequests += request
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
      return AiGatewayResponse(firebaseResponse, modelName)
    }

    override suspend fun streamWithFirebaseAi(modelName: String, prompt: String): Flow<String> {
      calledProviders += "gemini_stream"
      return flowOf(firebaseResponse)
    }

    override suspend fun generateWithGeminiRest(
      apiKey: String,
      modelName: String,
      request: AiTextRequest,
    ): AiGatewayResponse {
      calledProviders += "gemini_rest"
      capturedRequests += request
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
      capturedRequests += request
      return AiGatewayResponse(openAiResponse, modelName)
    }

    override suspend fun generateWithClaude(
      apiKey: String,
      modelName: String,
      request: AiTextRequest,
    ): AiGatewayResponse {
      calledProviders += "claude"
      capturedRequests += request
      return AiGatewayResponse("Claude OK", modelName)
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
