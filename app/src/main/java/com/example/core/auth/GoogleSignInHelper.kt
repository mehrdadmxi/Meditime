package com.example.core.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "MediTimeAuth"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@SuppressLint("DiscouragedApi")
fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

fun isFirebaseConfigured(context: Context): Boolean =
    runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

private fun isDeveloperConfigError(message: String?): Boolean {
    val m = message?.lowercase().orEmpty()
    return m.contains("developer console") ||
        m.contains("developer_error") ||
        m.contains("28444") ||
        m.contains("sha-1") ||
        m.contains("sha1") ||
        m.contains("10:") ||
        m.contains("reauth")
}

private fun formatAuthError(error: Throwable, isPersian: Boolean): String {
    val raw = error.localizedMessage ?: error.message.orEmpty()
    return when {
        error is NoCredentialException -> {
            if (isPersian) {
                "هیچ حساب گوگلی روی این دستگاه یافت نشد یا سرویس‌های گوگل در دسترس نیست. لطفاً وارد حساب گوگل گوشی شوید."
            } else {
                "No Google account is available on this device. Please sign in to a Google account in device settings."
            }
        }
        error is FirebaseNetworkException -> {
            if (isPersian) {
                "خطا در اتصال به اینترنت. لطفاً اتصال شبکه را بررسی کرده و دوباره تلاش کنید."
            } else {
                "Network error while contacting Firebase. Please check your internet connection and try again."
            }
        }
        isDeveloperConfigError(raw) -> {
            if (isPersian) {
                "خطای پیکربندی ورود گوگل (عدم تطابق SHA-1 یا کلید امضای APK با Firebase). از نسخه امضاشده با کلید ثبت‌شده استفاده کنید."
            } else {
                "Google Sign-In configuration error (SHA-1 / signing key mismatch with Firebase). Verify the registered debug keystore and google-services.json."
            }
        }
        error is FirebaseAuthException -> {
            if (isPersian) {
                "خطای احراز هویت Firebase (${error.errorCode}). لطفاً دوباره تلاش کنید."
            } else {
                "Firebase authentication failed (${error.errorCode}): ${raw.ifBlank { "Please try again." }}"
            }
        }
        error is GetCredentialException -> {
            if (isPersian) {
                "ورود با گوگل انجام نشد: ${raw.ifBlank { error.type }}"
            } else {
                "Google Sign-In failed: ${raw.ifBlank { error.type }}"
            }
        }
        else -> {
            if (isPersian) {
                "ورود با گوگل با خطا مواجه شد: ${raw.ifBlank { "لطفاً دوباره تلاش کنید." }}"
            } else {
                raw.ifBlank { "Google Sign-In failed." }
            }
        }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (!isFirebaseConfigured(context)) {
        onUnauthenticated()
        return
    }
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val activity = context.findActivity() ?: run {
        Log.w(TAG, "Auto sign-in skipped: no Activity context available.")
        onUnauthenticated()
        return
    }

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Auto sign-in unavailable: ${e.message}")
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    isPersian: Boolean = false,
    onAuthCancelled: () -> Unit = {},
) {
    if (!isFirebaseConfigured(context)) {
        onAuthError(
            if (isPersian) {
                "همگام‌سازی ابری در این نسخه فعال نیست (فایل google-services.json در ساخت اپلیکیشن وجود ندارد)."
            } else {
                "Cloud sync is unavailable in this build (Firebase is not configured)."
            }
        )
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError(
            if (isPersian) {
                "تنظیمات ورود گوگل یافت نشد (default_web_client_id موجود نیست)."
            } else {
                "Google Sign-In configuration missing: default_web_client_id not found."
            }
        )
        return
    }
    val activity = context.findActivity() ?: run {
        Log.e(TAG, "Google Sign-In failed: context is not attached to an Activity.")
        onAuthError(
            if (isPersian) {
                "خطای داخلی در باز کردن پنجره ورود گوگل (Activity یافت نشد)."
            } else {
                "Unable to launch Google Sign-In because no Activity context was found."
            }
        )
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onAuthError(
                    if (isPersian) {
                        "پاسخ غیرمنتظره از سرویس ورود گوگل دریافت شد."
                    } else {
                        "Unexpected credential type returned by Credential Manager."
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            if (isDeveloperConfigError(e.message)) {
                onAuthError(formatAuthError(e, isPersian))
            } else {
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials available: ${e.message}", e)
            onAuthError(formatAuthError(e, isPersian))
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google Sign-In Credential Manager error (${e.type})", e)
            onAuthError(formatAuthError(e, isPersian))
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(formatAuthError(e, isPersian))
        }
    }
}

fun signOutFromMediTime(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
