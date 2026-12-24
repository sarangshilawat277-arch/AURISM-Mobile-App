package com.aurism.app

/**
 * Authentication contracts for the AURISM client.
 *
 * Implementations must delegate credential handling to a trusted identity provider.
 * The Android UI must never store raw passwords or provider secrets.
 */
enum class AuthMethod {
    EMAIL_PASSWORD,
    GOOGLE
}

data class AuthUser(
    val id: String,
    val email: String,
    val displayName: String? = null
)

sealed interface AuthState {
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
    data class Loading(val method: AuthMethod) : AuthState
    data class Error(val message: String) : AuthState
}

sealed interface AuthResult {
    data class Success(val user: AuthUser) : AuthResult
    data class Failure(val message: String) : AuthResult
}

sealed interface AuthOperationResult {
    data object Success : AuthOperationResult
    data class Failure(val message: String) : AuthOperationResult
}

/**
 * Provider-neutral API implemented by FirebaseAuthRepository.
 * Firebase project configuration is still required before provider calls can work.
 */
interface AuthRepository {
    suspend fun signInWithEmail(email: String, password: String): AuthResult
    suspend fun createAccountWithEmail(email: String, password: String): AuthResult
    suspend fun signInWithGoogle(idToken: String): AuthResult
    suspend fun sendPasswordResetEmail(email: String): AuthOperationResult
    suspend fun signOut()
}

data class AuthFieldValidation(
    val emailError: String? = null,
    val passwordError: String? = null
) {
    val isValid: Boolean
        get() = emailError == null && passwordError == null
}

data class AccountCreationValidation(
    val confirmPasswordError: String? = null
) {
    val isValid: Boolean
        get() = confirmPasswordError == null
}

fun validateAccountCreationFields(password: String, confirmPassword: String): AccountCreationValidation {
    val error = when {
        confirmPassword.isEmpty() -> "Confirm your password"
        confirmPassword != password -> "Passwords do not match"
        else -> null
    }
    return AccountCreationValidation(confirmPasswordError = error)
}

fun validateEmailAddress(email: String): String? {
    val normalizedEmail = email.trim()
    val emailPattern = Regex("^[A-Za-z0-9+_-]+(?:\\.[A-Za-z0-9+_-]+)*@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+$")
    return when {
        normalizedEmail.isEmpty() -> "Enter your email address"
        !emailPattern.matches(normalizedEmail) -> "Enter a valid email address"
        else -> null
    }
}

fun validateAuthFields(email: String, password: String): AuthFieldValidation {
    val emailError = validateEmailAddress(email)
    val passwordError = when {
        password.isEmpty() -> "Enter your password"
        password.length < 8 -> "Password must be at least 8 characters"
        else -> null
    }
    return AuthFieldValidation(emailError, passwordError)
}
