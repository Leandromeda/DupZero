package com.dupzero.app.domain.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    private val ptBrLocale = Locale("pt", "BR")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIdx = 0
        while (value >= 1024.0 && unitIdx < units.lastIndex) {
            value /= 1024.0
            unitIdx++
        }
        val pattern = if (unitIdx == 0) "#,##0" else "#,##0.#"
        val formatter = DecimalFormat(pattern, DecimalFormatSymbols(ptBrLocale))
        return "${formatter.format(value)} ${units[unitIdx]}"
    }

    fun formatDate(epochMs: Long): String {
        if (epochMs <= 0L) return "Data desconhecida"
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", ptBrLocale)
        return sdf.format(Date(epochMs))
    }

    fun formatDuration(ms: Long): String {
        return when {
            ms < 1000L -> "${ms}ms"
            ms < 60_000L -> "${"%.1f".format(ptBrLocale, ms / 1000.0)}s"
            else -> {
                val mins = ms / 60_000L
                val secs = (ms % 60_000L) / 1000L
                "${mins}m ${secs}s"
            }
        }
    }
}
