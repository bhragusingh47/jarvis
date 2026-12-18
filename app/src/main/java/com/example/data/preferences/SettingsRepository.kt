package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val PERSONALITY_STYLE = stringPreferencesKey("personality_style")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
    }

    val settingsFlow: Flow<UserSettings> = context.jarvisDataStore.data.map { prefs ->
        UserSettings(
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Commander",
            languageMode = prefs[Keys.LANGUAGE_MODE]
                ?.let { raw -> LanguageMode.entries.firstOrNull { it.name == raw } }
                ?: LanguageMode.AUTO,
            voiceLanguage = prefs[Keys.VOICE_LANGUAGE]
                ?.let { raw -> VoiceLanguage.entries.firstOrNull { it.name == raw } }
                ?: VoiceLanguage.EN_IN,
            personalityStyle = prefs[Keys.PERSONALITY_STYLE]
                ?.let { raw -> PersonalityStyle.entries.firstOrNull { it.name == raw } }
                ?: PersonalityStyle.FRIENDLY_WITTY,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: true
        )
    }

    suspend fun updateUserName(name: String) {
        val cleaned = name.trim().ifEmpty { "Commander" }
        context.jarvisDataStore.edit { it[Keys.USER_NAME] = cleaned }
    }

    suspend fun updateLanguageMode(mode: LanguageMode) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE_MODE] = mode.name }
    }

    suspend fun updateVoiceLanguage(voiceLanguage: VoiceLanguage) {
        context.jarvisDataStore.edit { it[Keys.VOICE_LANGUAGE] = voiceLanguage.name }
    }

    suspend fun updatePersonalityStyle(style: PersonalityStyle) {
        context.jarvisDataStore.edit { it[Keys.PERSONALITY_STYLE] = style.name }
    }

    suspend fun updateAutoSpeakReplies(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SPEAK_REPLIES] = enabled }
    }
}
