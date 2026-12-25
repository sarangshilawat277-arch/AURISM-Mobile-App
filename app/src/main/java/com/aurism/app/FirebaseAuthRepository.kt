package com.aurism.app

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuth.AuthStateListener
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Firebase implementation of the provider-neutral auth contract.
 *
 * Construct only after the app owner has configured Firebase and the default
 * FirebaseApp exists. Do not instantiate from a screen or before configuration.
 */
class FirebaseAuthRepository private constructor(
    private val firebaseAuth: FirebaseAuth
) : AuthRepository {

    companion object {
        /**
         * Returns null until the app owner completes Firebase project setup.
         * This prevents FirebaseAuth.getInstance() from crashing when no
         * default FirebaseApp has been initialized.
         */
        fun createIfConfigured(context: Context): FirebaseAuthRepository? {
            val app = FirebaseApp.getApps(context).firstOrNull() ?: return null
            return FirebaseAuthRepository(FirebaseAuth.getInstance(app))
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult {
        if (email.isBlank() || password.isBlank()) {
            return AuthResult.Failure("Enter your email and password.")
        }
        return execute {
            firebaseAuth.signInWithEmailAndPassword(email.trim(), password)
        }
    }

    override suspend fun createAccountWithEmail(email: String, password: String): AuthResult {
        if (email.isBlank() || password.length < 8) {
            return AuthResult.Failure("Enter a valid email and a password with at least 8 characters.")
        }
        return execute {
            firebaseAuth.createUserWithEmailAndPassword(email.trim(), password)
        }
    }

    override suspend fun signInWithGoogle(idToken: String): AuthResult {
        if (idToken.isBlank()) return AuthResult.Failure("Google sign-in could not be started.")
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        return execute { firebaseAuth.signInWithCredential(credential) }
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthOperationResult {
        if (email.isBlank()) {
            return AuthOperationResult.Failure("Enter your email address.")
        }
        return try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).awaitCompletion()
            // Keep the response generic so the UI does not reveal whether an account exists.
            AuthOperationResult.Success
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            AuthOperationResult.Failure("Password reset is unavailable right now. Check the email address and try again.")
        }
    }

    fun currentUser(): AuthUser? = firebaseAuth.currentUser?.toAuthUser()

    fun addAuthStateListener(onChanged: (AuthUser?) -> Unit): AuthStateListener {
        val listener = AuthStateListener { auth -> onChanged(auth.currentUser?.toAuthUser()) }
        firebaseAuth.addAuthStateListener(listener)
        return listener
    }

    fun removeAuthStateListener(listener: AuthStateListener) {
        firebaseAuth.removeAuthStateListener(listener)
    }

    override suspend fun signOut() {
        firebaseAuth.signOut()
    }

    private suspend fun execute(
        request: () -> Task<com.google.firebase.auth.AuthResult>
    ): AuthResult {
        return try {
            val result = request().awaitResult()
            val user = result.user?.toAuthUser()
                ?: return AuthResult.Failure("Authentication did not return a user.")
            AuthResult.Success(user)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AuthResult.Failure(error.toSafeMessage())
        }
    }

    private fun Exception.toSafeMessage(): String =
        if (this is FirebaseAuthException) firebaseAuthExceptionMessage(this)
        else "Authentication is unavailable right now. Please try again."

    private fun FirebaseUser.toAuthUser() = AuthUser(
        id = uid,
        email = email.orEmpty(),
        displayName = displayName
    )
}

private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            if (task.isSuccessful) {
                @Suppress("UNCHECKED_CAST")
                continuation.resume(task.result as T)
            } else {
                continuation.resumeWith(
                    Result.failure(task.exception ?: IllegalStateException("Authentication failed"))
                )
            }
        }
    }

private suspend fun Task<*>.awaitCompletion(): Unit =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            if (task.isSuccessful) {
                continuation.resume(Unit)
            } else {
                continuation.resumeWith(
                    Result.failure(task.exception ?: IllegalStateException("Password reset failed"))
                )
            }
        }
    }

/** Converts Firebase's provider error code into a useful, credential-safe message. */
internal fun firebaseAuthExceptionMessage(error: FirebaseAuthException): String {
    val code = error.errorCode
        .removePrefix("ERROR_")
        .lowercase()
        .replace('_', '-')
    return when (code) {
        "email-already-in-use" -> "An account already exists for this email."
        "invalid-email" -> "The email address is not valid."
        "wrong-password", "invalid-credential", "user-not-found" ->
            "The email or password is incorrect. If this is a new account, create one first."
        "operation-not-allowed" ->
            "This sign-in method is disabled in Firebase. The app owner must enable the Email/Password or Google provider."
        "network-request-failed" ->
            "Firebase could not connect. Check your internet connection and try again."
        "too-many-requests" ->
            "Firebase temporarily blocked sign-in attempts. Please wait and try again later."
        "user-disabled" -> "This account has been disabled. The app owner must review it in Firebase."
        "weak-password" -> "Choose a stronger password."
        "app-not-authorized", "invalid-api-key" ->
            "This app is not authorized for the configured Firebase project. The app owner must verify the Firebase Android app configuration."
        else -> "Firebase sign-in failed ($code). Share this code with the app owner; never share your password or sign-in token."
    }
}
