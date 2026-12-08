package com.vanilegal.app.service

enum class OverlayPhase {
    IDLE,
    STARTING,
    RECORDING,
    PROCESSING,
}

data class OverlayUiState(
    val phase: OverlayPhase = OverlayPhase.IDLE,
    val expanded: Boolean = false,
    val dragging: Boolean = false,
    val statusText: String? = null,
    val isError: Boolean = false,
    val pendingPaste: String? = null,
)
