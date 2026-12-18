package com.example.data.memory

data class SensitiveCheckResult(
    val isSensitive: Boolean,
    val reason: String? = null
)

object SensitiveDataGuard {
    private val credentialKeywordsRegex = Regex(
        "\\b(password|passcode|passphrase|pin\\s*code|atm\\s*pin|upi\\s*pin|cvv|cvc|otp|one[-\\s]?time\\s*password|secret\\s*key|api\\s*key|private\\s*key|access\\s*token|refresh\\s*token|bank\\s*account|account\\s*number|routing\\s*number|ifsc|passport\\s*number|social\\s*security|ssn|aadhaar|aadhar|pan\\s*card|credit\\s*card|debit\\s*card|पासवर्ड|पिन|ओटीपी|खाता\\s*नंबर|आधार|पैन)\\b",
        RegexOption.IGNORE_CASE
    )

    private val apiKeyPattern = Regex(
        "\\b(AIza[0-9A-Za-z\\-_]{20,}|sk-[0-9A-Za-z]{16,}|ghp_[0-9A-Za-z]{20,}|xox[baprs]-[0-9A-Za-z-]{10,}|ya29\\.[0-9A-Za-z\\-_]{20,})\\b"
    )

    private val privateKeyBlock = Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----")

    private val cardNumberPattern = Regex("\\b(?:\\d[ -]?){13,19}\\b")
    private val ssnPattern = Regex("\\b\\d{3}-\\d{2}-\\d{4}\\b")
    private val panPattern = Regex("\\b[A-Z]{5}\\d{4}[A-Z]\\b")
    private val aadhaarPattern = Regex("\\b\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}\\b")
    private val pinAssignmentPattern = Regex(
        "\\b(pin|otp|passcode|password)\\s*(is|=|:|है)\\s*[A-Za-z0-9@#\$%^&*!\\-_]{3,}",
        RegexOption.IGNORE_CASE
    )

    fun check(text: String): SensitiveCheckResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return SensitiveCheckResult(false)

        if (privateKeyBlock.containsMatchIn(cleaned) || apiKeyPattern.containsMatchIn(cleaned)) {
            return SensitiveCheckResult(
                isSensitive = true,
                reason = "API keys, tokens, and private keys are never saved to memory."
            )
        }
        if (pinAssignmentPattern.containsMatchIn(cleaned) || credentialKeywordsRegex.containsMatchIn(cleaned)) {
            return SensitiveCheckResult(
                isSensitive = true,
                reason = "Passwords, PINs, OTPs, financial details, and ID numbers are protected and cannot be saved."
            )
        }
        if (ssnPattern.containsMatchIn(cleaned) ||
            panPattern.containsMatchIn(cleaned) ||
            aadhaarPattern.containsMatchIn(cleaned) ||
            looksLikePaymentCard(cleaned)
        ) {
            return SensitiveCheckResult(
                isSensitive = true,
                reason = "Sensitive numbers (cards or government IDs) are blocked from memory storage."
            )
        }
        return SensitiveCheckResult(false)
    }

    private fun looksLikePaymentCard(text: String): Boolean {
        return cardNumberPattern.findAll(text).any { match ->
            val digits = match.value.filter(Char::isDigit)
            digits.length in 13..19 && passesLuhn(digits)
        }
    }

    private fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var doubleDigit = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (doubleDigit) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }
}
