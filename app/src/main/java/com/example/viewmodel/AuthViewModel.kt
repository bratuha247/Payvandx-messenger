package com.example.viewmodel

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthRepository
import com.example.data.PhoneVerificationEvent
import com.example.data.UserRepository
import com.example.model.UserPublic
import com.example.util.CountryCode
import com.example.util.PhoneCountryData
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed interface OnboardingStage {
    data object Splash : OnboardingStage
    data object GoogleSignIn : OnboardingStage
    data object PhoneEntry : OnboardingStage
    data object OtpCodeEntry : OnboardingStage
    data object ProfileSetup : OnboardingStage
    data class AuthenticatedReady(val user: UserPublic) : OnboardingStage
}

data class AuthUiState(
    val stage: OnboardingStage = OnboardingStage.Splash,
    val firebaseUser: FirebaseUser? = null,
    val selectedCountry: CountryCode = PhoneCountryData.defaultCountry,
    val phoneInput: String = "",
    val e164Phone: String = "",
    val otpCode: String = "",
    val verificationId: String? = null,
    val resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    val countdownSeconds: Int = 0,
    val fullNameInput: String = "",
    val usernameInput: String = "",
    val bioInput: String = "",
    val selectedPhotoUri: Uri? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val phoneProviderHelpVisible: Boolean = false,
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null
    private var profileObserveJob: Job? = null

    init {
        observeAuthAndProfile()
    }

    private fun observeAuthAndProfile() {
        viewModelScope.launch {
            delay(1300L) // Brief animated splash showcase
            authRepository.authStateFlow().collectLatest { fbUser ->
                profileObserveJob?.cancel()
                if (fbUser == null) {
                    _uiState.value = _uiState.value.copy(
                        stage = OnboardingStage.GoogleSignIn,
                        firebaseUser = null,
                        isLoading = false,
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        firebaseUser = fbUser,
                        fullNameInput = _uiState.value.fullNameInput.ifBlank { fbUser.displayName.orEmpty() },
                    )
                    profileObserveJob = viewModelScope.launch {
                        userRepository.observeUser(fbUser.uid).collectLatest { profile ->
                            val currentStage = _uiState.value.stage
                            if (profile != null && profile.phoneVerified) {
                                _uiState.value = _uiState.value.copy(
                                    stage = OnboardingStage.AuthenticatedReady(profile),
                                    isLoading = false,
                                    errorMessage = null,
                                )
                            } else if (!fbUser.phoneNumber.isNullOrBlank()) {
                                _uiState.value = _uiState.value.copy(
                                    stage = OnboardingStage.ProfileSetup,
                                    e164Phone = fbUser.phoneNumber.orEmpty(),
                                    isLoading = false,
                                )
                            } else if (currentStage !is OnboardingStage.OtpCodeEntry) {
                                _uiState.value = _uiState.value.copy(
                                    stage = OnboardingStage.PhoneEntry,
                                    isLoading = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun tryAutoSignIn(context: Context) {
        viewModelScope.launch {
            authRepository.attemptAutoGoogleSignIn(context)
        }
    }

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = authRepository.signInWithGoogle(context)
            if (result.isFailure) {
                val msg = result.exceptionOrNull()?.localizedMessage
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = msg
                )
            }
        }
    }

    fun selectCountry(country: CountryCode) {
        _uiState.value = _uiState.value.copy(selectedCountry = country, errorMessage = null)
    }

    fun updatePhoneInput(input: String) {
        _uiState.value = _uiState.value.copy(phoneInput = input, errorMessage = null)
    }

    fun updateOtpInput(code: String) {
        val digits = code.filter { it.isDigit() }.take(6)
        _uiState.value = _uiState.value.copy(otpCode = digits, errorMessage = null)
    }

    fun sendPhoneOtp(activity: Activity, isResend: Boolean = false) {
        val state = _uiState.value
        val e164 = PhoneCountryData.normalizeE164(state.selectedCountry.dialCode, state.phoneInput)
        if (!PhoneCountryData.isValidE164(e164)) {
            _uiState.value = state.copy(errorMessage = "Invalid phone number format. Example: ${state.selectedCountry.dialCode} ${state.selectedCountry.example}")
            return
        }
        _uiState.value = state.copy(
            isLoading = true,
            errorMessage = null,
            e164Phone = e164,
            phoneProviderHelpVisible = false
        )
        authRepository.startPhoneNumberVerification(
            activity = activity,
            e164PhoneNumber = e164,
            resendingToken = if (isResend) state.resendToken else null
        ) { event ->
            when (event) {
                is PhoneVerificationEvent.CodeSent -> {
                    startCountdown()
                    _uiState.value = _uiState.value.copy(
                        stage = OnboardingStage.OtpCodeEntry,
                        verificationId = event.verificationId,
                        resendToken = event.resendingToken,
                        isLoading = false,
                        errorMessage = null,
                    )
                }

                is PhoneVerificationEvent.AutoVerified -> {
                    countdownJob?.cancel()
                    _uiState.value = _uiState.value.copy(
                        stage = OnboardingStage.ProfileSetup,
                        e164Phone = event.phoneNumber,
                        isLoading = false,
                        errorMessage = null,
                    )
                }

                is PhoneVerificationEvent.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = event.message,
                        phoneProviderHelpVisible = event.isProviderDisabled,
                    )
                }
            }
        }
    }

    fun verifyOtpCode() {
        val state = _uiState.value
        val vId = state.verificationId ?: return
        if (state.otpCode.length < 6) {
            _uiState.value = state.copy(errorMessage = "Enter the 6-digit SMS code")
            return
        }
        viewModelScope.launch {
            _uiState.value = state.copy(isLoading = true, errorMessage = null)
            val result = authRepository.verifyOtpCode(vId, state.otpCode, state.e164Phone)
            result.onSuccess { verifiedPhone ->
                countdownJob?.cancel()
                _uiState.value = _uiState.value.copy(
                    stage = OnboardingStage.ProfileSetup,
                    e164Phone = verifiedPhone,
                    isLoading = false,
                    errorMessage = null,
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "Invalid verification code",
                )
            }
        }
    }

    fun backToPhoneEntry() {
        countdownJob?.cancel()
        _uiState.value = _uiState.value.copy(
            stage = OnboardingStage.PhoneEntry,
            otpCode = "",
            countdownSeconds = 0,
            errorMessage = null,
        )
    }

    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (sec in 60 downTo 0) {
                _uiState.value = _uiState.value.copy(countdownSeconds = sec)
                if (sec > 0) delay(1000L)
            }
        }
    }

    fun updateProfileFields(fullName: String? = null, username: String? = null, bio: String? = null, photoUri: Uri? = null) {
        _uiState.value = _uiState.value.copy(
            fullNameInput = fullName ?: _uiState.value.fullNameInput,
            usernameInput = username ?: _uiState.value.usernameInput,
            bioInput = bio ?: _uiState.value.bioInput,
            selectedPhotoUri = photoUri ?: _uiState.value.selectedPhotoUri,
            errorMessage = null,
        )
    }

    fun submitProfile() {
        val state = _uiState.value
        val uid = state.firebaseUser?.uid ?: return
        val name = state.fullNameInput.trim()
        val handle = state.usernameInput.trim().removePrefix("@")
        if (name.isBlank()) {
            _uiState.value = state.copy(errorMessage = "Please enter your full name")
            return
        }
        if (handle.length < 3 || !handle.matches(Regex("^[a-zA-Z0-9_]+$"))) {
            _uiState.value = state.copy(errorMessage = "Username must be 3+ letters, numbers, or _")
            return
        }
        val phone = state.e164Phone.ifBlank { state.firebaseUser.phoneNumber.orEmpty() }
        if (!PhoneCountryData.isValidE164(phone)) {
            _uiState.value = state.copy(stage = OnboardingStage.PhoneEntry, errorMessage = "Phone verification required")
            return
        }

        viewModelScope.launch {
            _uiState.value = state.copy(isLoading = true, errorMessage = null)
            val available = userRepository.isUsernameAvailable(handle, uid)
            if (!available) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "@$handle is already taken"
                )
                return@launch
            }
            val result = userRepository.saveCompleteProfile(
                fullName = name,
                username = handle,
                bio = state.bioInput,
                e164Phone = phone,
                photoUri = state.selectedPhotoUri,
            )
            result.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "Failed to save profile"
                )
            }
        }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            userRepository.setOnlineStatus(false)
            authRepository.signOut(context)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
