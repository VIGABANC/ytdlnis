package com.mediasaver.app.util

internal object PreferenceParsing {
    fun delayRange(value: String?): Pair<Float, Float> {
        val parts = value?.split('-') ?: return 0f to 0f
        if (parts.size != 2) return 0f to 0f
        val min = parts[0].toFloatOrNull() ?: return 0f to 0f
        val max = parts[1].toFloatOrNull() ?: return 0f to 0f
        if (!min.isFinite() || !max.isFinite() || min < 0 || max < min) return 0f to 0f
        return min to max
    }

    fun clockTime(value: String?, fallback: Pair<Int, Int>): Pair<Int, Int> {
        val parts = value?.split(':') ?: return fallback
        if (parts.size != 2) return fallback
        val hour = parts[0].toIntOrNull() ?: return fallback
        val minute = parts[1].toIntOrNull() ?: return fallback
        return if (hour in 0..23 && minute in 0..59) hour to minute else fallback
    }

    fun isWithinSchedule(now: Pair<Int, Int>, start: Pair<Int, Int>, end: Pair<Int, Int>): Boolean {
        val current = now.first * 60 + now.second
        val from = start.first * 60 + start.second
        val until = end.first * 60 + end.second
        return if (from <= until) current in from..until else current >= from || current <= until
    }
}
