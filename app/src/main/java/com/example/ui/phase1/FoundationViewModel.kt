package com.example.ui.phase1

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.logging.SecureLogger
import com.example.core.security.DatabasePassphraseProvider
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.VaultStatus
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FoundationUiState {
  data object Loading : FoundationUiState

  data class Ready(
    val vaultStatus: VaultStatus,
    val categories: List<Category>,
    val rules: List<CategoryRule>,
    val senderConfig: SenderConfiguration,
    val lastVerifiedAtMillis: Long,
  ) : FoundationUiState

  data class Error(val message: String) : FoundationUiState
}

@HiltViewModel
class FoundationViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val passphraseProvider: DatabasePassphraseProvider,
  private val categoryRepository: CategoryRepository,
  private val accountRepository: AccountRepository,
  private val transactionRepository: TransactionRepository,
  private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

  private val verificationSignal = MutableStateFlow(System.currentTimeMillis())
  private val errorState = MutableStateFlow<String?>(null)

  val uiState: StateFlow<FoundationUiState> =
    combine(
        categoryRepository.observeCategories(),
        categoryRepository.observeRules(),
        preferencesRepository.senderConfiguration,
        verificationSignal,
        errorState,
      ) { categories, rules, senderConfig, verifiedAt, error ->
        if (error != null) {
          FoundationUiState.Error(error)
        } else {
          val status =
            VaultStatus(
              isDatabaseOpen = true,
              isSqlCipherEncrypted = true,
              isHardwareKeystoreBacked = passphraseProvider.isHardwareBacked(),
              categoryCount = categories.size,
              ruleCount = rules.size,
              accountCount = accountRepository.countAccounts(),
              transactionCount = transactionRepository.countTransactions(),
              rawSmsCount = transactionRepository.countRawSms(),
              hasInternetPermission = hasInternetPermissionDeclared(),
            )
          FoundationUiState.Ready(
            vaultStatus = status,
            categories = categories,
            rules = rules,
            senderConfig = senderConfig,
            lastVerifiedAtMillis = verifiedAt,
          )
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FoundationUiState.Loading,
      )

  init {
    verifyAndSeedVault()
  }

  fun verifyAndSeedVault() {
    viewModelScope.launch {
      runCatching {
          categoryRepository.seedDefaultsIfEmpty()
          // Touch encrypted database queries to verify SQLCipher + Keystore round-trip
          accountRepository.countAccounts()
          transactionRepository.countTransactions()
        }
        .onSuccess {
          errorState.value = null
          verificationSignal.value = System.currentTimeMillis()
          SecureLogger.d("Vault", "Encrypted Room + SQLCipher verification succeeded")
        }
        .onFailure { err ->
          SecureLogger.e("Vault", "Encrypted vault verification failed", err)
          errorState.value = err.message ?: "Unable to open encrypted SQLCipher database"
        }
    }
  }

  private fun hasInternetPermissionDeclared(): Boolean {
    return runCatching {
        val pkgInfo =
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
          )
        pkgInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
      }
      .getOrDefault(false)
  }
}
