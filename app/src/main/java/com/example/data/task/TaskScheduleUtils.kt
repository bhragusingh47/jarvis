package com.example.data.task

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface ScheduleValidationResult {
    data class Valid(
        val dueDate: String,
        val dueTime: String,
        val dueAtMillis: Long,
        val reminderEnabled: Boolean
    ) : ScheduleValidationResult

    data class Invalid(val errorMessage: String) : ScheduleValidationResult
}

object TaskScheduleUtils {

    private val isoDatePattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val time24Pattern = Regex("^(\\d{1,2}):(\\d{2})$")

    fun todayDateString(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(nowMillis))
    }

    fun tomorrowDateString(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(cal.time)
    }

    fun currentDateTimePromptContext(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd (EEEE) HH:mm", Locale.US).apply {
            this.timeZone = timeZone
        }
        return "${fmt.format(Date(nowMillis))} (${timeZone.id})"
    }

    fun parseStrictDate(
        rawDate: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Triple<Int, Int, Int>? {
        val trimmed = rawDate.trim()
        if (!isoDatePattern.matches(trimmed)) return null
        val parts = trimmed.split("-")
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year < 2000 || year > 2100 || month !in 1..12 || day !in 1..31) return null

        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            isLenient = false
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }
        return try {
            cal.time
            Triple(year, month, day)
        } catch (_: Exception) {
            null
        }
    }

    fun parseStrictTime(rawTime: String): Pair<Int, Int>? {
        val trimmed = rawTime.trim()
        val match = time24Pattern.matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    fun formatTime24(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)

    fun toEpochMillis(
        dateTriple: Triple<Int, Int, Int>,
        timePair: Pair<Int, Int>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            isLenient = false
            clear()
            set(Calendar.YEAR, dateTriple.first)
            set(Calendar.MONTH, dateTriple.second - 1)
            set(Calendar.DAY_OF_MONTH, dateTriple.third)
            set(Calendar.HOUR_OF_DAY, timePair.first)
            set(Calendar.MINUTE, timePair.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun validateAndResolveSchedule(
        rawDate: String?,
        rawTime: String?,
        wantsReminder: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ScheduleValidationResult {
        val dateInput = rawDate?.trim().orEmpty()
        val timeInput = rawTime?.trim().orEmpty()

        // No schedule given at all
        if (dateInput.isEmpty() && timeInput.isEmpty()) {
            if (wantsReminder) {
                return ScheduleValidationResult.Invalid(
                    "Please specify a due date and time to schedule a reminder notification."
                )
            }
            return ScheduleValidationResult.Valid(
                dueDate = "",
                dueTime = "",
                dueAtMillis = 0L,
                reminderEnabled = false
            )
        }

        val parsedTime = if (timeInput.isNotEmpty()) {
            parseStrictTime(timeInput)
                ?: return ScheduleValidationResult.Invalid(
                    "Invalid time '$timeInput'. Please provide a valid 24-hour time (HH:mm)."
                )
        } else {
            null
        }

        val resolvedDateStr: String
        val parsedDate: Triple<Int, Int, Int>
        if (dateInput.isNotEmpty()) {
            parsedDate = parseStrictDate(dateInput, timeZone)
                ?: return ScheduleValidationResult.Invalid(
                    "Invalid date '$dateInput'. Please use a real calendar date in YYYY-MM-DD format."
                )
            resolvedDateStr = dateInput
        } else {
            // Only time was provided: pick today if that time is still in the future, otherwise tomorrow
            val todayStr = todayDateString(nowMillis, timeZone)
            val todayTriple = parseStrictDate(todayStr, timeZone)!!
            val todayMillis = toEpochMillis(todayTriple, parsedTime!!, timeZone)
            if (todayMillis > nowMillis) {
                resolvedDateStr = todayStr
                parsedDate = todayTriple
            } else {
                resolvedDateStr = tomorrowDateString(nowMillis, timeZone)
                parsedDate = parseStrictDate(resolvedDateStr, timeZone)!!
            }
        }

        val resolvedTimeStr = if (parsedTime != null) {
            formatTime24(parsedTime.first, parsedTime.second)
        } else if (wantsReminder) {
            "09:00"
        } else {
            ""
        }

        val effectiveTimePair = parsedTime ?: if (wantsReminder) 9 to 0 else 9 to 0
        val dueAtMillis = toEpochMillis(parsedDate, effectiveTimePair, timeZone)

        if (wantsReminder && dueAtMillis <= nowMillis) {
            return ScheduleValidationResult.Invalid(
                "Reminder time ($resolvedDateStr ${resolvedTimeStr}) is in the past. Choose a future date and time."
            )
        }

        return ScheduleValidationResult.Valid(
            dueDate = resolvedDateStr,
            dueTime = resolvedTimeStr,
            dueAtMillis = dueAtMillis,
            reminderEnabled = wantsReminder
        )
    }

    fun computeReminderDelayMs(
        dueAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (dueAtMillis <= nowMillis) return null
        return dueAtMillis - nowMillis
    }

    fun formatScheduleLabel(
        dueDate: String,
        dueTime: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cleanDate = dueDate.trim()
        val cleanTime = dueTime.trim()
        if (cleanDate.isEmpty() && cleanTime.isEmpty()) return ""

        val datePart = when {
            cleanDate.isEmpty() -> ""
            cleanDate == todayDateString(nowMillis, timeZone) -> "Today"
            cleanDate == tomorrowDateString(nowMillis, timeZone) -> "Tomorrow"
            else -> {
                val parsed = parseStrictDate(cleanDate, timeZone)
                if (parsed != null) {
                    val millis = toEpochMillis(parsed, 12 to 0, timeZone)
                    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).apply {
                        this.timeZone = timeZone
                    }.format(Date(millis))
                } else {
                    cleanDate
                }
            }
        }

        val timePart = if (cleanTime.isNotEmpty()) {
            val parsed = parseStrictTime(cleanTime)
            if (parsed != null) {
                val cal = Calendar.getInstance(timeZone, Locale.US).apply {
                    set(Calendar.HOUR_OF_DAY, parsed.first)
                    set(Calendar.MINUTE, parsed.second)
                }
                SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
                    this.timeZone = timeZone
                }.format(cal.time)
            } else {
                cleanTime
            }
        } else {
            ""
        }

        return listOf(datePart, timePart).filter { it.isNotBlank() }.joinToString(" • ")
    }
}
