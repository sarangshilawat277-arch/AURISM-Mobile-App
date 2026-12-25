package com.aurism.app

import androidx.credentials.exceptions.GetCredentialException
import com.google.firebase.auth.FirebaseAuthException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AuthNavy = Color(0xFF081426)
private val AuthPanel = Color(0xFF11233B)
private val AuthBlue = Color(0xFF258BFF)
private val AuthMuted = Color(0xFF9FB2C9)
private val AuthWhite = Color(0xFFF4F8FF)

@Composable
fun AURISMRoot() {
    val context = LocalContext.current
    val authRepository = remember(context) { FirebaseAuthRepository.createIfConfigured(context) }
    var authenticatedUser by remember(authRepository) { mutableStateOf(authRepository?.currentUser()) }
    var guestWorkspace by remember { mutableStateOf(false) }
    var authStatusMessage by remember { mutableStateOf<String?>(null) }
    var isSigningOut by remember { mutableStateOf(false) }

    DisposableEffect(authRepository) {
        if (authRepository == null) {
            onDispose { }
        } else {
            val listener = authRepository.addAuthStateListener { authenticatedUser = it }
            onDispose { authRepository.removeAuthStateListener(listener) }
        }
    }

    val scope = rememberCoroutineScope()
    if (guestWorkspace || authenticatedUser != null) {
        AURISMDashboard(
            isAuthenticated = authenticatedUser != null,
            authStatusMessage = authStatusMessage,
            isSigningOut = isSigningOut,
            onExitWorkspace = {
                if (authenticatedUser != null && authRepository != null) {
                    if (!isSigningOut) scope.launch {
                        isSigningOut = true
                        try {
                            authRepository.signOut()
                            authStatusMessage = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            authStatusMessage = "Sign-out is unavailable right now. Please try again."
                        } finally {
                            isSigningOut = false
                        }
                    }
                } else {
                    guestWorkspace = false
                    authStatusMessage = null
                }
            }
        )
    } else {
        AuthEntryScreen(
            onOpenWorkspace = { guestWorkspace = true },
            onAuthenticated = { authenticatedUser = authRepository?.currentUser() }
        )
    }
}

