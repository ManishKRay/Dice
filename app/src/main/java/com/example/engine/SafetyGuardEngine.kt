package com.example.engine

import java.util.Calendar
import java.util.Locale

data class PlayBlockStatus(
    val isBlocked: Boolean,
    val title: String = "",
    val reason: String = "",
    val remainingText: String = "",
)

object SafetyGuardEngine {

    const val PIN_SALT = "dicebot_pin_salt_v1:"
    val COOLDOWN_HOUR_OPTIONS = listOf(6, 10, 12, 18)

    fun hashPin(pin: String): String {
        return ProvablyFairEngine.sha256(PIN_SALT + pin.trim())
    }

    fun verifyPin(enteredPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || enteredPin.isBlank()) return false
        return hashPin(enteredPin) == storedHash
    }

    fun isInsideNightBanWindow(
        nowHour: Int,
        nowMinute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ): Boolean {
        val nowTotal = nowHour.coerceIn(0, 23) * 60 + nowMinute.coerceIn(0, 59)
        val startTotal = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endTotal = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        if (startTotal == endTotal) return false
        return if (startTotal < endTotal) {
            nowTotal in startTotal until endTotal
        } else {
            nowTotal >= startTotal || nowTotal < endTotal
        }
    }

    fun minutesUntilNightBanEnds(
        nowHour: Int,
        nowMinute: Int,
        endHour: Int,
        endMinute: Int,
    ): Int {
        val nowTotal = nowHour.coerceIn(0, 23) * 60 + nowMinute.coerceIn(0, 59)
        val endTotal = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        val diff = endTotal - nowTotal
        return if (diff > 0) diff else diff + 1440
    }

    fun formatTime24(hour: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun formatDurationRemaining(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02dh %02dm %02ds", hours, minutes, seconds)
    }

    fun evaluatePlayBlock(
        nowEpochMs: Long,
        cooldownUntilEpochMs: Long,
        cooldownReason: String,
        nightBanEnabled: Boolean,
        nightStartHour: Int,
        nightStartMinute: Int,
        nightEndHour: Int,
        nightEndMinute: Int,
    ): PlayBlockStatus {
        if (cooldownUntilEpochMs > nowEpochMs) {
            val remaining = cooldownUntilEpochMs - nowEpochMs
            return PlayBlockStatus(
                isBlocked = true,
                title = "Cooldown Period Active",
                reason = cooldownReason.ifBlank { "Safety cooldown active" },
                remainingText = formatDurationRemaining(remaining),
            )
        }

        if (nightBanEnabled) {
            val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val m = cal.get(Calendar.MINUTE)
            if (isInsideNightBanWindow(h, m, nightStartHour, nightStartMinute, nightEndHour, nightEndMinute)) {
                val minsLeft = minutesUntilNightBanEnds(h, m, nightEndHour, nightEndMinute)
                val hrs = minsLeft / 60
                val mins = minsLeft % 60
                return PlayBlockStatus(
                    isBlocked = true,
                    title = "Night Period Strictly Banned",
                    reason = "Play is locked from ${formatTime24(nightStartHour, nightStartMinute)} to ${formatTime24(nightEndHour, nightEndMinute)}",
                    remainingText = String.format(Locale.US, "%02dh %02dm left", hrs, mins),
                )
            }
        }

        return PlayBlockStatus(isBlocked = false)
    }
}
