package com.example.ui.phase7

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.LockoutPolicy
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.data.local.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppLockUiState(
  val securityConfig: SecuritySettingsConfig = SecuritySettingsConfig(),
  val hasLoadedSettings: Boolean = false,
  val isLocked: Boolean = false,
  val enteredPin: String = "",
  val failedAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
  val cooldownRemainingSeconds: Int = 0,
  val errorMessage: String? = null,
)

@HiltViewModel
class AppLockViewModel @Inject constructor(
  private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AppLockUiState())
  val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

  private var initializedColdLock = false
  private var backgroundedAtMillis: Long? = null
  private var suppressNextAutoLock = false
  private var cooldownJob: Job? = null

  init {
    viewModelScope.launch {
      preferencesRepository.securitySettings.collect { config ->
        _uiState.update { current ->
          val shouldLockOnColdStart =
            if (!initializedColdLock) {
              initializedColdLock = true
              config.appLockEnabled && config.hasPinConfigured
            } else {
              current.isLocked && config.appLockEnabled && config.hasPinConfigured
            }
          current.copy(
            securityConfig = config,
            hasLoadedSettings = true,
            isLocked = shouldLockOnColdStart,
          )
        }
      }
    }
  }

  fun onDigitPressed(digit: Char, nowMillis: Long = System.currentTimeMillis()) {
    if (!digit.isDigit()) return
    val current = _uiState.value
    if (!current.isLocked) return

    val remaining = LockoutPolicy.remainingCooldownSeconds(current.lockoutUntilMillis, nowMillis)
    if (remaining > 0) {
      _uiState.update {
        it.copy(
          cooldownRemainingSeconds = remaining,
          errorMessage = "Vault temporarily locked. Wait ${remaining}s.",
        )
      }
      return
    }

    val targetLength = current.securityConfig.pinLength.coerceIn(
      PinHashManager.MIN_PIN_LENGTH,
      PinHashManager.MAX_PIN_LENGTH,
    )
    if (current.enteredPin.length >= targetLength) return

    val updatedPin = current.enteredPin + digit
    _uiState.update { it.copy(enteredPin = updatedPin, errorMessage = null) }

    if (updatedPin.length == targetLength) {
      verifyEnteredPin(updatedPin, nowMillis)
    }
  }

  fun onBackspace() {
    _uiState.update { current ->
      if (current.enteredPin.isEmpty()) current
      else current.copy(enteredPin = current.enteredPin.dropLast(1), errorMessage = null)
    }
  }

  fun onClearPin() {
    _uiState.update { it.copy(enteredPin = "", errorMessage = null) }
  }

  private fun verifyEnteredPin(candidatePin: String, nowMillis: Long) {
    val current = _uiState.value
    val config = current.securityConfig
    val matched = PinHashManager.verifyPin(candidatePin, config.pinHashB64, config.pinSaltB64)
    if (matched) {
      cooldownJob?.cancel()
      _uiState.update {
        it.copy(
          isLocked = false,
          enteredPin = "",
          failedAttempts = 0,
          lockoutUntilMillis = 0L,
          cooldownRemainingSeconds = 0,
          errorMessage = null,
        )
      }
    } else {
      val outcome = LockoutPolicy.evaluateFailedAttempt(current.failedAttempts, nowMillis)
      val attemptsLeft = (LockoutPolicy.MAX_ATTEMPTS_BEFORE_LOCKOUT - outcome.failedCount).coerceAtLeast(0)
      val msg =
        if (outcome.triggeredLockout) {
          "Too many failed attempts. Wait 30s before retrying."
        } else {
          "Incorrect PIN ($attemptsLeft attempt${if (attemptsLeft == 1) "" else "s"} left)."
        }
      _uiState.update {
        it.copy(
          enteredPin = "",
          failedAttempts = outcome.failedCount,
          lockoutUntilMillis = outcome.lockoutUntilMillis,
          cooldownRemainingSeconds =
            if (outcome.triggeredLockout) 30 else 0,
          errorMessage = msg,
        )
      }
      if (outcome.triggeredLockout) {
        startCooldownTicker(outcome.lockoutUntilMillis)
      }
    }
  }

  private fun startCooldownTicker(lockoutUntilMillis: Long) {
    cooldownJob?.cancel()
    cooldownJob =
      viewModelScope.launch {
        while (true) {
          delay(1_000L)
          val remaining =
            LockoutPolicy.remainingCooldownSeconds(lockoutUntilMillis, System.currentTimeMillis())
          _uiState.update { it.copy(cooldownRemainingSeconds = remaining) }
          if (remaining <= 0) {
            _uiState.update {
              it.copy(
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                errorMessage = null,
              )
            }
            break
          }
        }
      }
  }

  fun onBiometricSuccess() {
    cooldownJob?.cancel()
    _uiState.update {
      it.copy(
        isLocked = false,
        enteredPin = "",
        failedAttempts = 0,
        lockoutUntilMillis = 0L,
        cooldownRemainingSeconds = 0,
        errorMessage = null,
      )
    }
  }

  fun onBiometricError(message: String) {
    _uiState.update { it.copy(errorMessage = message) }
  }

  fun lockNow() {
    val config = _uiState.value.securityConfig
    if (!config.hasPinConfigured) return
    _uiState.update { it.copy(isLocked = true, enteredPin = "", errorMessage = null) }
  }

  fun suppressNextBackgroundLock() {
    suppressNextAutoLock = true
  }

  fun onAppBackgrounded(nowMillis: Long = System.currentTimeMillis()) {
    backgroundedAtMillis = nowMillis
  }

  fun onAppResumed(nowMillis: Long = System.currentTimeMillis()) {
    val bgTime = backgroundedAtMillis
    backgroundedAtMillis = null
    if (suppressNextAutoLock) {
      suppressNextAutoLock = false
      return
    }
    val config = _uiState.value.securityConfig
    if (LockoutPolicy.shouldAutoLockOnResume(config, bgTime, nowMillis)) {
      _uiState.update { it.copy(isLocked = true, enteredPin = "", errorMessage = null) }
    }
  }

  override fun onCleared() {
    super.onCleared()
    cooldownJob?.cancel()
  }
}
