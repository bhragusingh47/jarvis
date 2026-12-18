package com.example.data.memory

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "MemoryExtractor"
private const val EXTRACTOR_MODEL = "gemini-3.5-flash-lite"
private const val EXTRACTOR_TIMEOUT_MS = 12_000L

class MemoryExtractor {

    private val aiBackend by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private val responseSchema by lazy {
        Schema.obj(
            mapOf(
                "shouldSuggest" to Schema.boolean(
                    description = "True only if the user explicitly stated a non-sensitive, durable personal fact (name, preference, goal, or important long-term context) worth asking permission to save."
                ),
                "category" to Schema.enumeration(
                    values = listOf(
                        MemoryCategory.NAME.label,
                        MemoryCategory.PREFERENCE.label,
                        MemoryCategory.GOAL.label,
                        MemoryCategory.IMPORTANT_INFO.label,
                        MemoryCategory.PERSONAL.label,
                        MemoryCategory.WORK.label,
                        MemoryCategory.LANGUAGE.label
                    ),
                    description = "Category that best matches the extracted memory fact."
                ),
                "fact" to Schema.string(
                    description = "Concise, third-person or neutral statement of the single fact in the user's language (max 160 chars). Empty if shouldSuggest is false."
                ),
                "reason" to Schema.string(
                    description = "Brief 1-line explanation of why remembering this helps personalize future replies."
                )
            )
        )
    }

    private val extractorModel by lazy {
        aiBackend.generativeModel(
            modelName = EXTRACTOR_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@MemoryExtractor.responseSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    """
                    You inspect a single user message for a personal AI assistant (JARVIS) and decide whether it contains a durable, non-sensitive personal fact that JARVIS should ask permission to remember.
                    Extract ONLY if the user clearly shared:
                    - Their name or preferred nickname ("Name")
                    - A personal preference, favorite, habit, or style ("Preference" or "Language")
                    - A goal, target, or ongoing project ("Goal" or "Work")
                    - Important personal context like city/timezone, dietary note, schedule ("Important Info" or "Personal")

                    STRICT SAFETY RULES:
                    - NEVER extract passwords, PINs, OTPs, credit/debit card numbers, bank accounts, UPI IDs, SSN, Aadhaar, PAN, passport numbers, API keys, tokens, or private medical/financial credentials. If present, set shouldSuggest = false.
                    - Do NOT suggest temporary one-off questions ("what is the weather?", "translate this") or assistant commands.
                    - Do NOT repeat facts already present in Existing Memories.
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun extractCandidateMemory(
        userMessage: String,
        existingMemories: List<FirestoreMemory>
    ): PendingMemorySuggestion? {
        val cleaned = userMessage.trim()
        if (cleaned.length < 4) return null

        // Local guard always runs first: never suggest or store sensitive data
        if (SensitiveDataGuard.check(cleaned).isSensitive) {
            return null
        }

        val existingContext = if (existingMemories.isEmpty()) {
            "None"
        } else {
            existingMemories.take(20).joinToString("\n") { "- [${it.category}] ${it.content}" }
        }

        val prompt = """
            Existing Memories:
            $existingContext

            Latest User Message:
            "$cleaned"
        """.trimIndent()

        return try {
            val response = withTimeout(EXTRACTOR_TIMEOUT_MS) {
                extractorModel.generateContent(prompt)
            }
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isEmpty()) return null

            val json = JSONObject(rawJson)
            val shouldSuggest = json.optBoolean("shouldSuggest", false)
            if (!shouldSuggest) return null

            val category = MemoryCategory.normalizeLabel(json.optString("category", MemoryCategory.GENERAL.label))
            val fact = json.optString("fact", "").trim().take(FirestoreMemory.MAX_CONTENT_LENGTH)
            val reason = json.optString("reason", "Personalizes future JARVIS responses.").trim()

            if (fact.length < 3) return null
            if (SensitiveDataGuard.check(fact).isSensitive) return null
            if (isDuplicate(fact, existingMemories)) return null

            PendingMemorySuggestion(
                id = UUID.randomUUID().toString(),
                category = category,
                content = fact,
                reason = reason,
                fromUserMessage = cleaned
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Memory candidate extraction skipped", e)
            null
        }
    }

    private fun isDuplicate(candidate: String, existing: List<FirestoreMemory>): Boolean {
        val normCandidate = candidate.lowercase().replace(Regex("[^\\p{L}\\p{Nd}\\s]"), "").trim()
        return existing.any { mem ->
            val normExisting = mem.content.lowercase().replace(Regex("[^\\p{L}\\p{Nd}\\s]"), "").trim()
            normExisting == normCandidate ||
                (normCandidate.length > 8 && normExisting.contains(normCandidate)) ||
                (normExisting.length > 8 && normCandidate.contains(normExisting))
        }
    }
}
