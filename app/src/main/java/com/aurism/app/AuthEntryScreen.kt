package com.aurism.app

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
import androidx.compose.runtime.Composable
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
    var demoMode by remember { mutableStateOf(false) }
    if (demoMode) {
        AURISMDashboard(onExitDemo = { demoMode = false })
    } else {
        AuthEntryScreen(onContinueDemo = { demoMode = true })
    }
}

@Composable
private fun AuthEntryScreen(onContinueDemo: () -> Unit) {
    var isCreateAccount by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val validation = validateAuthFields(email, password)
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
                    Text(if (isCreateAccount) "Create your account" else "Welcome back", color = AuthWhite, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (isCreateAccount) "Set up your AURISM profile." else "Sign in to access your workspace.",
                        color = AuthMuted, fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; statusMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        isError = submitted && validation.emailError != null
                    )
                    if (submitted && validation.emailError != null) {
                        Text(validation.emailError!!, color = Color(0xFFFF8792), fontSize = 11.sp)
                    }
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
                            statusMessage = if (
                                validation.isValid &&
                                (!isCreateAccount || accountCreationValidation.isValid)
                            ) {
                                "Email authentication is not connected yet. Your details have not been sent or saved."
                            } else null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AuthBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isCreateAccount) "Create account" else "Sign in", color = Color.White)
                    }
                    Button(
                        onClick = { statusMessage = "Google sign-in requires the AURISM identity provider setup." },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AuthNavy),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Continue with Google", color = AuthWhite)
                    }
                    Text(
                        "Email and Google authentication are not connected yet. These buttons do not send or store your credentials.",
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        color = AuthMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = {
                        isCreateAccount = !isCreateAccount
                        submitted = false
                        confirmPassword = ""
                        statusMessage = null
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (isCreateAccount) "Already have an account? Sign in" else "New to AURISM? Create account",
                            color = AuthBlue
                        )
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
            TextButton(onClick = onContinueDemo) {
                Text("Continue in demo mode", color = AuthMuted)
            }
            Text(
                "Demo access does not connect an account or enable live market data.",
                color = AuthMuted, fontSize = 10.sp, textAlign = TextAlign.Center
            )
        }
    }
}
