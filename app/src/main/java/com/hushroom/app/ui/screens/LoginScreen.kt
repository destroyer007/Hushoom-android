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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.AuthResponse
import com.hushroom.app.data.model.SendOtpRequest
import com.hushroom.app.data.model.VerifyOtpRequest
import kotlinx.coroutines.launch
import retrofit2.Response

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit
) {
    var isSignupMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var isOtpSent by remember { mutableStateOf(false) }
    var mockOtp by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var canCreateAccount by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    fun handleSendOtp() {
        focusManager.clearFocus()

        if (isSignupMode && name.isBlank()) {
            errorMessage = "Name is required for sign up."
            successMessage = null
            return
        }

        if (phone.isBlank()) {
            errorMessage = "Mobile number is required."
            successMessage = null
            return
        }

        isLoading = true
        errorMessage = null
        successMessage = null

        scope.launch {
            try {
                val apiService = HushroomApp.instance.apiClient.apiService
                val response = apiService.sendOtp(SendOtpRequest(phone = phone.trim()))

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body != null && body.success) {
                        isOtpSent = true
                        mockOtp = body.otp
                        if (!body.otp.isNullOrBlank()) {
                            otpCode = body.otp
                        }
                        successMessage = "OTP sent to ${phone.trim()}"
                        errorMessage = null
                        canCreateAccount = false
                    } else {
                        errorMessage = body?.error ?: body?.message ?: "Failed to send OTP. Please try again."
                    }
                } else {
                    errorMessage = parseErrorResponse(response)
                }
            } catch (e: Exception) {
                val currentUrl = HushroomApp.instance.sessionManager.baseUrl
                val details = e.localizedMessage ?: "Connection timed out"
                errorMessage = "Cannot connect to backend ($details) at:\n$currentUrl\n\n• For Android Emulator: use http://10.0.2.2:8000\n• For physical phone: use PC Wi-Fi IP (e.g., http://192.168.x.x:8000)"
            } finally {
                isLoading = false
            }
        }
    }

    fun handleVerifyOtp() {
        focusManager.clearFocus()

        if (isSignupMode && name.isBlank()) {
            errorMessage = "Name is required for sign up."
            successMessage = null
            return
        }

        if (otpCode.isBlank()) {
            errorMessage = "Please enter the OTP code."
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

                val response = apiService.verifyOtp(
                    VerifyOtpRequest(
                        phone = phone.trim(),
                        code = otpCode.trim(),
                        name = if (isSignupMode && name.isNotBlank()) name.trim() else null,
                        mode = if (isSignupMode) "signup" else "login"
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
                        errorMessage = body?.error ?: body?.message ?: "Verification failed. Invalid OTP."
                    }
                } else {
                    errorMessage = parseErrorResponse(response)
                    canCreateAccount = response.code() == 404 && !isSignupMode
                }
            } catch (e: Exception) {
                val currentUrl = HushroomApp.instance.sessionManager.baseUrl
                val details = e.localizedMessage ?: "Connection timed out"
                errorMessage = "Cannot connect to backend ($details) at:\n$currentUrl"
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Ambient Background Glows
            Box(
                modifier = Modifier
                    .offset(x = 120.dp, y = (-60).dp)
                    .size(280.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .offset(x = (-80).dp, y = 480.dp)
                    .size(300.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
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
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Spacer(modifier = Modifier.height(20.dp))

                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "Hushroom",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = (-0.5).sp
                        )
                    }

                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Server Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(36.dp))

                // Title Area
                Text(
                    text = if (isOtpSent) {
                        "enter verification code"
                    } else if (isSignupMode) {
                        "create your account"
                    } else {
                        "welcome back"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isOtpSent) {
                        "we sent a 6-digit OTP code to ${phone.ifBlank { "your phone" }}."
                    } else if (isSignupMode) {
                        "enter your name and mobile number to get started."
                    } else {
                        "enter your mobile number to sign in with OTP."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Form Fields Container
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!isOtpSent) {
                        // Compulsory Name Field (ONLY visible in Signup mode)
                        AnimatedVisibility(
                            visible = isSignupMode,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "your name",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = " *",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = {
                                        name = it
                                        errorMessage = null
                                    },
                                    placeholder = {
                                        Text("enter your full name", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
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
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = com.hushroom.app.ui.theme.GlassSurfaceFill,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = com.hushroom.app.ui.theme.GlassBorderStroke,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Mobile Number Field
                        Column {
                            Text(
                                text = "mobile number",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = phone,
                                onValueChange = {
                                    phone = it
                                    errorMessage = null
                                },
                                placeholder = {
                                    Text("+91 98765 43210", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Phone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { handleSendOtp() }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = com.hushroom.app.ui.theme.GlassSurfaceFill,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = com.hushroom.app.ui.theme.GlassBorderStroke,
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        // Phone Number Summary with Edit action
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Mobile Number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = phone,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = {
                                isOtpSent = false
                                errorMessage = null
                                successMessage = null
                                canCreateAccount = false
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Phone Number",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // OTP Code Field
                        Column {
                            Text(
                                text = "6-digit OTP code",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = {
                                    if (it.length <= 10) otpCode = it
                                    errorMessage = null
                                },
                                placeholder = {
                                    Text("enter OTP", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Pin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { handleVerifyOtp() }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Mock OTP Banner (Development Info)
                        mockOtp?.let { code ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = "📲 [Mock Mode] Your OTP Code is: $code",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    // Error Banner
                    errorMessage?.let { err ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canCreateAccount) {
                                    TextButton(
                                        onClick = {
                                            isSignupMode = true
                                            isOtpSent = false
                                            otpCode = ""
                                            canCreateAccount = false
                                            errorMessage = null
                                            successMessage = null
                                        }
                                    ) {
                                        Text(
                                            "Create account",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                TextButton(onClick = { showSettingsDialog = true }) {
                                    Text(
                                        "Change Server IP",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    // Success Banner
                    successMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Primary Action Button
                    Button(
                        onClick = {
                            if (!isOtpSent) handleSendOtp() else handleVerifyOtp()
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Text(
                                text = if (!isOtpSent) "send OTP →" else "verify & continue ✦",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    if (isOtpSent) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    isOtpSent = false
                                    errorMessage = null
                                    successMessage = null
                                    canCreateAccount = false
                                }
                            ) {
                                Text(
                                    "← Back",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            TextButton(
                                onClick = { handleSendOtp() },
                                enabled = !isLoading
                            ) {
                                Text(
                                    "Resend OTP",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Footer Mode Switcher Link
                if (!isOtpSent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSignupMode) "already have an account? " else "new to hushroom? ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isSignupMode) "sign in" else "join now",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                isSignupMode = !isSignupMode
                                errorMessage = null
                                successMessage = null
                                canCreateAccount = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showSettingsDialog) {
        val sessionManager = HushroomApp.instance.sessionManager
        BackendSettingsDialog(
            currentBaseUrl = sessionManager.baseUrl,
            currentUserName = name,
            onDismiss = { showSettingsDialog = false },
            onSave = { newUrl, _ ->
                sessionManager.baseUrl = newUrl
                showSettingsDialog = false
                errorMessage = null
                HushroomApp.instance.socketService.disconnect()
                HushroomApp.instance.socketService.connect()
            }
        )
    }
}

private fun parseErrorResponse(response: Response<*>): String {
    val currentUrl = HushroomApp.instance.sessionManager.baseUrl
    return try {
        val errorJson = response.errorBody()?.string()
        if (!errorJson.isNullOrBlank()) {
            val root = Gson().fromJson(errorJson, com.google.gson.JsonObject::class.java)
            val errorObject = root?.get("error")
            if (errorObject != null && errorObject.isJsonObject) {
                val message = errorObject.asJsonObject.get("message")
                if (message != null && !message.isJsonNull) {
                    val parsedMessage = message.asString
                    if (response.code() == 404) {
                        "No account found for this phone number. Please create an account first."
                    } else {
                        parsedMessage
                    }
                } else {
                    "Authentication failed at $currentUrl (code ${response.code()})"
                }
            } else {
                val authResp = Gson().fromJson(errorJson, AuthResponse::class.java)
                authResp?.error ?: authResp?.message ?: "Authentication failed at $currentUrl (code ${response.code()})"
            }
        } else {
            "Authentication failed at $currentUrl (code ${response.code()})"
        }
    } catch (_: Exception) {
        "Authentication failed at $currentUrl (code ${response.code()})"
    }
}
