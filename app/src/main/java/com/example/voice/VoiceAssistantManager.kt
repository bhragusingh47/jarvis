package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.preferences.LanguageMode
import com.example.data.preferences.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceAssistantManager"

sealed interface VoiceAssistantState {
    data object Idle : VoiceAssistantState
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : VoiceAssistantState
    data class Processing(val transcript: String = "") : VoiceAssistantState
    data class Speaking(val text: String = "") : VoiceAssistantState
    data class Error(val message: String, val isPermissionError: Boolean = false) : VoiceAssistantState
}

class VoiceAssistantManager(
    context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<VoiceAssistantState>(VoiceAssistantState.Idle)
    val state: StateFlow<VoiceAssistantState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var pendingSpeech: Pair<String, Locale>? = null
    private var activeUtteranceId: String? = null
    private var userCancelledListening = false
    private var isDestroyed = false

    init {
        mainHandler.post {
            if (!isDestroyed) {
                initTts()
            }
        }
    }

    private fun initTts() {
        if (isDestroyed || tts != null) return
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isTtsReady = true
                    tts?.setSpeechRate(1.02f)
                    tts?.setPitch(1.0f)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                val currentText = (_state.value as? VoiceAssistantState.Speaking)?.text.orEmpty()
                                _state.value = VoiceAssistantState.Speaking(currentText)
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                mainHandler.post {
                                    if (_state.value is VoiceAssistantState.Speaking) {
                                        _state.value = VoiceAssistantState.Idle
                                    }
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                mainHandler.post {
                                    _state.value = VoiceAssistantState.Error("Voice playback failed on this device.")
                                }
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId == activeUtteranceId) {
                                Log.e(TAG, "TTS utterance error code=$errorCode")
                                mainHandler.post {
                                    _state.value = VoiceAssistantState.Error("Voice playback encountered an error.")
                                }
                            }
                        }
                    })

                    pendingSpeech?.let { (text, locale) ->
                        pendingSpeech = null
                        speakInternal(text, locale)
                    }
                } else {
                    Log.e(TAG, "TextToSpeech initialization failed with status=$status")
                    isTtsReady = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech instance", e)
            isTtsReady = false
        }
    }

    fun startListening(voiceLanguage: VoiceLanguage) {
        mainHandler.post {
            stopSpeakingInternal()
            userCancelledListening = false

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = VoiceAssistantState.Error(
                    "Speech recognition service is not available on this device."
                )
                return@post
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(createRecognitionListener())
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLanguage.localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, voiceLanguage.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                _state.value = VoiceAssistantState.Listening()
                speechRecognizer?.startListening(intent)
            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission missing when starting SpeechRecognizer", e)
                _state.value = VoiceAssistantState.Error(
                    message = "Microphone permission is required for voice commands.",
                    isPermissionError = true
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start SpeechRecognizer", e)
                _state.value = VoiceAssistantState.Error(
                    e.localizedMessage ?: "Unable to start speech recognition."
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            if (_state.value is VoiceAssistantState.Listening) {
                _state.value = VoiceAssistantState.Processing()
                try {
                    speechRecognizer?.stopListening()
                } catch (e: Exception) {
                    Log.w(TAG, "Error stopping SpeechRecognizer", e)
                    _state.value = VoiceAssistantState.Idle
                }
            }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            userCancelledListening = true
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling SpeechRecognizer", e)
            }
            if (_state.value is VoiceAssistantState.Listening || _state.value is VoiceAssistantState.Processing) {
                _state.value = VoiceAssistantState.Idle
            }
        }
    }

    fun markProcessing(transcript: String = "") {
        _state.value = VoiceAssistantState.Processing(transcript)
    }

    fun markIdleIfProcessing() {
        if (_state.value is VoiceAssistantState.Processing) {
            _state.value = VoiceAssistantState.Idle
        }
    }

    fun speakResponse(
        rawText: String,
        languageMode: LanguageMode,
        voiceLanguage: VoiceLanguage
    ) {
        val cleanText = sanitizeForSpeech(rawText)
        if (cleanText.isBlank()) {
            markIdleIfProcessing()
            return
        }
        val locale = selectOutputLocale(cleanText, languageMode, voiceLanguage)
        mainHandler.post {
            if (!isTtsReady) {
                pendingSpeech = cleanText to locale
                _state.value = VoiceAssistantState.Speaking(cleanText)
                return@post
            }
            speakInternal(cleanText, locale)
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopSpeakingInternal()
            if (_state.value is VoiceAssistantState.Speaking) {
                _state.value = VoiceAssistantState.Idle
            }
        }
    }

    fun onPermissionDenied() {
        _state.value = VoiceAssistantState.Error(
            message = "Microphone permission was denied. Grant Microphone access to use voice commands.",
            isPermissionError = true
        )
    }

    fun dismissError() {
        if (_state.value is VoiceAssistantState.Error) {
            _state.value = VoiceAssistantState.Idle
        }
    }

    private fun stopSpeakingInternal() {
        pendingSpeech = null
        activeUtteranceId = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
    }

    private fun speakInternal(cleanText: String, preferredLocale: Locale) {
        val engine = tts ?: run {
            _state.value = VoiceAssistantState.Error("Text-to-Speech engine is unavailable on this device.")
            return
        }

        val langResult = engine.setLanguage(preferredLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w(TAG, "Preferred TTS locale ${preferredLocale.toLanguageTag()} unavailable; falling back")
            val fallbackLocale = if (preferredLocale.language == "hi") Locale.forLanguageTag("hi-IN") else Locale.US
            val fallbackResult = engine.setLanguage(fallbackLocale)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
        }

        val chunks = splitSpeechChunks(cleanText, TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000))
        if (chunks.isEmpty()) {
            _state.value = VoiceAssistantState.Idle
            return
        }

        _state.value = VoiceAssistantState.Speaking(cleanText)
        val lastIndex = chunks.lastIndex
        chunks.forEachIndexed { index, chunk ->
            val utteranceId = if (index == lastIndex) {
                UUID.randomUUID().toString().also { activeUtteranceId = it }
            } else {
                "chunk_${index}_${System.currentTimeMillis()}"
            }
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = engine.speak(chunk, queueMode, null, utteranceId)
            if (result == TextToSpeech.ERROR) {
                Log.e(TAG, "TTS speak returned ERROR for chunk $index")
                _state.value = VoiceAssistantState.Error("Unable to play voice response.")
                return
            }
        }
    }

    private fun selectOutputLocale(
        text: String,
        languageMode: LanguageMode,
        voiceLanguage: VoiceLanguage
    ): Locale {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        return when {
            hasDevanagari || languageMode == LanguageMode.HINDI -> Locale.forLanguageTag("hi-IN")
            voiceLanguage == VoiceLanguage.EN_US -> Locale.US
            else -> Locale.forLanguageTag("en-IN")
        }
    }

    private fun sanitizeForSpeech(rawText: String): String {
        return rawText
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("[*_`#>~]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun splitSpeechChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val end = (start + maxLen).coerceAtMost(text.length)
            if (end == text.length) {
                chunks.add(text.substring(start).trim())
                break
            }
            val splitAt = text.lastIndexOfAny(charArrayOf('.', '।', '!', '?', '\n', ' '), startIndex = end)
            val cut = if (splitAt > start) splitAt + 1 else end
            chunks.add(text.substring(start, cut).trim())
            start = cut
        }
        return chunks.filter { it.isNotBlank() }
    }

    private fun createRecognitionListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!userCancelledListening) {
                _state.value = VoiceAssistantState.Listening()
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val current = _state.value
            if (current is VoiceAssistantState.Listening) {
                _state.value = current.copy(rmsDb = rmsdB)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            val current = _state.value
            if (current is VoiceAssistantState.Listening) {
                _state.value = VoiceAssistantState.Processing(current.partialText)
            }
        }

        override fun onError(error: Int) {
            if (userCancelledListening) {
                userCancelledListening = false
                _state.value = VoiceAssistantState.Idle
                return
            }
            Log.w(TAG, "SpeechRecognizer error code=$error")
            val isPermission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check your microphone."
                SpeechRecognizer.ERROR_CLIENT -> "Voice input cancelled."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition. Check your connection."
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap the microphone and try speaking again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Please try again."
                SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error. Please try again."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the microphone to try again."
                else -> "Speech recognition failed (code $error). Please try again."
            }
            _state.value = if (error == SpeechRecognizer.ERROR_CLIENT) {
                VoiceAssistantState.Idle
            } else {
                VoiceAssistantState.Error(message = message, isPermissionError = isPermission)
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            if (transcript.isNotEmpty()) {
                _state.value = VoiceAssistantState.Processing(transcript)
                onTranscriptReady(transcript)
            } else {
                _state.value = VoiceAssistantState.Error(
                    "Didn't catch that. Tap the microphone and try speaking again."
                )
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty() && _state.value is VoiceAssistantState.Listening) {
                _state.value = VoiceAssistantState.Listening(partialText = partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun destroy() {
        isDestroyed = true
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying SpeechRecognizer", e)
            }
            speechRecognizer = null

            try {
                tts?.stop()
                tts?.shutdown()
            } catch (e: Exception) {
                Log.w(TAG, "Error shutting down TTS", e)
            }
            tts = null
        }
    }
}
