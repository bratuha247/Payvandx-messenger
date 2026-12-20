package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppPreferencesState
import com.example.data.isValidOptionalTurnUrl
import com.example.ui.components.OnlinePulseAvatar
import com.example.ui.components.PayvandBackdrop
import com.example.ui.components.PayvandGlassCard
import com.example.ui.components.PayvandGradientButton
import com.example.ui.theme.CallRejectRed
import com.example.ui.theme.LocalPayvandColors
import com.example.ui.theme.ThemePreference
import com.example.util.AppLanguage
import com.example.util.LocalStrings
import com.example.viewmodel.MessengerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    messengerVm: MessengerViewModel,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    val me by messengerVm.currentUser.collectAsStateWithLifecycle()
    val privateInfo by messengerVm.privateInfo.collectAsStateWithLifecycle()

    var fullName by remember(me?.fullName) { mutableStateOf(me?.fullName.orEmpty()) }
    var username by remember(me?.username) { mutableStateOf(me?.username.orEmpty()) }
    var bio by remember(me?.bio) { mutableStateOf(me?.bio.orEmpty()) }
    var privacyLastSeen by remember(me?.privacyLastSeen) { mutableStateOf(me?.privacyLastSeen ?: "everyone") }
    var privacyStories by remember(me?.privacyStories) { mutableStateOf(me?.privacyStories ?: "everyone") }
    var pickedPhoto by remember { mutableStateOf<android.net.Uri?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { if (it != null) pickedPhoto = it }
    )

    PayvandBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                        }
                    },
                    title = { Text(strings.profileTitle) }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnlinePulseAvatar(
                            name = me?.fullName ?: "PayvandX",
                            photoUrl = pickedPhoto?.toString() ?: me?.photoUrl,
                            isOnline = true,
                            size = 72.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(me?.fullName.orEmpty(), style = MaterialTheme.typography.titleLarge)
                            Text("@${me?.username.orEmpty()}", color = colors.tealAccent)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = colors.onlineDot, modifier = Modifier.padding(end = 4.dp))
                                Text(
                                    text = privateInfo?.phoneNumber?.ifBlank { "•••${me?.phoneLast4.orEmpty()}" } ?: "•••${me?.phoneLast4.orEmpty()}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.pickPhoto)
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(strings.fullNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '_' } },
                        label = { Text(strings.usernameLabel) },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text(strings.bioLabel) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    PayvandGradientButton(
                        text = strings.editProfile,
                        onClick = { messengerVm.updateProfile(fullName, username, bio, pickedPhoto) },
                        modifier = Modifier.fillMaxWidth().testTag("save_edit_profile_btn")
                    )
                }

                Spacer(Modifier.height(16.dp))

                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.privacyTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text(strings.lastSeenPrivacy, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("everyone" to strings.privacyEveryone, "contacts" to strings.privacyContacts, "nobody" to strings.privacyNobody).forEach { (key, label) ->
                            FilterChip(
                                selected = privacyLastSeen == key,
                                onClick = {
                                    privacyLastSeen = key
                                    messengerVm.updatePrivacy(privacyLastSeen, privacyStories)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(strings.storiesPrivacy, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("everyone" to strings.privacyEveryone, "contacts" to strings.privacyContacts).forEach { (key, label) ->
                            FilterChip(
                                selected = privacyStories == key,
                                onClick = {
                                    privacyStories = key
                                    messengerVm.updatePrivacy(privacyLastSeen, privacyStories)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: AppPreferencesState,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSaveTurnConfig: (url: String, user: String, cred: String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current

    var turnUrl by remember(prefs.turnConfig.url) { mutableStateOf(prefs.turnConfig.url) }
    var turnUser by remember(prefs.turnConfig.username) { mutableStateOf(prefs.turnConfig.username) }
    var turnCred by remember(prefs.turnConfig.credential) { mutableStateOf(prefs.turnConfig.credential) }
    var turnStatusMsg by remember { mutableStateOf<String?>(null) }
    var turnErrorMsg by remember { mutableStateOf<String?>(null) }

    PayvandBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                        }
                    },
                    title = { Text(strings.settingsTitle) }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.language == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.nativeName) },
                                modifier = Modifier.testTag("settings_lang_${lang.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(strings.themeLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemePreference.SYSTEM to strings.themeSystem,
                            ThemePreference.DARK to strings.themeDark,
                            ThemePreference.LIGHT to strings.themeLight
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = prefs.theme == mode,
                                onClick = { onSelectTheme(mode) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_theme_${mode.key}")
                            )
                        }
                    }
                }

                // WebRTC STUN / Optional TURN Configuration Card
                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.turnSettingsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (prefs.turnConfig.isConfigured) {
                            strings.callStunTurnActive
                        } else {
                            strings.callStunReady
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.tealAccent
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "STUN: stun:stun.l.google.com:19302",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.turnOptionalSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = turnUrl,
                        onValueChange = { turnUrl = it; turnStatusMsg = null; turnErrorMsg = null },
                        label = { Text(strings.turnServerUrl) },
                        placeholder = { Text("turn:your-server.example:3478") },
                        singleLine = true,
                        isError = turnErrorMsg != null,
                        modifier = Modifier.fillMaxWidth().testTag("turn_url_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it; turnStatusMsg = null },
                        label = { Text(strings.turnUsername) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = turnCred,
                        onValueChange = { turnCred = it; turnStatusMsg = null },
                        label = { Text(strings.turnCredential) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    PayvandGradientButton(
                        text = strings.saveTurnSettings,
                        onClick = {
                            val cleanedUrl = turnUrl.trim()
                            if (cleanedUrl.isNotEmpty() && !isValidOptionalTurnUrl(cleanedUrl)) {
                                turnErrorMsg = strings.turnInvalidUrlMessage
                                turnStatusMsg = null
                            } else {
                                onSaveTurnConfig(cleanedUrl, turnUser.trim(), turnCred.trim())
                                turnErrorMsg = null
                                turnStatusMsg = if (cleanedUrl.isEmpty()) strings.turnClearedMessage else strings.turnSavedMessage
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_turn_btn")
                    )
                    if (prefs.turnConfig.isConfigured || turnUrl.isNotBlank() || turnUser.isNotBlank() || turnCred.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                turnUrl = ""
                                turnUser = ""
                                turnCred = ""
                                onSaveTurnConfig("", "", "")
                                turnErrorMsg = null
                                turnStatusMsg = strings.turnClearedMessage
                            },
                            modifier = Modifier.fillMaxWidth().testTag("clear_turn_btn")
                        ) {
                            Text(strings.clearTurnSettings)
                        }
                    }
                    if (turnErrorMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(turnErrorMsg!!, color = CallRejectRed, style = MaterialTheme.typography.bodySmall)
                    } else if (turnStatusMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.onlineDot)
                            Spacer(Modifier.width(6.dp))
                            Text(turnStatusMsg!!, color = colors.onlineDot, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Transparent Firebase Console Checklist
                PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.firebaseSetupStatus, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "• Cloud Firestore & Google Sign-In: Provisioned\n" +
                            "• WebRTC Signaling: Active via Firestore\n" +
                            "• Enable in Firebase Console for full production: Phone Auth (SMS OTP), Firebase Storage (media/stories/voice), Firebase Cloud Messaging (background push), and Realtime Database.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(18.dp),
                    color = CallRejectRed.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = strings.signOut, tint = CallRejectRed)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut, color = CallRejectRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