@Composable
private fun AuthEntryScreen(
    onOpenWorkspace: () -> Unit,
    onAuthenticated: () -> Unit
) {
    var isCreateAccount by remember { mutableStateOf(false) }
    var isResetMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val authRepository = remember(context) { FirebaseAuthRepository.createIfConfigured(context) }
    val scope = rememberCoroutineScope()
    val validation = validateAuthFields(email, password)
    val emailError = validateEmailAddress(email)
    val accountCreationValidation = validateAccountCreationFields(password, confirmPassword)

    Surface(modifier = Modifier.fillMaxSize(), color = AuthNavy) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("AURISM", color = AuthWhite, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
            Text("ICT MARKET ANALYSIS WORKSPACE", color = AuthMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(30.dp))
            Surface(color = AuthPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Text(
                        when {
                            isResetMode -> "Reset your password"
                            isCreateAccount -> "Create your account"
                            else -> "Welcome back"
                        },
                        color = AuthWhite, fontSize = 22.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        when {
                            isResetMode -> "Enter your account email to request a reset link."
                            isCreateAccount -> "Set up your AURISM profile."
                            else -> "Sign in to access your workspace."
                        },
                        color = AuthMuted, fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; statusMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        isError = submitted && emailError != null
                    )
                    if (submitted && emailError != null) {
                        Text(emailError!!, color = Color(0xFFFF8792), fontSize = 11.sp)
                    }
                    if (!isResetMode) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; statusMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Password") },
                            singleLine = true,
                            trailingIcon = {
                                TextButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.semantics {
                                        contentDescription = if (passwordVisible) "Hide password text" else "Show password text"
                                    }
                                ) {
                                    Text(if (passwordVisible) "Hide" else "Show", color = AuthBlue)
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            isError = submitted && validation.passwordError != null
                        )
                        if (submitted && validation.passwordError != null) {
                            Text(validation.passwordError!!, color = Color(0xFFFF8792), fontSize = 11.sp)
                        }
                    }
                    if (isCreateAccount) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; statusMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Confirm password") },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            isError = submitted && !accountCreationValidation.isValid
                        )
                        if (submitted && !accountCreationValidation.isValid) {
                            Text(
                                accountCreationValidation.confirmPasswordError.orEmpty(),
                                color = Color(0xFFFF8792),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Button(
                        onClick = {
                            submitted = true
                            val emailIsValid = emailError == null
                            val credentialsAreValid = validation.isValid &&
                                (!isCreateAccount || accountCreationValidation.isValid)
                            if (emailIsValid && (isResetMode || credentialsAreValid)) {
                                if (authRepository == null) {
                                    statusMessage = "Firebase is not configured yet. Your details were not sent or saved."
                                } else {
                                    scope.launch {
                                        isLoading = true
                                        statusMessage = null
                                        try {
                                            if (isResetMode) {
                                                when (val result = authRepository.sendPasswordResetEmail(email.trim())) {
                                                    AuthOperationResult.Success -> statusMessage =
                                                        "If an account exists for that email, password-reset instructions have been sent."
                                                    is AuthOperationResult.Failure -> statusMessage = result.message
                                                }
                                            } else {
                                                val result = if (isCreateAccount) {
                                                    authRepository.createAccountWithEmail(email.trim(), password)
                                                } else {
                                                    authRepository.signInWithEmail(email.trim(), password)
                                                }
                                                when (result) {
                                                    is AuthResult.Success -> onAuthenticated()
                                                    is AuthResult.Failure -> statusMessage = result.message
                                                }
                                            }
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AuthBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            when {
                                isLoading -> "Please wait…"
                                isResetMode -> "Send reset link"
                                isCreateAccount -> "Create account"
                                else -> "Sign in"
                            },
                            color = Color.White
                        )
                    }
                    if (!isResetMode) {
                        Button(
                            onClick = {
                                if (authRepository == null) {
                                    statusMessage = "Firebase is not configured yet. Google sign-in was not started."
                                } else {
                                    scope.launch {
                                        isLoading = true
                                        statusMessage = null
                                        try {
                                            val idToken = requestGoogleIdToken(context)
                                            when (val result = authRepository.signInWithGoogle(idToken)) {
                                                is AuthResult.Success -> onAuthenticated()
                                                is AuthResult.Failure -> statusMessage = result.message
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: FirebaseAuthException) {
                                            statusMessage = firebaseAuthExceptionMessage(error)
                                        } catch (_: GetCredentialException) {
                                            statusMessage = "Google sign-in was cancelled or unavailable. Check the Google provider setup and try again."
                                        } catch (_: Exception) {
                                            statusMessage = "Google sign-in is not configured yet. Check the web client ID and Firebase Google provider."
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AuthNavy,
                                disabledContainerColor = AuthNavy
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isLoading) "Connecting to Google…" else "Continue with Google", color = Color.White)
                        }
                        Text(
                            "Google sign-in requires an OAuth web client ID and the Firebase Google provider to be enabled by the app owner.",
                            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            color = AuthMuted,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (isResetMode) {
                        TextButton(
                            onClick = {
                                isResetMode = false
                                submitted = false
                                password = ""
                                confirmPassword = ""
                                statusMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to sign in", color = AuthBlue)
                        }
                    } else if (isCreateAccount) {
                        TextButton(
                            onClick = {
                                isCreateAccount = false
                                submitted = false
                                password = ""
                                confirmPassword = ""
                                statusMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Already have an account? Sign in", color = AuthBlue)
                        }
                    } else {
                        TextButton(
                            onClick = {
                                isResetMode = true
                                submitted = false
                                password = ""
                                confirmPassword = ""
                                statusMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Forgot password?", color = AuthBlue)
                        }
                        TextButton(
                            onClick = {
                                isCreateAccount = true
                                submitted = false
                                password = ""
                                confirmPassword = ""
                                statusMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create an account", color = AuthBlue)
                        }
                    }
                    statusMessage?.let {
                        Text(
                            it,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = AuthMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            TextButton(onClick = onOpenWorkspace) {
                Text("Explore AURISM", color = AuthMuted)
            }
            Text(
                "Guest access does not connect an account. Live market data appears only after a permitted source is connected.",
                color = AuthMuted, fontSize = 10.sp, textAlign = TextAlign.Center
            )
        }
    }
}
