package com.vanilegal.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.vanilegal.app.core.TextInjectionPlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface InjectionOutcome {
    data object Inserted : InjectionOutcome
    data object Pasted : InjectionOutcome
    data object ClipboardReady : InjectionOutcome
    data object PasteBlocked : InjectionOutcome
    data object ServiceDisabled : InjectionOutcome
    data object Undone : InjectionOutcome
    data object UndoUnavailable : InjectionOutcome
    data class Failed(val message: String) : InjectionOutcome
}

/**
 * System-wide cursor-aware text injection.
 *
 * Fast path: splice focused EditText/WebView text and restore the selection with
 * ACTION_SET_TEXT. Fallback: clipboard plus global/node paste for custom document canvases
 * such as WPS Office and Microsoft Word. No key injection or INJECT_EVENTS permission is used.
 */
class LegalDictationAccessibilityService : AccessibilityService() {

    private var trackedTarget: TrackedTarget? = null
    private var lastInjection: LastInjection? = null
    private var trackedPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            flags = flags or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (trackedPackage != null && trackedPackage != event.packageName) {
                lastInjection = null
            }
            trackedPackage = event.packageName?.toString()
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            val source = event.source
            if (source != null) {
                updateTrackedTarget(
                    node = source,
                    selectionStart = event.fromIndex.takeIf { it >= 0 },
                    selectionEnd = event.toIndex.takeIf { it >= 0 },
                )
            }
        } else if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            event.source?.let { updateTrackedTarget(it) }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        _connected.value = false
        _pendingPaste.value = null
        super.onDestroy()
    }

    fun insertText(text: String, autoPasteFallback: Boolean): InjectionOutcome {
        if (text.isEmpty()) return InjectionOutcome.Inserted
        val node = findEditableNode()
        if (node != null) {
            val inserted = try {
                performSetText(node, text)
            } finally {
                recycle(node)
            }
            if (inserted) {
                _pendingPaste.value = null
                return InjectionOutcome.Inserted
            }
        }
        return clipboardFallback(text, autoPasteFallback)
    }

    fun pastePending(autoPasteFallback: Boolean): InjectionOutcome {
        val text = _pendingPaste.value ?: return InjectionOutcome.PasteBlocked
        return clipboardFallback(text, autoPasteFallback, alreadyPending = true)
    }

    fun undoLast(): InjectionOutcome {
        val injection = lastInjection ?: return InjectionOutcome.UndoUnavailable
        val node = findEditableNode() ?: return InjectionOutcome.UndoUnavailable
        return try {
            node.refresh()
            val targetKey = nodeTargetKey(node)
            val current = node.text?.toString().orEmpty()
            if (node.packageName?.toString() != injection.packageName ||
                targetKey != injection.targetKey ||
                current != injection.expectedAfterInsertion
            ) {
                return InjectionOutcome.UndoUnavailable
            }

            val restored = TextInjectionPlanner.undoReplacement(
                current = current,
                expectedAfterInsertion = injection.expectedAfterInsertion,
                before = injection.before,
            ) ?: return InjectionOutcome.UndoUnavailable

            val arguments = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, restored)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START, injection.originalSelection)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END, injection.originalSelection)
            }
            val success = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
            if (success) {
                lastInjection = null
                InjectionOutcome.Undone
            } else {
                InjectionOutcome.UndoUnavailable
            }
        } finally {
            recycle(node)
        }
    }

    private fun performSetText(node: AccessibilityNodeInfo, insertion: String): Boolean {
        node.refresh()
        val original = node.text?.toString().orEmpty()
        val targetKey = nodeTargetKey(node)
        val tracked = trackedTarget?.takeIf { it.targetKey == targetKey }

        val reportedStart = node.textSelectionStart
        val reportedEnd = node.textSelectionEnd
        val hasValidSelection = reportedStart in 0..original.length &&
            reportedEnd in 0..original.length
        val selectionStart = when {
            hasValidSelection -> reportedStart
            tracked != null -> tracked.selectionStart
            original.isEmpty() -> 0
            else -> return false
        }
        val selectionEnd = when {
            hasValidSelection -> reportedEnd
            tracked != null -> tracked.selectionEnd
            original.isEmpty() -> 0
            else -> return false
        }

        val plan = TextInjectionPlanner.plan(
            original = original,
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            insertion = insertion,
        )
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, plan.replacement)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START, plan.insertionEnd)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END, plan.insertionEnd)
        }
        val success = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        if (!success) return false

        val selectionArguments = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START, plan.insertionEnd)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END, plan.insertionEnd)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selectionArguments)
        lastInjection = LastInjection(
            packageName = node.packageName?.toString(),
            targetKey = targetKey,
            before = original,
            expectedAfterInsertion = plan.replacement,
            originalSelection = plan.selectionStart,
        )
        return true
    }

    private fun clipboardFallback(
        text: String,
        autoPasteFallback: Boolean,
        alreadyPending: Boolean = false,
    ): InjectionOutcome {
        lastInjection = null
        _pendingPaste.value = text
        if (!copyToClipboard(text)) {
            return InjectionOutcome.Failed("Clipboard is unavailable. Enable VaniLegal and try again.")
        }
        if (!autoPasteFallback) return InjectionOutcome.ClipboardReady

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            performGlobalAction(GLOBAL_ACTION_PASTE)
        ) {
            _pendingPaste.value = null
            return InjectionOutcome.Pasted
        }

        val node = findEditableNode()
        if (node != null) {
            try {
                if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                    _pendingPaste.value = null
                    return InjectionOutcome.Pasted
                }
            } finally {
                recycle(node)
            }
        }

        // If the clipboard changed while the overlay was visible, make one final attempt.
        if (!alreadyPending && copyToClipboard(text) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            performGlobalAction(GLOBAL_ACTION_PASTE)
        ) {
            _pendingPaste.value = null
            return InjectionOutcome.Pasted
        }
        return InjectionOutcome.PasteBlocked
    }

    private fun copyToClipboard(text: String): Boolean = runCatching {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("VaniLegal dictation", text))
        true
    }.getOrDefault(false)

    private fun findEditableNode(): AccessibilityNodeInfo? {
        val focus = runCatching { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (focus != null) {
            if (isEditableCandidate(focus)) return focus
            recycle(focus)
        }

        val root = rootInActiveWindow ?: return null
        val trackedId = trackedTarget?.viewIdResourceName
        if (!trackedId.isNullOrBlank()) {
            runCatching { root.findAccessibilityNodeInfosByViewId(trackedId) }
                .getOrNull()
                ?.firstOrNull { isEditableCandidate(it) }
                ?.let { recycle(root); return it }
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODE_VISITS) {
            val node = queue.removeFirst()
            visited += 1
            if (isEditableCandidate(node) && node.isVisibleToUser) {
                queue.forEach(::recycle)
                return node
            }
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChildAt(index) }.getOrNull()
                if (child != null) queue.add(child)
            }
            recycle(node)
        }
        queue.forEach(::recycle)
        return null
    }

    private fun isEditableCandidate(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        if (node.className?.toString()?.contains("EditText", ignoreCase = true) == true) return true
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    private fun updateTrackedTarget(
        node: AccessibilityNodeInfo,
        selectionStart: Int? = null,
        selectionEnd: Int? = null,
    ) {
        if (!isEditableCandidate(node)) return
        val targetKey = nodeTargetKey(node)
        val old = trackedTarget?.takeIf { it.targetKey == targetKey }
        trackedTarget = TrackedTarget(
            targetKey = targetKey,
            viewIdResourceName = node.viewIdResourceName,
            selectionStart = selectionStart ?: old?.selectionStart
                ?: node.textSelectionStart.takeIf { it >= 0 } ?: 0,
            selectionEnd = selectionEnd ?: old?.selectionEnd
                ?: node.textSelectionEnd.takeIf { it >= 0 } ?: 0,
        )
    }

    private fun nodeTargetKey(node: AccessibilityNodeInfo): String =
        node.viewIdResourceName ?: "${node.className}:${node.windowId}"

    private fun recycle(node: AccessibilityNodeInfo) {
        runCatching { node.recycle() }
    }

    private data class TrackedTarget(
        val targetKey: String,
        val viewIdResourceName: String?,
        val selectionStart: Int,
        val selectionEnd: Int,
    )

    private data class LastInjection(
        val packageName: String?,
        val targetKey: String,
        val before: String,
        val expectedAfterInsertion: String,
        val originalSelection: Int,
    )

    companion object {
        private const val MAX_NODE_VISITS = 400

        @Volatile
        private var instance: LegalDictationAccessibilityService? = null

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        private val _pendingPaste = MutableStateFlow<String?>(null)
        val pendingPaste: StateFlow<String?> = _pendingPaste.asStateFlow()

        fun insert(text: String, autoPasteFallback: Boolean): InjectionOutcome =
            instance?.insertText(text, autoPasteFallback) ?: InjectionOutcome.ServiceDisabled

        fun pastePending(autoPasteFallback: Boolean): InjectionOutcome =
            instance?.pastePending(autoPasteFallback) ?: InjectionOutcome.ServiceDisabled

        fun undoLast(): InjectionOutcome = instance?.undoLast() ?: InjectionOutcome.UndoUnavailable
    }
}
