package com.example.paperleaf.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatFileSize(bytes: Long?): String? {
        if (bytes == null || bytes < 0L) return null
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${DecimalFormat("0.#").format(kb)} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return "${DecimalFormat("0.#").format(mb)} MB"
        val gb = mb / 1024.0
        return "${DecimalFormat("0.##").format(gb)} GB"
    }

    fun formatRelativeTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = (nowMs - epochMs).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1L -> "Just now"
            minutes < 60L -> "${minutes}m ago"
            hours < 24L -> "${hours}h ago"
            days == 1L -> "Yesterday"
            days < 7L -> "${days}d ago"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochMs))
        }
    }

    fun suggestCopyFilename(originalName: String): String {
        val base = originalName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "Document" }
        return "${base}_copy.pdf"
    }

    fun middleTruncateFilename(name: String, maxChars: Int = 28): String {
        if (name.length <= maxChars) return name
        val dotIndex = name.lastIndexOf('.')
        val ext = if (dotIndex > 0 && name.length - dotIndex <= 6) name.substring(dotIndex) else ""
        val keepEnd = (ext.length + 4).coerceAtMost(maxChars / 2)
        val keepStart = (maxChars - keepEnd - 1).coerceAtLeast(4)
        return "${name.take(keepStart)}…${name.takeLast(keepEnd)}"
    }
}
