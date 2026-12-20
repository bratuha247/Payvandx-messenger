package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "payvandx_prefs")

fun isValidOptionalTurnUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.contains(" ")) return false
    val lower = trimmed.lowercase()
    val hostPart = when {
        lower.startsWith("turns:") -> trimmed.substring(6)
        lower.startsWith("turn:") -> trimmed.substring(5)
        else -> return false
    }
    val hostBeforeParams = hostPart.substringBefore("?").substringBefore("/")
    val hostOnly = hostBeforeParams.substringBefore(":")
    return hostOnly.isNotBlank()
}

data class TurnConfig(
    val url: String = "",
    val username: String = "",
    val credential: String = "",
) {
    val isConfigured: Boolean get() = isValidOptionalTurnUrl(url)
}

data class AppPreferencesState(
    val language: AppLanguage = AppLanguage.TAJIK,
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val turnConfig: TurnConfig = TurnConfig(),
)

class AppPreferencesRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME = stringPreferencesKey("theme_mode")
        val TURN_URL = stringPreferencesKey("turn_server_url")
        val TURN_USERNAME = stringPreferencesKey("turn_username")
        val TURN_CREDENTIAL = stringPreferencesKey("turn_credential")
    }

    val preferencesFlow: Flow<AppPreferencesState> = appContext.dataStore.data.map { prefs ->
        val savedUrl = prefs[Keys.TURN_URL].orEmpty().trim()
        val savedUser = prefs[Keys.TURN_USERNAME].orEmpty().trim()
        val savedCred = prefs[Keys.TURN_CREDENTIAL].orEmpty().trim()
        AppPreferencesState(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            theme = ThemePreference.fromKey(prefs[Keys.THEME]),
            turnConfig = TurnConfig(
                url = if (isValidOptionalTurnUrl(savedUrl)) savedUrl else "",
                username = if (isValidOptionalTurnUrl(savedUrl)) savedUser else "",
                credential = if (isValidOptionalTurnUrl(savedUrl)) savedCred else "",
            )
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }

    suspend fun setTheme(theme: ThemePreference) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.THEME] = theme.key
        }
    }

    suspend fun setTurnConfig(url: String, username: String, credential: String) {
        val trimmedUrl = url.trim()
        appContext.dataStore.edit { prefs ->
            if (isValidOptionalTurnUrl(trimmedUrl)) {
                prefs[Keys.TURN_URL] = trimmedUrl
                prefs[Keys.TURN_USERNAME] = username.trim()
                prefs[Keys.TURN_CREDENTIAL] = credential.trim()
            } else {
                prefs[Keys.TURN_URL] = ""
                prefs[Keys.TURN_USERNAME] = ""
                prefs[Keys.TURN_CREDENTIAL] = ""
            }
        }
    }
}
