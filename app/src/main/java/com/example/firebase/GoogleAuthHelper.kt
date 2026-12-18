package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun authStateFlow(auth: FirebaseAuth): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose { auth.removeAuthStateListener(listener) }
}

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser?) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data object NoSavedCredential : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

object GoogleAuthHelper {

    suspend fun attemptAutoSignIn(
        context: Context,
        auth: FirebaseAuth
    ): GoogleSignInOutcome {
        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.NoSavedCredential
        val webClientId = context.getString(R.string.default_web_client_id)
        val credentialManager = CredentialManager.create(context)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                context = activity,
                request = request
            )
            exchangeCredential(response, auth)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.NoSavedCredential
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (e: GetCredentialException) {
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Auto sign-in unavailable.")
        } catch (e: Exception) {
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Sign-in failed.")
        }
    }

    suspend fun signInWithGoogleButton(
        context: Context,
        auth: FirebaseAuth
    ): GoogleSignInOutcome {
        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.Error("Unable to find active window for Google Sign-In.")
        val webClientId = context.getString(R.string.default_web_client_id)
        val credentialManager = CredentialManager.create(context)

        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                context = activity,
                request = request
            )
            exchangeCredential(response, auth)
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.Error("No Google account available on this device. Add one in Android Settings and try again.")
        } catch (e: GoogleIdTokenParsingException) {
            GoogleSignInOutcome.Error("Invalid Google ID token received: ${e.localizedMessage ?: "please retry."}")
        } catch (e: GetCredentialException) {
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
        } catch (e: Exception) {
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Unable to complete Google Sign-In.")
        }
    }

    private suspend fun exchangeCredential(
        response: GetCredentialResponse,
        auth: FirebaseAuth
    ): GoogleSignInOutcome {
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            return GoogleSignInOutcome.Success(authResult.user)
        }
        return GoogleSignInOutcome.Error("Unsupported credential type returned by Google Sign-In.")
    }

    suspend fun signOut(
        context: Context,
        auth: FirebaseAuth
    ) {
        withContext(NonCancellable) {
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
            auth.signOut()
        }
    }
}
