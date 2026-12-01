package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader

@Composable
fun ReviewQueueScreen(
  state: ExtendedFeaturesUiState,
  onApprove: (Long, Long?) -> Unit,
  onDismiss: (Long, Long?) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("review_queue_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      BirrSectionHeader(title = "Needs Review & Low-Confidence Queue")
    }

    if (state.rawSmsReviewQueue.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No low-confidence or unparsed SMS messages require review.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(state.rawSmsReviewQueue, key = { it.id }) { raw ->
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("review_sms_card_${raw.id}")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = "Sender: ${raw.senderAddress}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                Text(
                  text = raw.parseStatus.name,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
            Text(
              text = raw.body,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onApprove(raw.id, raw.parsedTransactionId) },
                modifier = Modifier.weight(1f).testTag("approve_sms_${raw.id}"),
              ) {
                Text("Approve Parse")
              }
              OutlinedButton(
                onClick = { onDismiss(raw.id, raw.parsedTransactionId) },
                modifier = Modifier.weight(1f).testTag("dismiss_sms_${raw.id}"),
              ) {
                Text("Dismiss")
              }
            }
          }
        }
      }
    }
  }
}
