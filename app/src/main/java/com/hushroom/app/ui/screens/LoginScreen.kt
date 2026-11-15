package com.hushroom.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.AuthResponse
import com.hushroom.app.data.model.LoginRequest
import com.hushroom.app.data.model.SignupRequest
import com.hushroom.app.ui.theme.ErrorNeon
import com.hushroom.app.ui.theme.OnPrimary
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryContainer
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import kotlinx.coroutines.launch
import retrofit2.Response

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit
) {
    var isSignupMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    fun handleAuthSubmit() {
        focusManager.clearFocus()

        if (isSignupMode && name.isBlank()) {
            errorMessage = "Name is required."
            successMessage = null
            return
        }
        if (identifier.isBlank()) {
            errorMessage = "Mobile or email is required."
            successMessage = null
            return
        }
        if (password.isBlank()) {
            errorMessage = "Password is required."
            successMessage = null
            return
        }

        isLoading = true
        errorMessage = null
        successMessage = null

        scope.launch {
            try {
                val apiService = HushroomApp.instance.apiClient.apiService
                val sessionManager = HushroomApp.instance.sessionManager

                if (isSignupMode) {
                    val response = apiService.signup(
                        SignupRequest(
                            identifier = identifier.trim(),
                            password = password,
                            name = name.trim()
                        )
                    )
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.success != false) {
                            // Signup successful! Return back to Login screen for the user to sign in
                            isSignupMode = false
                            password = ""
                            successMessage = "Account created successfully! Please sign in with your password."
                            errorMessage = null
                        } else {
                            errorMessage = body?.error ?: body?.message ?: "Signup failed. Please try again."
                        }
                    } else {
                        errorMessage = parseErrorResponse(response)
                    }
                } else {
                    val response = apiService.login(
                        LoginRequest(
                            identifier = identifier.trim(),
                            password = password
                        )
                    )
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.success && !body.token.isNullOrBlank()) {
                            sessionManager.token = body.token
                            body.user?.let { user ->
                                sessionManager.currentUser = user
                            }
                            HushroomApp.instance.socketService.connect()
                            onLoginSuccess()
                        } else {
                            errorMessage = body?.error ?: body?.message ?: "Login failed. Please check your credentials."
                        }
                    } else {
                        errorMessage = parseErrorResponse(response)
                    }
                }
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Connection error. Please check your network or server URL."
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold(
        containerColor = SurfaceBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Background Bioluminescent Orbs / Blobs
            Box(
                modifier = Modifier
                    .offset(x = 120.dp, y = (-60).dp)
                    .size(260.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                PrimaryElectricPurple.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .offset(x = (-80).dp, y = 480.dp)
                    .size(280.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                SecondaryCyan.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Main Content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Spacer(modifier = Modifier.height(20.dp))

                // Logo Area
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(PrimaryElectricPurple)
                    )
                    Text(
                        text = "Hushroom",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface,
                        letterSpacing = (-0.5).sp
                    )
                }

                Spacer(modifier = Modifier.height(36.dp))

                // Header
                Text(
                    text = if (isSignupMode) "find your space" else "welcome back",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = OnSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isSignupMode)
                        "create an account and step into the moment."
                    else
                        "your spaces are waiting for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Input Form
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AnimatedVisibility(
                        visible = isSignupMode,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Column {
                            Text(
                                text = "your name",
                                style = MaterialTheme.typography.labelMedium,
                                color = OnSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = {
                                    Text("what do we call you?", color = OnSurfaceVariant.copy(alpha = 0.5f))
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = PrimaryElectricPurple
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SurfaceContainer,
                                    unfocusedContainerColor = SurfaceContainer,
                                    focusedBorderColor = PrimaryElectricPurple,
                                    unfocusedBorderColor = OutlineColor,
                                    focusedTextColor = OnSurface,
                                    unfocusedTextColor = OnSurface
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Mobile or Email
                    Column {
                        Text(
                            text = "mobile or email",
                            style = MaterialTheme.typography.labelMedium,
                            color = OnSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            placeholder = {
                                Text("+91 98765 43210 or you@example.com", color = OnSurfaceVariant.copy(alpha = 0.5f))
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Email,
                                    contentDescription = null,
                                    tint = PrimaryElectricPurple
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceContainer,
                                unfocusedContainerColor = SurfaceContainer,
                                focusedBorderColor = PrimaryElectricPurple,
                                unfocusedBorderColor = OutlineColor,
                                focusedTextColor = OnSurface,
                                unfocusedTextColor = OnSurface
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Password
                    Column {
                        Text(
                            text = "password",
                            style = MaterialTheme.typography.labelMedium,
                            color = OnSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = {
                                Text(
                                    if (isSignupMode) "min. 8 characters" else "enter your password",
                                    color = OnSurfaceVariant.copy(alpha = 0.5f)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = PrimaryElectricPurple
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = if (passwordVisible) "Hide Password" else "Show Password",
                                        tint = OnSurfaceVariant
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { handleAuthSubmit() }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceContainer,
                                unfocusedContainerColor = SurfaceContainer,
                                focusedBorderColor = PrimaryElectricPurple,
                                unfocusedBorderColor = OutlineColor,
                                focusedTextColor = OnSurface,
                                unfocusedTextColor = OnSurface
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Error Message Display
                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErrorNeon,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    // Success Message Display (e.g. after successful signup)
                    successMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TertiaryNeonGreen,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Gradient Submit Button
                    Button(
                        onClick = { handleAuthSubmit() },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            disabledContainerColor = SurfaceContainerHigh
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = if (isSignupMode) {
                                            listOf(PrimaryContainer, PrimaryElectricPurple)
                                        } else {
                                            listOf(PrimaryElectricPurple, SecondaryCyan)
                                        }
                                    ),
                                    shape = RoundedCornerShape(99.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = OnPrimary,
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Text(
                                    text = if (isSignupMode) "create account ✦" else "sign in →",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OnPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Footer Toggle Link
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSignupMode) "already here? " else "new to hushroom? ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnSurfaceVariant
                    )
                    Text(
                        text = if (isSignupMode) "sign in" else "join now",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryElectricPurple,
                        modifier = Modifier.clickable {
                            isSignupMode = !isSignupMode
                            errorMessage = null
                            successMessage = null
                        }
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

private fun parseErrorResponse(response: Response<AuthResponse>): String {
    return try {
        val errorJson = response.errorBody()?.string()
        if (!errorJson.isNullOrBlank()) {
            val authResp = Gson().fromJson(errorJson, AuthResponse::class.java)
            authResp?.error ?: authResp?.message ?: "Authentication failed (code ${response.code()})"
        } else {
            "Authentication failed (code ${response.code()})"
        }
    } catch (_: Exception) {
        "Authentication failed (code ${response.code()})"
    }
}
