package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.AppPreferencesRepository
import com.example.data.AppPreferencesState
import com.example.data.AuthRepository
import com.example.data.CallSignalingRepository
import com.example.data.ChatRepository
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.data.findActivity
import com.example.model.CallType
import com.example.model.UserPublic
import com.example.rtc.WebRtcManager
import com.example.service.PayvandMessagingService
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.IncomingCallOverlay
import com.example.ui.screens.MainTabsScreen
import com.example.ui.screens.PhoneVerificationScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.PayvandXTheme
import com.example.util.LocalStrings
import com.example.util.stringsFor
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.CallViewModel
import com.example.viewmodel.MessengerViewModel
import com.example.viewmodel.OnboardingStage
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable data object Tabs : AppRoute
    @Serializable data class Chat(val conversationId: String) : AppRoute
    @Serializable data object Profile : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data class Camera(val target: String) : AppRoute // "chat" | "story"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PayvandMessagingService.ensureChannels(applicationContext)

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember { AppPreferencesRepository(context) }
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferencesState())
            val strings = remember(prefs.language) { stringsFor(prefs.language) }
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(LocalStrings provides strings) {
                PayvandXTheme(themePreference = prefs.theme) {
                    PayvandRootApp(
                        prefs = prefs,
                        onSelectLanguage = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                        onSelectTheme = { theme -> scope.launch { prefsRepo.setTheme(theme) } },
                        onSaveTurnConfig = { url, user, cred ->
                            scope.launch { prefsRepo.setTurnConfig(url, user, cred) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PayvandRootApp(
    prefs: AppPreferencesState,
    onSelectLanguage: (com.example.util.AppLanguage) -> Unit,
    onSelectTheme: (com.example.ui.theme.ThemePreference) -> Unit,
    onSaveTurnConfig: (String, String, String) -> Unit,
) {
    val context = LocalContext.current
    val authVm: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AuthViewModel(AuthRepository(), UserRepository(db))
            }
        }
    )

    val authState by authVm.uiState.collectAsStateWithLifecycle()

    when (val stage = authState.stage) {
        is OnboardingStage.Splash -> SplashScreen()

        is OnboardingStage.GoogleSignIn -> GoogleSignInScreen(
            state = authState,
            currentLanguage = prefs.language,
            onLanguageSelected = onSelectLanguage,
            onGoogleSignIn = { authVm.signInWithGoogle(context) },
            onTryAutoSignIn = { authVm.tryAutoSignIn(context) }
        )

        is OnboardingStage.PhoneEntry -> PhoneVerificationScreen(
            state = authState,
            isOtpStep = false,
            onSelectCountry = authVm::selectCountry,
            onPhoneChange = authVm::updatePhoneInput,
            onSendOtp = {
                context.findActivity()?.let { act -> authVm.sendPhoneOtp(act, isResend = false) }
            },
            onOtpChange = authVm::updateOtpInput,
            onVerifyOtp = authVm::verifyOtpCode,
            onResendOtp = {
                context.findActivity()?.let { act -> authVm.sendPhoneOtp(act, isResend = true) }
            },
            onChangePhone = authVm::backToPhoneEntry,
            onSignOut = { authVm.signOut(context) }
        )

        is OnboardingStage.OtpCodeEntry -> PhoneVerificationScreen(
            state = authState,
            isOtpStep = true,
            onSelectCountry = authVm::selectCountry,
            onPhoneChange = authVm::updatePhoneInput,
            onSendOtp = {},
            onOtpChange = authVm::updateOtpInput,
            onVerifyOtp = authVm::verifyOtpCode,
            onResendOtp = {
                context.findActivity()?.let { act -> authVm.sendPhoneOtp(act, isResend = true) }
            },
            onChangePhone = authVm::backToPhoneEntry,
            onSignOut = { authVm.signOut(context) }
        )

        is OnboardingStage.ProfileSetup -> ProfileSetupScreen(
            state = authState,
            onFieldsChange = authVm::updateProfileFields,
            onSubmit = authVm::submitProfile
        )

        is OnboardingStage.AuthenticatedReady -> {
            val uid = stage.user.userId
            key(uid) {
                AuthenticatedMessengerApp(
                    currentUserId = uid,
                    currentUserName = stage.user.fullName,
                    prefs = prefs,
                    onSelectLanguage = onSelectLanguage,
                    onSelectTheme = onSelectTheme,
                    onSaveTurnConfig = onSaveTurnConfig,
                    onSignOut = { authVm.signOut(context) }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedMessengerApp(
    currentUserId: String,
    currentUserName: String,
    prefs: AppPreferencesState,
    onSelectLanguage: (com.example.util.AppLanguage) -> Unit,
    onSelectTheme: (com.example.ui.theme.ThemePreference) -> Unit,
    onSaveTurnConfig: (String, String, String) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current

    // Request POST_NOTIFICATIONS runtime permission on Android 13+
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val messengerVm: MessengerViewModel = viewModel(
        key = "msg_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MessengerViewModel(
                    currentUserId = currentUserId,
                    userRepository = UserRepository(db),
                    chatRepository = ChatRepository(db),
                    storyRepository = StoryRepository(db),
                )
            }
        }
    )

    val callVm: CallViewModel = viewModel(
        key = "call_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CallViewModel(
                    currentUserId = currentUserId,
                    appContext = app,
                    signalingRepo = CallSignalingRepository(db),
                    prefsRepo = AppPreferencesRepository(app),
                    webRtcManager = WebRtcManager(app),
                )
            }
        }
    )

    // Runtime permission gate for WebRTC audio/video calls
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { grants ->
            val audioOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (audioOk) {
                pendingCallAction?.invoke()
            }
            pendingCallAction = null
        }
    )

    fun launchWithCallPermissions(isVideo: Boolean, action: () -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            action()
        } else {
            pendingCallAction = action
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    val callUiState by callVm.callUiState.collectAsStateWithLifecycle()
    val actionError by messengerVm.actionError.collectAsStateWithLifecycle()
    val actionStatus by messengerVm.actionStatus.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionError, actionStatus) {
        val msg = actionError ?: actionStatus
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            messengerVm.clearFeedback()
        }
    }

    val navController = rememberNavController()
    var pendingChatCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingStoryCameraUri by remember { mutableStateOf<Uri?>(null) }

    val startVoiceCall: (UserPublic) -> Unit = { peer ->
        launchWithCallPermissions(isVideo = false) {
            callVm.startOutgoingCall(peer.userId, currentUserName, peer.fullName, CallType.AUDIO)
        }
    }
    val startVideoCall: (UserPublic) -> Unit = { peer ->
        launchWithCallPermissions(isVideo = true) {
            callVm.startOutgoingCall(peer.userId, currentUserName, peer.fullName, CallType.VIDEO)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                NavHost(navController = navController, startDestination = AppRoute.Tabs) {
                    composable<AppRoute.Tabs> {
                        MainTabsScreen(
                            currentUserId = currentUserId,
                            messengerVm = messengerVm,
                            callVm = callVm,
                            turnConfig = prefs.turnConfig,
                            onOpenChat = { convId ->
                                messengerVm.openConversation(convId)
                                navController.navigate(AppRoute.Chat(convId))
                            },
                            onOpenProfile = { navController.navigate(AppRoute.Profile) },
                            onOpenSettings = { navController.navigate(AppRoute.Settings) },
                            onOpenCameraForStory = { navController.navigate(AppRoute.Camera("story")) },
                            pendingStoryUri = pendingStoryCameraUri,
                            onClearPendingStoryUri = { pendingStoryCameraUri = null },
                            onStartVoiceCall = startVoiceCall,
                            onStartVideoCall = startVideoCall,
                        )
                    }

                    composable<AppRoute.Chat> {
                        ChatDetailScreen(
                            currentUserId = currentUserId,
                            messengerVm = messengerVm,
                            onBack = {
                                messengerVm.closeConversation()
                                navController.popBackStack()
                            },
                            onOpenCamera = { navController.navigate(AppRoute.Camera("chat")) },
                            pendingCameraUri = pendingChatCameraUri,
                            onClearPendingCameraUri = { pendingChatCameraUri = null },
                            onStartVoiceCall = startVoiceCall,
                            onStartVideoCall = startVideoCall,
                        )
                    }

                    composable<AppRoute.Profile> {
                        ProfileScreen(
                            messengerVm = messengerVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AppRoute.Settings> {
                        SettingsScreen(
                            prefs = prefs,
                            onSelectLanguage = onSelectLanguage,
                            onSelectTheme = onSelectTheme,
                            onSaveTurnConfig = onSaveTurnConfig,
                            onSignOut = onSignOut,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AppRoute.Camera> { entry ->
                        val route = entry.toRoute<AppRoute.Camera>()
                        CameraCaptureScreen(
                            onCaptured = { uri ->
                                if (route.target == "story") pendingStoryCameraUri = uri
                                else pendingChatCameraUri = uri
                                navController.popBackStack()
                            },
                            onClose = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        // Full-screen Incoming Call overlay or Active WebRTC Call overlay
        val activeCall = callUiState.call
        val incomingCall = callUiState.incomingCall
        if (activeCall != null) {
            ActiveCallScreen(
                currentUserId = currentUserId,
                callVm = callVm,
                callUiState = callUiState
            )
        } else if (incomingCall != null) {
            IncomingCallOverlay(
                call = incomingCall,
                onAccept = {
                    val isVideo = CallType.fromWire(incomingCall.callType) == CallType.VIDEO
                    launchWithCallPermissions(isVideo = isVideo) {
                        callVm.acceptIncomingCall(incomingCall)
                    }
                },
                onReject = { callVm.rejectIncomingCall(incomingCall) }
            )
        }
    }
}
