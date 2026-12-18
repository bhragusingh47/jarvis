package com.example.data.memory

import com.example.data.local.ChatMessageEntity

object MemoryRelevanceSelector {

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "what", "when", "where",
        "which", "who", "how", "are", "you", "your", "about", "have", "has", "was",
        "were", "will", "would", "can", "could", "should", "please", "tell", "jarvis",
        "help", "need", "want", "make", "give", "mein", "hai", "hain", "aur", "kya",
        "kaise", "mujhe", "mera", "meri", "mere", "karo", "batao", "है", "हैं", "और",
        "क्या", "कैसे", "मुझे", "मेरा", "मेरी", "मेरे", "करो", "बताओ", "को", "का", "की", "के"
    )

    fun selectRelevantMemories(
        allMemories: List<FirestoreMemory>,
        userMessage: String,
        recentHistory: List<ChatMessageEntity>,
        maxItems: Int = 15
    ): List<FirestoreMemory> {
        if (allMemories.isEmpty()) return emptyList()
        if (allMemories.size <= maxItems) {
            return allMemories.sortedWith(
                compareByDescending<FirestoreMemory> { MemoryCategory.fromLabel(it.category).priorityBoost }
                    .thenByDescending { it.updatedAt?.seconds ?: 0L }
            )
        }

        val queryContext = buildString {
            append(userMessage)
            append(' ')
            recentHistory
                .filter { !it.isPreviewSample && it.role == "user" }
                .takeLast(2)
                .forEach {
                    append(it.content)
                    append(' ')
                }
        }
        val queryTokens = tokenize(queryContext)

        return allMemories
            .map { memory ->
                val categoryBoost = MemoryCategory.fromLabel(memory.category).priorityBoost
                val memoryTokens = tokenize("${memory.category} ${memory.content}")
                val overlapCount = if (queryTokens.isEmpty()) {
                    0
                } else {
                    memoryTokens.count { token ->
                        token in queryTokens || queryTokens.any { q ->
                            (q.length >= 4 && token.contains(q)) || (token.length >= 4 && q.contains(token))
                        }
                    }
                }
                val score = categoryBoost + (overlapCount * 30)
                Triple(memory, score, memory.updatedAt?.seconds ?: 0L)
            }
            .sortedWith(
                compareByDescending<Triple<FirestoreMemory, Int, Long>> { it.second }
                    .thenByDescending { it.third }
            )
            .take(maxItems)
            .map { it.first }
    }

    private fun tokenize(text: String): Set<String> {
        return text
            .lowercase()
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()
    }
}
