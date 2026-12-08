package com.vanilegal.app.core

/** Pure text-splicing logic shared by the accessibility service and unit tests. */
object TextInjectionPlanner {

    data class Plan(
        val before: String,
        val inserted: String,
        val after: String,
        val replacement: String,
        val selectionStart: Int,
        val selectionEnd: Int,
    ) {
        val insertionEnd: Int get() = selectionStart + inserted.length
    }

    fun plan(
        original: String,
        selectionStart: Int,
        selectionEnd: Int,
        insertion: String,
    ): Plan {
        val safeStart = selectionStart.coerceIn(0, original.length)
        val safeEnd = selectionEnd.coerceIn(0, original.length)
        val start = minOf(safeStart, safeEnd)
        val end = maxOf(safeStart, safeEnd)
        val before = original.substring(0, start)
        val after = original.substring(end)
        return Plan(
            before = before,
            inserted = insertion,
            after = after,
            replacement = before + insertion + after,
            selectionStart = start,
            selectionEnd = end,
        )
    }

    /**
     * Undo is intentionally conservative: only the exact latest direct insertion can be
     * reversed. If the target document changed, the caller must not overwrite user edits.
     */
    fun undoReplacement(current: String, expectedAfterInsertion: String, before: String): String? =
        if (current == expectedAfterInsertion) before else null
}
