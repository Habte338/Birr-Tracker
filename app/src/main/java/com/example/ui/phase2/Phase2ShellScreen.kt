package com.example.ui.phase2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Phase2ShellScreen(
  currentUserId: String,
  auth: FirebaseAuth,
  modifier: Modifier = Modifier,
  viewModel: Phase2ViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }

  LaunchedEffect(currentUserId) {
    viewModel.bindAuthenticatedUser(currentUserId)
  }

  val tabs =
    listOf(
      Triple(stringResource(R.string.nav_scanner), Icons.Filled.Sms, "tab_scanner"),
      Triple(stringResource(R.string.nav_senders), Icons.Filled.Search, "tab_senders"),
      Triple(stringResource(R.string.nav_review_ai), Icons.Filled.AutoAwesome, "tab_review_ai"),
    )

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useRail = maxWidth >= 840.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
            )
          },
          actions = {
            IconButton(
              onClick = {
                scope.launch {
                  withContext(NonCancellable) {
                    viewModel.stopCloudListeners()
                    runCatching {
                      CredentialManager.create(context)
                        .clearCredentialState(ClearCredentialStateRequest())
                    }
                    auth.signOut()
                  }
                }
              },
              modifier = Modifier.testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = stringResource(R.string.action_sign_out),
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar {
            tabs.forEachIndexed { index, (label, icon, tag) ->
              NavigationBarItem(
                selected = selectedTab == index,
                onClick = { selectedTab = index },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                modifier = Modifier.testTag(tag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail {
            tabs.forEachIndexed { index, (label, icon, tag) ->
              NavigationRailItem(
                selected = selectedTab == index,
                onClick = { selectedTab = index },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                modifier = Modifier.testTag(tag),
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val contentModifier = Modifier.widthIn(max = 720.dp).fillMaxSize()
          when (selectedTab) {
            0 ->
              SmsScannerTab(
                state = uiState,
                onSelectRange = viewModel::selectScanRange,
                onScanInbox = viewModel::scanDeviceInbox,
                onIngestSample = viewModel::ingestSampleOrRawSms,
                modifier = contentModifier,
              )
            1 ->
              DetectSendersTab(
                state = uiState,
                onDetectSenders = viewModel::detectRecentSenders,
                onBindSender = viewModel::bindSenderToChannel,
                onAddOwnPhone = viewModel::addOwnPhoneNumber,
                onRemoveOwnPhone = viewModel::removeOwnPhoneNumber,
                onAddOwnName = viewModel::addOwnNameAlias,
                onRemoveOwnName = viewModel::removeOwnNameAlias,
                modifier = contentModifier,
              )
            else ->
              ReviewSyncAiTab(
                currentUserId = currentUserId,
                state = uiState,
                onSyncCloud = viewModel::syncLedgerToCloud,
                onAskGemini = viewModel::askGeminiInsights,
                onSuggestCategoryWithAi = viewModel::suggestCategoryWithAi,
                onApplyCategory = viewModel::assignTransactionCategory,
                modifier = contentModifier,
              )
          }
        }
      }
    }
  }
}
