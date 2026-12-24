package com.mediasaver.app.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object DownloadManagerSummaryFormatter {
    fun format(activeCount: Int, totalBytesPerSecond: Long, etaSeconds: Long?): String {
        if (activeCount <= 0) return "No active downloads"
        val speed = formatSpeed(totalBytesPerSecond)
        val eta = etaSeconds?.takeIf { it >= 0 }?.let { "$it s left" } ?: "time left unknown"
        return "$activeCount active · $speed/s · $eta"
    }

    fun formatSpeed(bytesPerSecond: Long): String = formatSize(bytesPerSecond.coerceAtLeast(0))

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("kB", "MB", "GB", "TB")
        val group = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(1, units.size)
        val value = bytes / 1024.0.pow(group.toDouble())
        return "${DecimalFormat("#,##0.#", DecimalFormatSymbols(Locale.US)).format(value)} ${units[group - 1]}"
    }
}
