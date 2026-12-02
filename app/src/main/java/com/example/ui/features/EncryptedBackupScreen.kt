package com.example.ui.features

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EncryptedBackupScreen(
  state: ExtendedFeaturesUiState,
  onExportBackup: (uri: Uri, passphrase: String, includeRawSms: Boolean) -> Unit,
  onRestoreBackup: (uri: Uri, passphrase: String) -> Unit,
  onClearMessages: () -> Unit,
  onSuppressNextBackgroundLock: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  var passphrase by remember { mutableStateOf("") }
  var confirmPassphrase by remember { mutableStateOf("") }
  var showPassphrase by remember { mutableStateOf(false) }
  var includeRawSms by remember { mutableStateOf(false) }
  var localError by remember { mutableStateOf<String?>(null) }

  val exportLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
      if (uri != null) {
        onExportBackup(uri, passphrase, includeRawSms)
      }
    }

  val restoreLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        onRestoreBackup(uri, passphrase)
      }
    }

  Column(
    modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("backup_back_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Encrypted Local Backup (.birrenc)",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "AES-256-GCM encrypted portable archive protected by your passphrase",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    BirrCard(modifier = Modifier.fillMaxWidth().testTag("backup_form_card")) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text("Backup Passphrase", style = MaterialTheme.typography.titleMedium)
        }

        OutlinedTextField(
          value = passphrase,
          onValueChange = {
            passphrase = it
            localError = null
            onClearMessages()
          },
          label = { Text("Passphrase (min 6 characters)") },
          singleLine = true,
          visualTransformation =
            if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          trailingIcon = {
            IconButton(onClick = { showPassphrase = !showPassphrase }) {
              Icon(
                imageVector =
                  if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase",
              )
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input"),
        )

        OutlinedTextField(
          value = confirmPassphrase,
          onValueChange = {
            confirmPassphrase = it
            localError = null
          },
          label = { Text("Confirm Passphrase (required for export)") },
          singleLine = true,
          visualTransformation =
            if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          modifier = Modifier.fillMaxWidth().testTag("backup_confirm_passphrase_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Include Raw SMS Bodies", style = MaterialTheme.typography.bodyMedium)
            Text(
              text = "Optional: include archived SMS queue alongside transactions, Equb, bills & goals",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = includeRawSms,
            onCheckedChange = { includeRawSms = it },
            modifier = Modifier.testTag("backup_include_sms_switch"),
          )
        }

        Button(
          onClick = {
            when {
              passphrase.length < 6 ->
                localError = "Use a passphrase of at least 6 characters for AES-256 encryption."
              passphrase != confirmPassphrase ->
                localError = "Passphrase confirmation does not match."
              else -> {
                localError = null
                onSuppressNextBackgroundLock()
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportLauncher.launch("birr_tracker_$stamp.birrenc")
              }
            }
          },
          enabled = !state.isBackupBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_backup_btn"),
        ) {
          if (state.isBackupBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Processing…")
          } else {
            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Encrypted Backup (.birrenc)")
          }
        }

        OutlinedButton(
          onClick = {
            if (passphrase.length < 6) {
              localError = "Enter the backup passphrase (min 6 characters) before restoring."
            } else {
              localError = null
              onSuppressNextBackgroundLock()
              restoreLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            }
          },
          enabled = !state.isBackupBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("restore_backup_btn"),
        ) {
          Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Restore from .birrenc File")
        }

        val errorText = localError ?: state.backupError
        if (errorText != null) {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth().testTag("backup_error_banner"),
          ) {
            Text(
              text = errorText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        state.backupStatusMessage?.let { status ->
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("backup_status_banner"),
          ) {
            Text(
              text = status,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }
  }
}
