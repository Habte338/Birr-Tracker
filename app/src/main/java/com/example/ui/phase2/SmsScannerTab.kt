package com.example.ui.phase2

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.sms.InboxScanRange
import com.example.domain.parser.SmsFixturesCatalog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsScannerTab(
  state: Phase2UiState,
  onSelectRange: (InboxScanRange) -> Unit,
  onScanInbox: () -> Unit,
  onIngestSample: (String, String, Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val requiredSmsPermissions = remember {
    buildList {
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          add(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
      .toTypedArray()
  }

  var hasSmsPermissions by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
          PackageManager.PERMISSION_GRANTED
    )
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
      hasSmsPermissions =
        grants[Manifest.permission.READ_SMS] == true &&
          grants[Manifest.permission.RECEIVE_SMS] == true
    }

  val defaultFixture = remember { SmsFixturesCatalog.realFixtures.first() }
  var senderInput by remember { mutableStateOf(defaultFixture.senderAddress) }
  var bodyInput by remember { mutableStateOf(defaultFixture.rawBody) }
  var sampleTimestamp by remember { mutableStateOf(defaultFixture.receivedAtMillis) }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Summary Status Strip
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MetricTile(
        label = "Parsed Tx",
        value = state.transactions.size.toString(),
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = "Accounts",
        value = state.accounts.size.toString(),
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = "Needs Review",
        value = state.transactions.count { it.needsReview }.toString(),
        modifier = Modifier.weight(1f),
      )
    }

    // SMS Permissions & Inbox Scan Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = if (hasSmsPermissions) Icons.Filled.CheckCircle else Icons.Filled.Sms,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.sms_permission_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
        }

        Text(
          text = stringResource(R.string.sms_permission_rationale),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!hasSmsPermissions) {
          Button(
            onClick = { permissionLauncher.launch(requiredSmsPermissions) },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("grant_sms_permissions_button"),
          ) {
            Text(stringResource(R.string.action_grant_sms_permissions))
          }
        } else {
          Text(
            text = "Inbox Scan Window",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            InboxScanRange.entries.forEach { range ->
              FilterChip(
                selected = state.actions.selectedScanRange == range,
                onClick = { onSelectRange(range) },
                label = { Text(range.label) },
                modifier = Modifier.testTag("scan_range_${range.name.lowercase()}"),
              )
            }
          }

          Button(
            onClick = onScanInbox,
            enabled = !state.actions.isScanningInbox,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("scan_inbox_button"),
          ) {
            if (state.actions.isScanningInbox) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
            } else {
              Icon(Icons.Filled.Inbox, contentDescription = null)
              Text(
                text = "  " + stringResource(R.string.action_scan_inbox),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }

    // Interactive Fixture & Raw SMS Tester Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.fixture_tester_title),
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = stringResource(R.string.fixture_tester_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SmsFixturesCatalog.realFixtures.forEach { fixture ->
            AssistChip(
              onClick = {
                senderInput = fixture.senderAddress
                bodyInput = fixture.rawBody
                sampleTimestamp = fixture.receivedAtMillis
              },
              label = { Text(fixture.label) },
              modifier = Modifier.testTag("fixture_chip_${fixture.id}"),
            )
          }
        }

        OutlinedTextField(
          value = senderInput,
          onValueChange = { senderInput = it },
          label = { Text("Sender ID (e.g. 127, BOA, CBE)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("sample_sender_input"),
        )

        OutlinedTextField(
          value = bodyInput,
          onValueChange = { bodyInput = it },
          label = { Text("Raw SMS Body") },
          minLines = 3,
          maxLines = 6,
          modifier = Modifier.fillMaxWidth().testTag("sample_body_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onIngestSample(senderInput, bodyInput, sampleTimestamp) },
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("parse_sample_button"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Text(" " + stringResource(R.string.action_parse_sample))
          }

          OutlinedButton(
            onClick = {
              SmsFixturesCatalog.realFixtures.forEach { fixture ->
                onIngestSample(
                  fixture.senderAddress,
                  fixture.rawBody,
                  fixture.receivedAtMillis,
                )
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("import_all_fixtures_button"),
          ) {
            Text("Import All 8")
          }
        }

        state.actions.lastIngestMessage?.let { outcomeMsg ->
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = outcomeMsg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }

    // Privacy Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = stringResource(R.string.privacy_pledge_title),
            style = MaterialTheme.typography.titleSmall,
          )
        }
        Text(
          text = stringResource(R.string.privacy_pledge_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
