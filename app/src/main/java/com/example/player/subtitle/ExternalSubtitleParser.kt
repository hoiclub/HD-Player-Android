package com.example.player.subtitle

import android.content.Context
import android.net.Uri
import com.example.data.local.SubtitleCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.UUID

object ExternalSubtitleParser {

    suspend fun loadFromUri(context: Context, uri: Uri): List<SubtitleCue> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (raw.isBlank()) return@runCatching emptyList()
            if (raw.trimStart().startsWith("WEBVTT", ignoreCase = true)) {
                parseVtt(raw)
            } else {
                parseSrt(raw)
            }
        }.getOrDefault(emptyList())
    }

    fun parseSrt(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n").trim()
        val blocks = normalized.split(Regex("\n\\s*\n"))
        val timeRegex = Regex("""(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})""")

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.size < 2) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex == -1) continue

            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1])
            val endMs = parseTimestampMs(match.groupValues[2])
            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .replace(Regex("<[^>]+>"), "")
                .trim()

            if (text.isNotEmpty()) {
                cues.add(
                    SubtitleCue(
                        id = UUID.randomUUID().toString(),
                        startMs = startMs,
                        endMs = endMs,
                        text = text,
                        isLiveAi = false
                    )
                )
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun parseVtt(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n").trim()
        val blocks = normalized.split(Regex("\n\\s*\n"))
        val timeRegex = Regex("""((?:\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}[.,]\d{1,3})""")

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty() || lines[0].startsWith("WEBVTT", ignoreCase = true)) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex == -1) continue

            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1])
            val endMs = parseTimestampMs(match.groupValues[2])
            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .replace(Regex("<[^>]+>"), "")
                .trim()

            if (text.isNotEmpty()) {
                cues.add(
                    SubtitleCue(
                        id = UUID.randomUUID().toString(),
                        startMs = startMs,
                        endMs = endMs,
                        text = text,
                        isLiveAi = false
                    )
                )
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun exportToSrt(cues: List<SubtitleCue>): String {
        return cues.sortedBy { it.startMs }.mapIndexed { index, cue ->
            val combined = if (!cue.translatedText.isNullOrBlank()) {
                "${cue.text}\n${cue.translatedText}"
            } else {
                cue.text
            }
            "${index + 1}\n${formatSrtTime(cue.startMs)} --> ${formatSrtTime(cue.endMs)}\n$combined\n"
        }.joinToString("\n")
    }

    private fun parseTimestampMs(raw: String): Long {
        val clean = raw.trim().replace(',', '.')
        val parts = clean.split(':')
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val secParts = parts[2].split('.')
                val s = secParts[0].toLongOrNull() ?: 0L
                val ms = secParts.getOrElse(1) { "0" }.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                h * 3_600_000L + m * 60_000L + s * 1_000L + ms
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val secParts = parts[1].split('.')
                val s = secParts[0].toLongOrNull() ?: 0L
                val ms = secParts.getOrElse(1) { "0" }.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                m * 60_000L + s * 1_000L + ms
            }
            else -> 0L
        }
    }

    private fun formatSrtTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
