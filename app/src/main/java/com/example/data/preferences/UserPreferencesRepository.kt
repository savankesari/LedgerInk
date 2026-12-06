package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.ledgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ledger_ink_prefs"
)

data class UserPreferencesState(
    val hasCompletedOnboarding: Boolean = false,
    val bankSmsBannerModeEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hasSeededSampleData: Boolean = false
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val context: Context
) {
    private object Keys {
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val BANK_SMS_BANNER_MODE = booleanPreferencesKey("bank_sms_banner_mode_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HAS_SEEDED_SAMPLE_DATA = booleanPreferencesKey("has_seeded_sample_data")
    }

    val preferencesFlow: Flow<UserPreferencesState> = context.ledgerDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        UserPreferencesState(
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            bankSmsBannerModeEnabled = prefs[Keys.BANK_SMS_BANNER_MODE] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            themeMode = themeMode,
            hasSeededSampleData = prefs[Keys.HAS_SEEDED_SAMPLE_DATA] ?: false
        )
    }

    suspend fun isBankSmsBannerModeEnabled(): Boolean {
        return preferencesFlow.first().bankSmsBannerModeEnabled
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.ledgerDataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun setBankSmsBannerModeEnabled(enabled: Boolean) {
        context.ledgerDataStore.edit { prefs ->
            prefs[Keys.BANK_SMS_BANNER_MODE] = enabled
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.ledgerDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ledgerDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun markSampleDataSeeded() {
        context.ledgerDataStore.edit { prefs ->
            prefs[Keys.HAS_SEEDED_SAMPLE_DATA] = true
        }
    }
}
