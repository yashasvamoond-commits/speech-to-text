package com.vanilegal.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextInjectionPlannerTest {

    @Test
    fun `inserts at cursor without dropping surrounding text`() {
        val plan = TextInjectionPlanner.plan("न्यायालय भादरा", 8, 8, " माननीय")

        assertEquals("न्यायालय माननीय भादरा", plan.replacement)
        assertEquals("न्यायालय", plan.before)
        assertEquals(" भादरा", plan.after)
        assertEquals(plan.replacement.length, plan.insertionEnd)
    }

    @Test
    fun `replaces only the selected range`() {
        val plan = TextInjectionPlanner.plan("Comp 204/2024", 5, 14, "204/2025")

        assertEquals("Comp 204/2025", plan.replacement)
        assertEquals("204/2025", plan.inserted)
    }

    @Test
    fun `normalizes reversed and invalid selections`() {
        val plan = TextInjectionPlanner.plan("abc", 3, 1, "X")
        assertEquals("aXbc", plan.replacement)

        val clamped = TextInjectionPlanner.plan("abc", -10, 99, "!")
        assertEquals("abc!", clamped.replacement)
    }

    @Test
    fun `undo refuses to overwrite edits made after insertion`() {
        val before = "यह कि "
        val expected = before + "मिकर मनके" + " होता है।"
        assertEquals(before, TextInjectionPlanner.undoReplacement(expected, expected, before))
        assertNull(TextInjectionPlanner.undoReplacement("$expected नया पाठ", expected, before))
    }
}
