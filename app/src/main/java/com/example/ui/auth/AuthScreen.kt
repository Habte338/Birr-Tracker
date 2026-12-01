package com.example.ui.auth

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.core.logging.SecureLogger
import com.example.core.security.findActivity
import com.example.ui.theme.BirrCard
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.GoogleAuthProvider
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "AuthScreen"

/**
 * Classifies credential and Firebase authentication errors into clear, user-visible messages
 * so sign-in failures never crash or close the app and always report the real reason on screen.
 */
object AuthErrorFormatter {
  fun classify(error: Throwable): String {
    return when (error) {
      is GetCredentialCancellationException ->
        "Google Sign-In was cancelled before completion. Select a Google account to continue. " +
          "If no account chooser appeared, verify a Google account is signed in on this device and the APK signing SHA-1/SHA-256 matches Firebase."
      is NoCredentialException ->
        "No Google account is available for sign-in on this device. Add a Google account in Android Settings -> Accounts and try again."
      is GetCredentialProviderConfigurationException ->
        "Google Sign-In provider is missing or outdated on this device. Update Google Play Services and retry."
      is GetCredentialUnsupportedException ->
        "Credential Manager Google Sign-In is not supported on this device configuration."
      is GetCredentialException ->
        "Google Credential error (${error.type}): ${error.errorMessage?.toString() ?: error.localizedMessage ?: "Unable to retrieve Google credential."}"
      is FirebaseAuthInvalidCredentialsException ->
        "Firebase rejected Google credentials (${error.errorCode}): ${error.localizedMessage ?: "Invalid or expired ID token."}"
      is FirebaseAuthException ->
        "Firebase Auth failed (${error.errorCode}): ${error.localizedMessage ?: "Check Firebase Auth configuration."}"
      is FirebaseNetworkException, is IOException ->
        "Network error during sign-in. Connect to Wi-Fi or mobile data and try again."
      else ->
        "Sign-in failed (${error::class.java.simpleName}): ${error.localizedMessage ?: "Check Google Play Services and network connection."}"
    }
  }
}

interface GoogleSignInDelegate {
  suspend fun signInInteractive(activity: Activity, clientId: String)

  suspend fun signInSilent(activity: Activity, clientId: String): Boolean
}

class FirebaseGoogleSignInDelegate(
  private val credentialManager: CredentialManager,
  private val auth: FirebaseAuth,
) : GoogleSignInDelegate {

  override suspend fun signInInteractive(activity: Activity, clientId: String) {
    val googleSignInOption = GetSignInWithGoogleOption.Builder(clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleSignInOption).build()
    val response = credentialManager.getCredential(request = request, context = activity)
    val idToken =
      extractGoogleIdToken(response.credential)
        ?: throw IllegalStateException("Google credential did not include a valid ID token.")
    auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
  }

  override suspend fun signInSilent(activity: Activity, clientId: String): Boolean {
    val silentOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(silentOption).build()
    val result = credentialManager.getCredential(request = request, context = activity)
    val idToken = extractGoogleIdToken(result.credential) ?: return false
    auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    return true
  }
}

@Composable
fun AuthScreen(
  auth: FirebaseAuth?,
  modifier: Modifier = Modifier,
  signInDelegate: GoogleSignInDelegate? = null,
  attemptSilentRestore: Boolean = true,
  onSignedIn: (() -> Unit)? = null,
  onContinueOffline: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val resolvedDelegate =
    remember(context, auth, signInDelegate) {
      signInDelegate
        ?: auth?.let { FirebaseGoogleSignInDelegate(CredentialManager.create(context), it) }
    }

  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  // Attempt silent one-tap credential restoration once if not signed in
  LaunchedEffect(auth, attemptSilentRestore) {
    if (!attemptSilentRestore || auth?.currentUser != null || resolvedDelegate == null) {
      return@LaunchedEffect
    }
    val activity = context.findActivity() ?: return@LaunchedEffect
    val clientId =
      runCatching { context.getString(R.string.default_web_client_id) }.getOrNull().orEmpty()
    if (clientId.isBlank()) return@LaunchedEffect

    try {
      isLoading = true
      val restored = resolvedDelegate.signInSilent(activity, clientId)
      if (restored) {
        onSignedIn?.invoke()
      }
    } catch (_: NoCredentialException) {
      // Expected on fresh install; user uses the explicit Google Sign-In button below.
    } catch (_: GetCredentialCancellationException) {
      // Silent prompt dismissed cleanly.
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      SecureLogger.w(TAG, "Silent Google Sign-In skipped: ${e::class.java.simpleName}", e)
    } finally {
      isLoading = false
    }
  }

  Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = MaterialTheme.shapes.large,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.auth_badge),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }

        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
        )

        Text(
          text = stringResource(R.string.auth_subtitle),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = stringResource(R.string.auth_feature_vault),
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Sms,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = stringResource(R.string.auth_feature_sms),
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }

        if (errorMessage != null) {
          Card(
            colors =
              CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth().testTag("auth_error_card"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
              )
              Text(
                text = errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("auth_error_text"),
              )
            }
          }
        }

        Button(
          onClick = {
            scope.launch {
              val activity = context.findActivity()
              if (activity == null) {
                errorMessage =
                  "Unable to resolve the host Activity context for Google Sign-In. Restarting the screen or switching back to System language may help."
                return@launch
              }
              val delegate = resolvedDelegate
              if (delegate == null) {
                errorMessage = "Firebase Auth service is unavailable in this configuration."
                return@launch
              }
              val clientId =
                runCatching { context.getString(R.string.default_web_client_id) }.getOrNull().orEmpty()
              if (clientId.isBlank()) {
                errorMessage =
                  "Firebase OAuth Web Client ID is missing. Verify google-services.json and re-build."
                return@launch
              }

              isLoading = true
              errorMessage = null
              try {
                delegate.signInInteractive(activity, clientId)
                onSignedIn?.invoke()
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                val formatted = AuthErrorFormatter.classify(e)
                SecureLogger.e(TAG, "Interactive Google Sign-In failed: $formatted", e)
                errorMessage = formatted
              } finally {
                isLoading = false
              }
            }
          },
          enabled = !isLoading,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("google_sign_in_button"),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Text(
              text = stringResource(R.string.action_google_sign_in),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }

        if (onContinueOffline != null) {
          androidx.compose.material3.OutlinedButton(
            onClick = onContinueOffline,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("continue_offline_button"),
          ) {
            Text(
              text = "Continue Offline / Local Mode",
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }
  }
}

private fun extractGoogleIdToken(credential: Credential): String? {
  if (credential is CustomCredential &&
    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
  ) {
    return GoogleIdTokenCredential.createFrom(credential.data).idToken
  }
  return null
}
