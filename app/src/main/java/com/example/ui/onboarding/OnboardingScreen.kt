package com.example.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.BirrCard
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
  onFinishOnboarding: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val pagerState = rememberPagerState(pageCount = { 3 })

  var hasSmsPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val smsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasSmsPermission = granted
    }

  Surface(
    modifier = modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top Skip Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.End,
      ) {
        if (pagerState.currentPage < 2) {
          TextButton(
            onClick = {
              scope.launch { pagerState.animateScrollToPage(2) }
            },
            modifier = Modifier.testTag("onboarding_skip_btn"),
          ) {
            Text("Skip", style = MaterialTheme.typography.bodyMedium)
          }
        }
      }

      HorizontalPager(
        state = pagerState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { page ->
        when (page) {
          0 -> OnboardingPageContent(
            icon = Icons.Filled.Shield,
            badge = "SECURE DEVICE VAULT",
            title = "Stored Locally on Your Device",
            description = "Your financial ledger is protected with AES-256 SQLCipher encryption. Raw SMS messages and PINs never leave your device.",
            testTagPrefix = "onboarding_page_1",
          )
          1 -> OnboardingPageContent(
            icon = Icons.Filled.Sms,
            badge = "AUTO SMS TRACKING",
            title = "Automatic Bank & Mobile Money Sync",
            description = "Birr Tracker reads local SMS from Telebirr, CBE, BOA, Awash, Dashen, Zemen, Nib, Hibret, and M-Pesa Ethiopia to categorize expenses and fees with BigDecimal precision. Google Play Policy compliant.",
            extraContent = {
              if (!hasSmsPermission) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                  onClick = { smsPermissionLauncher.launch(Manifest.permission.READ_SMS) },
                  modifier = Modifier.testTag("onboarding_grant_sms_btn"),
                ) {
                  Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Grant SMS Permission")
                }
              } else {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("SMS Permission Granted", style = MaterialTheme.typography.labelMedium)
                  }
                }
              }
            },
            testTagPrefix = "onboarding_page_2",
          )
          else -> OnboardingPageContent(
            icon = Icons.Filled.Payments,
            badge = "FAST CASH & LOANS",
            title = "Lightning-Fast Cash & Loan Ledger",
            description = "Log cash expenses in 2 taps with amount chips, track money lent and borrowed with weekly reminders, and analyze spending with Gemini AI.",
            testTagPrefix = "onboarding_page_3",
          )
        }
      }

      // Indicators & CTA
      Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(3) { index ->
            val active = pagerState.currentPage == index
            Box(
              modifier =
                Modifier
                  .size(if (active) 24.dp else 8.dp, 8.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(
                    if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                  )
            )
          }
        }

        Button(
          onClick = {
            if (pagerState.currentPage < 2) {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            } else {
              onFinishOnboarding()
            }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = HeroAccentGold,
            contentColor = HeroOnGold,
          ),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("onboarding_next_cta"),
        ) {
          Text(
            text = if (pagerState.currentPage < 2) "Continue" else "Get Started",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun OnboardingPageContent(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  badge: String,
  title: String,
  description: String,
  extraContent: (@Composable () -> Unit)? = null,
  testTagPrefix: String,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag(testTagPrefix),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = CircleShape,
      modifier = Modifier.size(88.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(40.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(24.dp))

    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = RoundedCornerShape(12.dp),
    ) {
      Text(
        text = badge,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }

    Spacer(modifier = Modifier.height(14.dp))

    Text(
      text = title,
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
      text = description,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    extraContent?.invoke()
  }
}
