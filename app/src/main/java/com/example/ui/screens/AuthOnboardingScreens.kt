package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.findActivity
import com.example.ui.components.PayvandAnimatedLogo
import com.example.ui.components.PayvandBackdrop
import com.example.ui.components.PayvandGlassCard
import com.example.ui.components.PayvandGradientButton
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.LocalPayvandColors
import com.example.ui.theme.RoyalIndigo
import com.example.util.AppLanguage
import com.example.util.CountryCode
import com.example.util.LocalStrings
import com.example.util.PhoneCountryData
import com.example.viewmodel.AuthUiState

@Composable
fun SplashScreen() {
    val strings = LocalStrings.current
    PayvandBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp)
        ) {
            PayvandAnimatedLogo(size = 128.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.slogan,
                style = MaterialTheme.typography.titleMedium,
                color = LocalPayvandColors.current.tealAccent
            )
        }
    }
}

@Composable
fun GoogleSignInScreen(
    state: AuthUiState,
    currentLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onGoogleSignIn: () -> Unit,
    onTryAutoSignIn: () -> Unit,
) {
    val strings = LocalStrings.current
    LaunchedEffect(Unit) { onTryAutoSignIn() }

    PayvandBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            // Language selector chips at top
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = lang == currentLanguage,
                        onClick = { onLanguageSelected(lang) },
                        label = { Text(lang.nativeName) },
                        modifier = Modifier.testTag("lang_chip_${lang.code}")
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Hero artwork banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(26.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.payvandx_hero_mesh_1797609061282),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC0B1026))
                            )
                        )
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                ) {
                    PayvandAnimatedLogo(size = 76.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.slogan,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically()) {
                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.signInTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.signInSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(24.dp))

                    PayvandGradientButton(
                        text = strings.signInGoogleButton,
                        onClick = onGoogleSignIn,
                        isLoading = state.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_sign_in_button")
                    )

                    if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhoneVerificationScreen(
    state: AuthUiState,
    isOtpStep: Boolean,
    onSelectCountry: (CountryCode) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onOtpChange: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onChangePhone: () -> Unit,
    onSignOut: () -> Unit,
) {
    val strings = LocalStrings.current
    var showCountryDialog by remember { mutableStateOf(false) }

    PayvandBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isOtpStep) {
                    IconButton(onClick = onChangePhone, modifier = Modifier.testTag("back_to_phone_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.changePhone)
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
                TextButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_phone_btn")) {
                    Text(strings.signOut)
                }
            }

            Spacer(Modifier.height(12.dp))

            PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = LocalPayvandColors.current.tealAccent.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isOtpStep) Icons.Default.VerifiedUser else Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = LocalPayvandColors.current.tealAccent
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = strings.phoneVerifyTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isOtpStep) state.e164Phone else strings.phoneVerifySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                if (!isOtpStep) {
                    // Country selector button
                    Surface(
                        onClick = { showCountryDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("country_selector_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(state.selectedCountry.flag, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.selectedCountry.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = state.selectedCountry.dialCode,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalPayvandColors.current.tealAccent
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = strings.selectCountry)
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = state.phoneInput,
                        onValueChange = onPhoneChange,
                        label = { Text(strings.phoneNumberLabel) },
                        placeholder = { Text(state.selectedCountry.example) },
                        prefix = { Text("${state.selectedCountry.dialCode} ", fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_number_input")
                    )

                    Spacer(Modifier.height(20.dp))

                    PayvandGradientButton(
                        text = strings.sendOtp,
                        onClick = onSendOtp,
                        isLoading = state.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("send_otp_button")
                    )
                } else {
                    OutlinedTextField(
                        value = state.otpCode,
                        onValueChange = onOtpChange,
                        label = { Text(strings.enterOtpLabel) },
                        placeholder = { Text("123456") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_code_input")
                    )

                    Spacer(Modifier.height(16.dp))

                    PayvandGradientButton(
                        text = strings.verifyOtp,
                        onClick = onVerifyOtp,
                        isLoading = state.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_otp_button")
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = onResendOtp,
                            enabled = state.countdownSeconds == 0 && !state.isLoading,
                            modifier = Modifier.testTag("resend_otp_button")
                        ) {
                            Text(
                                text = if (state.countdownSeconds > 0) {
                                    strings.resendInSeconds.format(state.countdownSeconds)
                                } else {
                                    strings.resendOtp
                                }
                            )
                        }
                        TextButton(onClick = onChangePhone) {
                            Text(strings.changePhone)
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = state.errorMessage,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (state.phoneProviderHelpVisible) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Firebase Console Setup Required: Enable Phone Authentication under Authentication -> Sign-in method -> Phone, and add SHA-1/SHA-256 or test phone numbers.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCountryDialog) {
        var search by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCountryDialog = false },
            title = { Text(strings.selectCountry) },
            text = {
                Column(modifier = Modifier.height(360.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Tajikistan, +992...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn {
                        val filtered = PhoneCountryData.countries.filter {
                            it.name.contains(search, ignoreCase = true) ||
                                it.dialCode.contains(search)
                        }
                        items(filtered) { country ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectCountry(country)
                                        showCountryDialog = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(country.flag, style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.width(12.dp))
                                Text(country.name, modifier = Modifier.weight(1f))
                                Text(
                                    country.dialCode,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalPayvandColors.current.tealAccent
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCountryDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun ProfileSetupScreen(
    state: AuthUiState,
    onFieldsChange: (fullName: String?, username: String?, bio: String?, photoUri: Uri?) -> Unit,
    onSubmit: () -> Unit,
) {
    val strings = LocalStrings.current
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onFieldsChange(null, null, null, uri) }
    )

    PayvandBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.profileSetupTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.profileSetupSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = LocalPayvandColors.current.onlineDot,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.e164Phone,
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalPayvandColors.current.tealAccent
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Avatar picker
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(2.dp, LocalPayvandColors.current.tealAccent),
                        modifier = Modifier
                            .size(92.dp)
                            .testTag("profile_photo_picker")
                    ) {
                        if (state.selectedPhotoUri != null) {
                            AsyncImage(
                                model = state.selectedPhotoUri,
                                contentDescription = strings.pickPhoto,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.AddAPhoto,
                                    contentDescription = strings.pickPhoto,
                                    tint = LocalPayvandColors.current.tealAccent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = state.fullNameInput,
                    onValueChange = { onFieldsChange(it, null, null, null) },
                    label = { Text(strings.fullNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_name_input")
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.usernameInput,
                    onValueChange = { onFieldsChange(null, it.filter { ch -> ch.isLetterOrDigit() || ch == '_' }, null, null) },
                    label = { Text(strings.usernameLabel) },
                    prefix = { Text("@") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("username_input")
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.bioInput,
                    onValueChange = { onFieldsChange(null, null, it, null) },
                    label = { Text(strings.bioLabel) },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bio_input")
                )

                Spacer(Modifier.height(20.dp))

                PayvandGradientButton(
                    text = strings.saveAndContinue,
                    onClick = onSubmit,
                    isLoading = state.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_profile_button")
                )

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
