package com.example.data.preferences

enum class LanguageMode(val displayName: String, val badge: String) {
    AUTO("Auto (English & हिंदी)", "AUTO"),
    ENGLISH("English", "EN"),
    HINDI("हिंदी (Hindi)", "HI"),
    HINGLISH("Hinglish", "HI-EN")
}

enum class VoiceLanguage(val displayName: String, val localeTag: String) {
    EN_US("English (US)", "en-US"),
    EN_IN("English (India)", "en-IN"),
    HI_IN("हिंदी (India)", "hi-IN")
}

enum class PersonalityStyle(val displayName: String, val description: String) {
    FRIENDLY_WITTY("Friendly & Intelligent", "Warm, sharp, conversational Jarvis tone"),
    CONCISE_DIRECT("Concise & Tactical", "Crisp bulleted answers with zero fluff"),
    FORMAL_DETAILED("Thoughtful & Detailed", "Structured explanations with extra context")
}

data class UserSettings(
    val userName: String = "Commander",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.EN_IN,
    val personalityStyle: PersonalityStyle = PersonalityStyle.FRIENDLY_WITTY,
    val autoSpeakReplies: Boolean = true
)
