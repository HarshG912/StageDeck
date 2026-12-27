package com.stagedeck.controller.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesParserTest {
    @Test
    fun `parses notes split by triple dash dividers`() {
        val raw = """
            Opening hook and agenda.
            ---
            Explain the architecture diagram.
            Keep it under 90 seconds.
            ---
            Wrap up and Q&A.
        """.trimIndent()

        val parsed = NotesParser.parse(raw, maxSlides = 5)
        assertEquals(3, parsed.size)
        assertEquals("Opening hook and agenda.", parsed[1])
        assertEquals("Explain the architecture diagram.\nKeep it under 90 seconds.", parsed[2])
        assertEquals("Wrap up and Q&A.", parsed[3])
    }

    @Test
    fun `parses notes split by Slide X headers`() {
        val raw = """
            # Slide 1: Intro
            Welcome everyone.

            Slide 3: Demo Time
            Switch to phone remote.
        """.trimIndent()

        val parsed = NotesParser.parse(raw, maxSlides = 4)
        assertEquals(2, parsed.size)
        assertEquals("Intro\nWelcome everyone.", parsed[1])
        assertEquals("Demo Time\nSwitch to phone remote.", parsed[3])
    }

    @Test
    fun `assigns plain text without markers to slide 1`() {
        val parsed = NotesParser.parse("Remember to speak slowly.", maxSlides = 10)
        assertEquals(mapOf(1 to "Remember to speak slowly."), parsed)
    }

    @Test
    fun `parses bold markdown Slide X headers and builds prompt with slide count`() {
        val raw = """
            **Slide 1:** Hook the audience.
            **Slide 2:** Show the live demo.
        """.trimIndent()
        val parsed = NotesParser.parse(raw, maxSlides = 2)
        assertEquals(2, parsed.size)
        assertEquals("Hook the audience.", parsed[1])
        assertEquals("Show the live demo.", parsed[2])

        val prompt = ScriptPromptTemplate.buildLlmPrompt(slideCount = 12, targetDurationMinutes = 10)
        assert(prompt.contains("12 slides"))
        assert(prompt.contains("10 minutes"))
        assert(prompt.contains("Slide X:"))
    }
}
