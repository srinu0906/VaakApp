package com.vaak.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class VaakSettings(
    val userName: String = "",
    val targetLanguage: String = "Spanish",
    val geminiApiKey: String = ""
)

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun load(): VaakSettings {
        return VaakSettings(
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            targetLanguage = prefs.getString(KEY_TARGET_LANGUAGE, "Spanish").orEmpty(),
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()
        )
    }

    fun save(settings: VaakSettings) {
        prefs.edit()
            .putString(KEY_USER_NAME, settings.userName.trim())
            .putString(KEY_TARGET_LANGUAGE, settings.targetLanguage.trim().ifEmpty { "Spanish" })
            .putString(KEY_GEMINI_API_KEY, settings.geminiApiKey.trim())
            .apply()
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "vaak_encrypted_prefs"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_TARGET_LANGUAGE = "target_language"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    }
}