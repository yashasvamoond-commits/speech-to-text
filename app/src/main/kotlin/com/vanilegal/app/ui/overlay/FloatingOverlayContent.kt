package com.vanilegal.app.ui.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.vanilegal.app.R
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.service.OverlayPhase
import com.vanilegal.app.service.OverlayUiState
import com.vanilegal.app.ui.components.displayLabel
import com.vanilegal.app.ui.components.shortLabel
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun FloatingOverlayContent(
    state: OverlayUiState,
    settings: AppSettings,
    amplitude: Float,
    onToggleRecording: () -> Unit,
    onModeSelected: (DictationMode) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragStateChanged: (Boolean) -> Unit,
    onDragFinished: () -> Unit,
    onInsert: (String) -> Unit,
    onUndo: () -> Unit,
    onPastePending: () -> Unit,
    onDismissStatus: () -> Unit,
    onStop: () -> Unit,
) {
    var modeMenuExpanded by remember { mutableStateOf(false) }
    val recording = state.phase == OverlayPhase.RECORDING
    val processing = state.phase == OverlayPhase.STARTING || state.phase == OverlayPhase.PROCESSING
    val assistantDescription = stringResource(R.string.overlay_content_description)

    Surface(
        modifier = Modifier
            .widthIn(max = 376.dp)
            .border(
                width = if (state.dragging) 2.dp else 1.dp,
                color = if (state.dragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                },
                shape = RoundedCornerShape(26.dp),
            )
            .semantics { contentDescription = assistantDescription },
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 3.dp,
        shadowElevation = 12.dp,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DragHandle(
                    onDrag = onDrag,
                    onDragStateChanged = onDragStateChanged,
                    onDragFinished = onDragFinished,
                )
                MicToggle(
                    recording = recording,
                    processing = processing,
                    onClick = onToggleRecording,
                )
                if (recording) {
                    Waveform(
                        amplitude = amplitude,
                        active = true,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .width(42.dp)
                            .height(28.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box {
                    AssistChip(
                        onClick = { modeMenuExpanded = true },
                        enabled = !processing,
                        label = { Text(settings.mode.shortLabel(), maxLines = 1) },
                        leadingIcon = {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.height(44.dp),
                    )
                    // A focusable popup would dismiss the cursor in WPS/Word. Keep it non-focusable.
                    DropdownMenu(
                        expanded = modeMenuExpanded,
                        onDismissRequest = { modeMenuExpanded = false },
                        properties = PopupProperties(focusable = false),
                    ) {
                        DictationMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.displayLabel()) },
                                trailingIcon = {
                                    if (mode == settings.mode) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    onModeSelected(mode)
                                    modeMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onExpandedChange(!state.expanded) },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        if (state.expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(
                            if (state.expanded) R.string.overlay_collapse else R.string.overlay_expand,
                        ),
                    )
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.overlay_stop),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AnimatedVisibility(visible = state.expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                ) {
                    StatusRow(state = state, amplitude = amplitude, onDismiss = onDismissStatus)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickAction(label = "।", description = stringResource(R.string.insert_danda)) {
                            onInsert("।")
                        }
                        QuickAction(label = ",", description = stringResource(R.string.insert_comma)) {
                            onInsert(",")
                        }
                        QuickAction(label = "—", description = stringResource(R.string.insert_em_dash)) {
                            onInsert("—")
                        }
                        QuickAction(
                            label = stringResource(R.string.new_para_short),
                            description = stringResource(R.string.insert_new_paragraph),
                        ) {
                            onInsert("\n")
                        }
                        TextButton(
                            onClick = onUndo,
                            enabled = !processing,
                            modifier = Modifier
                                .height(44.dp)
                                .penHoverIndicator(RoundedCornerShape(22.dp)),
                        ) {
                            Text(stringResource(R.string.undo_last_short), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    if (state.pendingPaste != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onPastePending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                            ),
                        ) {
                            Text(stringResource(R.string.paste_now), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DragHandle(
    onDrag: (Float, Float) -> Unit,
    onDragStateChanged: (Boolean) -> Unit,
    onDragFinished: () -> Unit,
) {
    val dragDescription = stringResource(R.string.overlay_drag)
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .penHoverIndicator(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStateChanged(true) },
                    onDragEnd = {
                        onDragStateChanged(false)
                        onDragFinished()
                    },
                    onDragCancel = {
                        onDragStateChanged(false)
                        onDragFinished()
                    },
                    onDrag = { _, dragAmount -> onDrag(dragAmount.x, dragAmount.y) },
                )
            }
            .semantics { contentDescription = dragDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.Menu,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun MicToggle(
    recording: Boolean,
    processing: Boolean,
    onClick: () -> Unit,
) {
    val container = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val content = if (recording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
    val description = stringResource(
        when {
            processing -> R.string.mic_processing
            recording -> R.string.mic_recording
            else -> R.string.mic_idle
        },
    )
    FilledIconButton(
        onClick = onClick,
        enabled = !processing,
        modifier = Modifier
            .size(52.dp)
            .penHoverIndicator(CircleShape)
            .semantics { contentDescription = description },
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        when {
            processing -> CircularProgressIndicator(
                modifier = Modifier.size(23.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            recording -> Box(
                Modifier.size(16.dp).background(content, RoundedCornerShape(3.dp)),
            )
            else -> Icon(
                Icons.Default.Mic,
                contentDescription = null,
                modifier = Modifier.size(25.dp),
            )
        }
    }
}

@Composable
private fun StatusRow(
    state: OverlayUiState,
    amplitude: Float,
    onDismiss: () -> Unit,
) {
    val phaseText = when (state.phase) {
        OverlayPhase.IDLE -> stringResource(R.string.status_idle)
        OverlayPhase.STARTING -> stringResource(R.string.status_starting)
        OverlayPhase.RECORDING -> stringResource(R.string.status_recording)
        OverlayPhase.PROCESSING -> stringResource(R.string.status_processing)
    }
    val displayText = state.statusText ?: phaseText
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Waveform(
            amplitude = amplitude,
            active = state.phase == OverlayPhase.RECORDING,
            modifier = Modifier.width(54.dp).height(28.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = displayText,
            style = MaterialTheme.typography.bodySmall,
            color = if (state.isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (state.statusText != null) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.dismiss),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickAction(
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .height(44.dp)
            .penHoverIndicator(RoundedCornerShape(22.dp))
            .semantics { contentDescription = description },
    ) {
        Text(label, fontSize = if (label.length <= 2) 19.sp else 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Waveform(
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveformPulse",
    )
    val color = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val bars = 9
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(1f)
        repeat(bars) { index ->
            val centerDistance = abs(index - (bars - 1) / 2f) / ((bars - 1) / 2f)
            val oscillation = if (active) {
                0.45f + 0.55f * abs(sin(pulse + index * 0.72f))
            } else {
                0.25f
            }
            val energy = if (active) amplitude.coerceIn(0f, 1f) else 0.08f
            val barHeight = (size.height * (0.16f + energy * oscillation * (1f - centerDistance * 0.45f)))
                .coerceIn(3.dp.toPx(), size.height)
            val left = index * (barWidth + gap)
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = color.copy(alpha = if (active) 0.95f else 0.45f),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/** Adds a subtle hover tint when a stylus hovers, without taking focus from the target app. */
private fun Modifier.penHoverIndicator(shape: Shape): Modifier = composed {
    var hovered by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val stylusHover = event.changes.any {
                        it.type == PointerType.Stylus && !it.pressed
                    }
                    if (stylusHover != hovered) hovered = stylusHover
                }
            }
        }
        .background(if (hovered) tint else Color.Transparent, shape)
}
