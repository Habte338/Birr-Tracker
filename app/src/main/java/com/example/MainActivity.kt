package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.firebase.configureAppCheck
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.BiometricPromptHelper
import com.example.core.security.createSafeLocalizedContext
import com.example.core.security.safeGetString
import com.example.ui.auth.AuthScreen
import com.example.ui.phase3.Phase3ShellScreen
import com.example.ui.phase7.AppLockScreen
import com.example.ui.phase7.AppLockViewModel
import com.example.ui.theme.BirrTrackerTheme
import com.example.widget.BirrSummaryWidgetProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

  private val appLockViewModel: AppLockViewModel by viewModels()
  private val startDestinationFlow = MutableStateFlow<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    updateStartDestinationFromIntent(intent)
    window.setFlags(
      WindowManager.LayoutParams.FLAG_SECURE,
      WindowManager.LayoutParams.FLAG_SECURE,
    )
    enableEdgeToEdge()
    setContent {
      val lockState by appLockViewModel.uiState.collectAsStateWithLifecycle()
      val pendingDestination by startDestinationFlow.collectAsStateWithLifecycle()
      val isDarkTheme =
        when (lockState.securityConfig.themeMode) {
          AppThemeMode.SYSTEM -> isSystemInDarkTheme()
          AppThemeMode.LIGHT -> false
          AppThemeMode.DARK -> true
        }
      com.example.domain.model.Money.activeNumberFormat = lockState.securityConfig.numberFormat
      val baseContext = LocalContext.current
      val languageTag = lockState.securityConfig.appLanguage.languageTag
      val localizedContext =
        remember(baseContext, languageTag) {
          createSafeLocalizedContext(baseContext, languageTag)
        }

      CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
      ) {
        BirrTrackerTheme(
          darkTheme = isDarkTheme,
          isAmharic = lockState.securityConfig.appLanguage == AppLanguage.AMHARIC,
          reduceMotionOverride = lockState.securityConfig.reduceMotionEnabled,
          animationModeOverride = lockState.securityConfig.animationMode,
          hapticsEnabled = lockState.securityConfig.hapticsEnabled,
        ) {
          AppNavigation(
            activity = this,
            appLockViewModel = appLockViewModel,
            startDestination = pendingDestination,
            onConsumeStartDestination = { startDestinationFlow.value = null },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    configureAppCheck(this, intent)
    updateStartDestinationFromIntent(intent)
  }

  private fun updateStartDestinationFromIntent(intent: Intent?) {
    val dest = intent?.getStringExtra(BirrSummaryWidgetProvider.EXTRA_START_DESTINATION)
    if (!dest.isNullOrBlank()) {
      startDestinationFlow.value = dest
      intent.removeExtra(BirrSummaryWidgetProvider.EXTRA_START_DESTINATION)
    }
  }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
    trySend(firebaseAuth.currentUser)
  }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun AppNavigation(
  activity: FragmentActivity,
  appLockViewModel: AppLockViewModel,
  startDestination: String? = null,
  onConsumeStartDestination: () -> Unit = {},
  auth: FirebaseAuth = Firebase.auth,
) {
  val currentUser by
    auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val lockState by appLockViewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current
  val biometricStatus = remember(activity) { BiometricPromptHelper.checkStatus(activity) }

  LaunchedEffect(lockState.securityConfig.flagSecureEnabled) {
    if (lockState.securityConfig.flagSecureEnabled) {
      activity.window.setFlags(
        WindowManager.LayoutParams.FLAG_SECURE,
        WindowManager.LayoutParams.FLAG_SECURE,
      )
    } else {
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }

  DisposableEffect(lifecycleOwner, activity) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_STOP -> {
          if (!activity.isChangingConfigurations) {
            appLockViewModel.onAppBackgrounded()
          }
        }
        Lifecycle.Event.ON_START -> {
          appLockViewModel.onAppResumed()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var isOfflineMode by rememberSaveable { mutableStateOf(false) }
  val user = currentUser
  if (user == null && !isOfflineMode) {
    AuthScreen(
      auth = auth,
      onContinueOffline = { isOfflineMode = true }
    )
  } else {
    val activeUserId = user?.uid ?: "local_offline_user"
    if (!lockState.hasLoadedSettings) {
      Surface(modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          CircularProgressIndicator()
        }
      }
    } else if (lockState.isLocked) {
      AppLockScreen(
        state = lockState,
        biometricStatus = biometricStatus,
        onDigitPressed = { digit -> appLockViewModel.onDigitPressed(digit) },
        onBackspace = appLockViewModel::onBackspace,
        onClearPin = appLockViewModel::onClearPin,
        onRequestBiometric = {
          BiometricPromptHelper.launchPrompt(
            activity = activity,
            title = activity.safeGetString(R.string.app_name, "Birr Tracker"),
            subtitle = "Verify your biometric credential to unlock",
            negativeButtonText = "Use App PIN",
            onSuccess = appLockViewModel::onBiometricSuccess,
            onFallbackToPin = {},
            onError = appLockViewModel::onBiometricError,
          )
        },
      )
    } else {
      key(activeUserId) {
        Phase3ShellScreen(
          currentUserId = activeUserId,
          auth = auth,
          onLockNow = appLockViewModel::lockNow,
          onSuppressNextBackgroundLock = appLockViewModel::suppressNextBackgroundLock,
          startDestination = startDestination,
          onConsumeStartDestination = onConsumeStartDestination,
        )
      }
    }
  }
}
