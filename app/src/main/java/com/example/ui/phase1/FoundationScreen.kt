package com.example.ui.phase1

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.Money
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.VaultStatus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SemanticIncome

@Composable
fun FoundationRoute(
  viewModel: FoundationViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  FoundationScreen(
    state = state,
    onVerifyClick = viewModel::verifyAndSeedVault,
  )
}

@Composable
fun FoundationScreen(
  state: FoundationUiState,
  onVerifyClick: () -> Unit,
) {
  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .navigationBarsPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      when (state) {
        FoundationUiState.Loading -> {
          Box(
            modifier = Modifier.fillMaxSize().testTag("vault_loading"),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }

        is FoundationUiState.Error -> {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Encrypted Vault Error",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.error,
            )
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodyMedium,
            )
            Button(
              onClick = onVerifyClick,
              modifier = Modifier.testTag("retry_vault_button"),
            ) {
              Text(text = stringResource(R.string.action_verify_vault))
            }
          }
        }

        is FoundationUiState.Ready -> {
          val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 640.dp)
              .testTag("foundation_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            item { HeroVaultCard(status = state.vaultStatus, onVerifyClick = onVerifyClick) }
            item { VaultMetricsCard(status = state.vaultStatus) }
            item { SeededCategoriesCard(categories = state.categories) }
            item {
              SeededRulesCard(
                rules = state.rules,
                categoriesById = categoriesById,
              )
            }
            item { SenderConfigCard(config = state.senderConfig) }
            item { PrivacyGuaranteeCard(hasInternet = state.vaultStatus.hasInternetPermission) }
          }
        }
      }
    }
  }
}

@Composable
private fun HeroVaultCard(
  status: VaultStatus,
  onVerifyClick: () -> Unit,
) {
  val gradient =
    Brush.linearGradient(
      colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.84f),
      )
    )
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("hero_vault_card"),
    shape = RoundedCornerShape(24.dp),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .background(gradient)
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = "Encrypted Vault",
          tint = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.phase_one_badge),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
        )
      }

      Text(
        text = stringResource(R.string.phase_one_headline),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Text(
        text = stringResource(R.string.phase_one_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = Money.formatEtb(Money.ZERO),
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.secondaryContainer,
        )

        Button(
          onClick = onVerifyClick,
          modifier = Modifier.testTag("verify_vault_button"),
          colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.onPrimary,
            contentColor = MaterialTheme.colorScheme.primary,
          ),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = stringResource(R.string.action_verify_vault))
        }
      }

      if (status.isDatabaseOpen && status.isSqlCipherEncrypted) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "Verified",
            tint = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              if (status.isHardwareKeystoreBacked) {
                "SQLCipher 4 + AndroidKeyStore AES-256 active"
              } else {
                "SQLCipher active"
              },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
          )
        }
      }
    }
  }
}

@Composable
private fun VaultMetricsCard(status: VaultStatus) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SectionHeader(
        icon = Icons.Filled.Shield,
        title = stringResource(R.string.vault_status_title),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MetricTile(
          label = "Categories",
          value = status.categoryCount.toString(),
          modifier = Modifier.weight(1f).testTag("metric_categories"),
        )
        MetricTile(
          label = "Rules",
          value = status.ruleCount.toString(),
          modifier = Modifier.weight(1f).testTag("metric_rules"),
        )
        MetricTile(
          label = "Accounts",
          value = status.accountCount.toString(),
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "Ledger",
          value = status.transactionCount.toString(),
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun MetricTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeededCategoriesCard(categories: List<Category>) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("seeded_categories_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SectionHeader(
        icon = Icons.Outlined.Category,
        title = stringResource(R.string.seeded_categories_title),
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        categories.forEach { category ->
          Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(Color(category.colorHex))
              )
              Text(
                text = category.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SeededRulesCard(
  rules: List<CategoryRule>,
  categoriesById: Map<Long, Category>,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("seeded_rules_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SectionHeader(
        icon = Icons.Outlined.Rule,
        title = stringResource(R.string.seeded_rules_title),
      )
      rules.forEachIndexed { index, rule ->
        val categoryName = categoriesById[rule.categoryId]?.name ?: "Unknown"
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "\"${rule.pattern}\"",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = categoryName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        if (index < rules.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        }
      }
    }
  }
}

@Composable
private fun SenderConfigCard(config: SenderConfiguration) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SectionHeader(
        icon = Icons.Outlined.Sms,
        title = stringResource(R.string.sender_config_title),
      )
      SenderRow("Telebirr", config.telebirrSenders.joinToString(", "))
      SenderRow("Bank of Abyssinia", config.boaSenders.joinToString(", "))
      SenderRow("CBE", config.cbeSenders.joinToString(", "))
    }
  }
}

@Composable
private fun SenderRow(bank: String, senders: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = bank,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = senders,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun PrivacyGuaranteeCard(hasInternet: Boolean) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("privacy_guarantee_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SectionHeader(
        icon = Icons.Outlined.WifiOff,
        title = stringResource(R.string.privacy_pledge_title),
      )
      Text(
        text = stringResource(R.string.privacy_pledge_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text =
          if (!hasInternet) {
            "MANIFEST AUDIT: INTERNET PERMISSION ABSENT"
          } else {
            "MANIFEST AUDIT WARNING: INTERNET PERMISSION DETECTED"
          },
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.labelMedium,
        color = if (!hasInternet) SemanticIncome else MaterialTheme.colorScheme.error,
      )
    }
  }
}

@Composable
private fun SectionHeader(
  icon: ImageVector,
  title: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
