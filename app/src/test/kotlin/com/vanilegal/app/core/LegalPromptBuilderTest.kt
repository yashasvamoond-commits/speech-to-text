package com.vanilegal.app.core

import com.vanilegal.app.data.model.DictationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalPromptBuilderTest {

    @Test
    fun `court prompt contains supplied headers and authentic vocabulary`() {
        val prompt = LegalPromptBuilder.systemPrompt(DictationMode.COURT_HINDI, "हनुमानगढ़\nComp 204/2025")

        assertTrue(prompt.contains("न्यायालय न्यायिक मजिस्ट्रेट, भादरा"))
        assertTrue(prompt.contains("जवाब दरख्वास्त अस्थाई निषेधाज्ञा अंतर्गत आदेश 39 नियम 1 व 2 सीपीसी"))
        assertTrue(prompt.contains("बिनाए मुखासमत"))
        assertTrue(prompt.contains("मय विशेष हर्जाने"))
        assertTrue(prompt.contains("Comp 204/2025"))
        assertTrue(prompt.contains("NEVER add facts"))
        assertTrue(prompt.contains("Return only the final dictated text"))
    }

    @Test
    fun `general mode does not force legal register`() {
        val prompt = LegalPromptBuilder.systemPrompt(DictationMode.GENERAL_HINDI, "")
        assertTrue(prompt.contains("MODE: General Hindi"))
        assertTrue(prompt.contains("do not force legal register"))
        assertFalse(prompt.contains("APPROVED AUTHENTIC VOCABULARY"))
        assertFalse(prompt.contains("बिनाए मुखासमत"))
    }

    @Test
    fun `english mode preserves language mix`() {
        val prompt = LegalPromptBuilder.systemPrompt(DictationMode.ENGLISH_HINGLISH, "")
        assertTrue(prompt.contains("MODE: English/Hinglish"))
        assertTrue(prompt.contains("do not translate to Hindi"))
    }

    @Test
    fun `whisper hint is bounded and includes custom anchors`() {
        val custom = (1..500).joinToString("\n") { "कस्टम शब्द $it" }
        val hint = LegalPromptBuilder.whisperPrompt(DictationMode.COURT_HINDI, custom)

        assertTrue(hint.length <= 1_400)
        assertTrue(hint.contains("Devanagari Hindi"))
        assertFalse(hint.contains("\n"))
    }

    @Test
    fun `dictionary normalization removes blanks and duplicates`() {
        val normalized = LegalLexicon.normalizeDictionary(" भादरा \n\nभादरा\nहनुमानगढ़")
        assertEquals("भादरा\nहनुमानगढ़", normalized)
        assertTrue(LegalLexicon.isDictionaryValid(normalized))
        assertFalse(LegalLexicon.isDictionaryValid("x".repeat(121)))
    }
}
