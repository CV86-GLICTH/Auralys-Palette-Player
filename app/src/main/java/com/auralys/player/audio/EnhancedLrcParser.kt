package com.auralys.player.audio

data class WordToken(
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

data class EnhancedLyricLine(
    val timeMs: Long,
    val endTimeMs: Long,
    val text: String,
    val words: List<WordToken> = emptyList(),
    val translation: String? = null
)

object EnhancedLrcParser {

    private val lineTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordTimestampRegex = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")

    fun parse(rawLrc: String, fallbackDurationMs: Long = 300_000L): List<EnhancedLyricLine> {
        if (rawLrc.isBlank()) return emptyList()

        data class RawEntry(
            val timeMs: Long,
            val content: String
        )

        val entries = mutableListOf<RawEntry>()

        rawLrc.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            val matches = lineTimestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val contentStart = matches.last().range.last + 1
            val content = trimmed.substring(contentStart).trim()
            if (content.isEmpty()) return@forEach

            matches.forEach { match ->
                val timeMs = parseTimeToMs(
                    match.groupValues[1],
                    match.groupValues[2],
                    match.groupValues[3]
                )
                entries.add(RawEntry(timeMs, content))
            }
        }

        val sorted = entries.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return emptyList()

        // Gabungkan baris yang memiliki timestamp sama sebagai terjemahan
        val merged = mutableListOf<Pair<RawEntry, String?>>()
        for (entry in sorted) {
            val last = merged.lastOrNull()
            if (last != null && last.first.timeMs == entry.timeMs) {
                val cleanTrans = wordTimestampRegex.replace(entry.content, "").trim()
                merged[merged.lastIndex] = last.first to cleanTrans
            } else {
                merged.add(entry to null)
            }
        }

        return merged.mapIndexed { index, (entry, translation) ->
            val nextTimeMs = merged.getOrNull(index + 1)?.first?.timeMs
                ?: (entry.timeMs + 5_000L).coerceAtMost(fallbackDurationMs)
            val lineEndMs = nextTimeMs.coerceAtLeast(entry.timeMs + 300L)

            val tokens = parseWords(entry.content, entry.timeMs, lineEndMs)
            val plainText = wordTimestampRegex.replace(entry.content, "").trim()

            EnhancedLyricLine(
                timeMs = entry.timeMs,
                endTimeMs = lineEndMs,
                text = plainText,
                words = tokens,
                translation = translation
            )
        }
    }

    private fun parseWords(
        content: String,
        lineStartMs: Long,
        lineEndMs: Long
    ): List<WordToken> {
        val wordMatches = wordTimestampRegex.findAll(content).toList()

        // Jika tidak ada tag <mm:ss.xx>, bagi rata durasi per kata
        if (wordMatches.isEmpty()) {
            val rawWords = content.split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (rawWords.isEmpty()) return emptyList()
            val totalChars = rawWords.sumOf { it.length }.coerceAtLeast(1)
            val lineDuration = (lineEndMs - lineStartMs).coerceAtLeast(300L)

            var cursorMs = lineStartMs
            return rawWords.mapIndexed { idx, word ->
                val share = (lineDuration * word.length) / totalChars
                val endMs = if (idx == rawWords.lastIndex) {
                    lineEndMs
                } else {
                    (cursorMs + share).coerceAtMost(lineEndMs)
                }
                val token = WordToken(text = word, startTimeMs = cursorMs, endTimeMs = endMs)
                cursorMs = endMs
                token
            }
        }

        val tokens = mutableListOf<WordToken>()
        for (i in wordMatches.indices) {
            val currentMatch = wordMatches[i]
            val startMs = parseTimeToMs(
                currentMatch.groupValues[1],
                currentMatch.groupValues[2],
                currentMatch.groupValues[3]
            )
            val textStart = currentMatch.range.last + 1
            val textEnd = wordMatches.getOrNull(i + 1)?.range?.first ?: content.length
            val wordText = content.substring(textStart, textEnd).trim()

            if (wordText.isNotEmpty()) {
                val endMs = wordMatches.getOrNull(i + 1)?.let { next ->
                    parseTimeToMs(next.groupValues[1], next.groupValues[2], next.groupValues[3])
                } ?: lineEndMs

                tokens.add(
                    WordToken(
                        text = wordText,
                        startTimeMs = startMs,
                        endTimeMs = endMs.coerceAtLeast(startMs + 80L)
                    )
                )
            }
        }
        return tokens
    }

    /**
     * Helper untuk mengubah list lirik baris lama (timeMs, text) menjadi EnhancedLyricLine
     * agar kompatibel dengan MusicPlayerController yang sudah ada.
     */
    fun fromPlainLines(
        lines: List<Pair<Long, String>>,
        totalDurationMs: Long
    ): List<EnhancedLyricLine> {
        if (lines.isEmpty()) return emptyList()
        return lines.mapIndexed { index, (timeMs, text) ->
            val nextTimeMs = lines.getOrNull(index + 1)?.first
                ?: (timeMs + 4_500L).coerceAtMost(totalDurationMs.coerceAtLeast(timeMs + 1_000L))
            val lineEndMs = nextTimeMs.coerceAtLeast(timeMs + 300L)
            EnhancedLyricLine(
                timeMs = timeMs,
                endTimeMs = lineEndMs,
                text = text,
                words = parseWords(text, timeMs, lineEndMs)
            )
        }
    }

    private fun parseTimeToMs(minStr: String, secStr: String, fracStr: String): Long {
        val minutes = minStr.toLongOrNull() ?: 0L
        val seconds = secStr.toLongOrNull() ?: 0L
        val millis = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return (minutes * 60_000L) + (seconds * 1_000L) + millis
    }
}
```
