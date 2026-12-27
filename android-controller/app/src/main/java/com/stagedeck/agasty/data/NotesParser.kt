package com.stagedeck.agasty.data

import android.content.Context
import android.net.Uri
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader

object NotesParser {
    private val slideHeaderRegex = Regex(
        """^\s{0,3}#{0,3}\s*[*_]{0,2}slide\s+(\d+)\s*[*_]{0,2}\s*:?[*_]{0,2}(.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val dividerRegex = Regex("""^\s*---+\s*$""")

    /**
     * Parses a plain text or markdown file into a 1-indexed map of slide notes.
     * Supports either `Slide X:` headings or `---` section dividers.
     */
    fun parse(rawText: String, maxSlides: Int? = null): Map<Int, String> {
        val normalized = rawText.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyMap()

        val lines = normalized.lines()
        val hasSlideHeaders = lines.any { slideHeaderRegex.matches(it) }

        val parsed = if (hasSlideHeaders) {
            parseBySlideHeaders(lines)
        } else if (lines.any { dividerRegex.matches(it) }) {
            parseByDividers(lines)
        } else {
            mapOf(1 to normalized)
        }

        return if (maxSlides != null && maxSlides > 0) {
            parsed.filterKeys { it in 1..maxSlides }
        } else {
            parsed
        }
    }

    private fun parseBySlideHeaders(lines: List<String>): Map<Int, String> {
        val result = linkedMapOf<Int, StringBuilder>()
        var currentSlide: Int? = null

        for (line in lines) {
            val match = slideHeaderRegex.matchEntire(line)
            if (match != null) {
                val slideNumber = match.groupValues[1].toIntOrNull()
                if (slideNumber != null && slideNumber >= 1) {
                    currentSlide = slideNumber
                    val builder = result.getOrPut(slideNumber) { StringBuilder() }
                    val inlineText = match.groupValues[2].trim()
                    if (inlineText.isNotEmpty()) {
                        if (builder.isNotEmpty()) builder.appendLine()
                        builder.append(inlineText)
                    }
                    continue
                }
            }

            if (currentSlide != null) {
                val builder = result.getOrPut(currentSlide) { StringBuilder() }
                if (builder.isNotEmpty()) builder.appendLine()
                builder.append(line)
            }
        }

        return result
            .mapValues { (_, sb) -> sb.toString().trim() }
            .filterValues { it.isNotEmpty() }
    }

    private fun parseByDividers(lines: List<String>): Map<Int, String> {
        val result = linkedMapOf<Int, String>()
        var slideIndex = 1
        val current = StringBuilder()

        for (line in lines) {
            if (dividerRegex.matches(line)) {
                val text = current.toString().trim()
                if (text.isNotEmpty()) {
                    result[slideIndex] = text
                }
                current.clear()
                slideIndex++
            } else {
                if (current.isNotEmpty()) current.appendLine()
                current.append(line)
            }
        }

        val trailing = current.toString().trim()
        if (trailing.isNotEmpty()) {
            result[slideIndex] = trailing
        }

        return result
    }

    fun readNotesFromUri(context: Context, uri: Uri, maxSlides: Int? = null): Map<Int, String> {
        val content = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream)).readText()
        }.orEmpty()
        return parse(content, maxSlides)
    }
}

/**
 * Keeps presenter notes 100% local on the Android device; never uploaded or broadcast.
 */
class LocalNotesStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun saveNotes(notes: Map<Int, String>) {
        val stringKeyed = notes.mapKeys { it.key.toString() }
        prefs.edit().putString(KEY_NOTES, json.encodeToString(stringKeyed)).apply()
    }

    fun loadNotes(): Map<Int, String> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyMap()
        return try {
            val decoded = json.decodeFromString<Map<String, String>>(raw)
            decoded.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "stagedeck_local_notes"
        const val KEY_NOTES = "notes_json"
    }
}

object ScriptPromptTemplate {
    fun buildLlmPrompt(slideCount: Int?, targetDurationMinutes: Int?): String {
        val slideLine = if (slideCount != null && slideCount > 0) {
            "- Total slides: $slideCount slides (write notes for Slide 1 through Slide $slideCount in exact order)"
        } else {
            "- Total slides: Match every slide in the attached presentation in exact order"
        }

        val pacingLine = if (targetDurationMinutes != null && targetDurationMinutes > 0) {
            val approxPerSlideSec = if (slideCount != null && slideCount > 0) {
                ((targetDurationMinutes * 60) / slideCount).coerceAtLeast(10)
            } else {
                null
            }
            val avgNote = if (approxPerSlideSec != null) " (~${approxPerSlideSec}s per slide average)" else ""
            "- Target speaking time: $targetDurationMinutes minutes total$avgNote (~130-145 words per minute spoken pace)"
        } else {
            "- Target speaking time: Keep each slide concise and natural for live stage pacing"
        }

        return """
            You are an expert presentation coach. I am attaching my presentation slides (PPT/PDF).
            Generate an optimized presenter script ready for Presentation Deck (a mobile stage remote with full-screen notes and earphone Text-to-Speech cues).

            Deck details:
            $slideLine
            $pacingLine

            STRICT OUTPUT RULES (required for automatic Presentation Deck slide import):
            1. Output ONLY plain text, starting each slide with `Slide X:` on its own line (for example: `Slide 1:`, `Slide 2:`, `Slide 3:`).
            2. Do NOT include intro text, closing chatter, markdown formatting (`**`, `*`, `#`), bullet symbols, tables, URLs, hashtags, or emojis — they read poorly through Text-to-Speech earphones.
            3. Write in natural, conversational spoken English using short, clear sentences with commas and periods for breathing pauses.
            4. Focus on key takeaways, insights, and smooth 1-sentence transitions to the next slide rather than reading slide text word-for-word.
            5. Balance length across the deck: keep title/divider slides to 1-2 punchy sentences and give data/architecture slides richer explanation.
        """.trimIndent()
    }
}
