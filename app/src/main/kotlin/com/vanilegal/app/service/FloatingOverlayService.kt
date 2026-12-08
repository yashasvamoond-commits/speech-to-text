package com.vanilegal.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewTreeLifecycleOwner
import androidx.lifecycle.ViewTreeViewModelStoreOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.ViewTreeSavedStateRegistryOwner
import com.vanilegal.app.MainActivity
import com.vanilegal.app.R
import com.vanilegal.app.VaniLegalApplication
import com.vanilegal.app.audio.AudioRecorderManager
import com.vanilegal.app.audio.AudioRecordingException
import com.vanilegal.app.audio.RecorderEvent
import com.vanilegal.app.audio.RecordingStopReason
import com.vanilegal.app.data.TranscriptionException
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.ui.overlay.FloatingOverlayContent
import com.vanilegal.app.ui.theme.VaniLegalTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Lifecycle-aware foreground service that hosts a ComposeView in a non-focusable overlay.
 * FLAG_NOT_FOCUSABLE is essential: microphone taps must not dismiss the target app's cursor.
 */
class FloatingOverlayService : LifecycleService(), ViewModelStoreOwner, SavedStateRegistryOwner {

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    private lateinit var serviceScope: CoroutineScope
    private lateinit var windowManager: WindowManager
    private lateinit var recorder: AudioRecorderManager
    private lateinit var layoutParams: WindowManager.LayoutParams

    private var overlayView: ComposeView? = null
    private var processingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val app: VaniLegalApplication
        get() = application as VaniLegalApplication

    private val currentSettings: AppSettings
        get() = app.container.settingsRepository.settings.value

    private val _uiState = MutableStateFlow(OverlayUiState())
    val uiState: StateFlow<OverlayUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings>
        get() = app.container.settingsRepository.settings

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        recorder = AudioRecorderManager(app.container.dictationCacheDir, serviceScope)

        createNotificationChannel()
        runCatching { startForegroundNotification() }.onFailure {
            showError(it.message ?: getString(R.string.service_start_failed))
            stopSelf()
            return
        }
        serviceScope.launch {
            recorder.events.collect { event ->
                when (event) {
                    is RecorderEvent.Completed -> {
                        if (event.reason == RecordingStopReason.MAX_LENGTH) {
                            _uiState.value = _uiState.value.copy(
                                statusText = getString(R.string.recording_too_long),
                            )
                        }
                        handleRecordingFile(event.file)
                    }
                    is RecorderEvent.Failed -> showError(event.message)
                }
            }
        }

        if (Settings.canDrawOverlays(this)) {
            createOverlay()
        } else {
            showError(getString(R.string.service_needs_overlay))
            stopSelf()
            return
        }
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAssistant()
            return START_NOT_STICKY
        }
        if (overlayView == null && Settings.canDrawOverlays(this)) createOverlay()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampOverlayIntoDisplay()
    }

    override fun onDestroy() {
        processingJob?.cancel()
        recorder.release()
        releaseWakeLock()
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
            ViewTreeLifecycleOwner.set(view, null)
            ViewTreeSavedStateRegistryOwner.set(view, null)
            ViewTreeViewModelStoreOwner.set(view, null)
            view.dispose()
        }
        overlayView = null
        serviceScope.cancel()
        viewModelStore.clear()
        _running.value = false
        super.onDestroy()
    }

    fun toggleRecording() {
        when (_uiState.value.phase) {
            OverlayPhase.STARTING, OverlayPhase.PROCESSING -> Unit
            OverlayPhase.RECORDING -> stopRecordingManually()
            OverlayPhase.IDLE -> startRecording()
        }
    }

    private fun startRecording() {
        val settingsSnapshot = currentSettings
        if (!Settings.canDrawOverlays(this)) {
            showError(getString(R.string.service_needs_overlay))
            return
        }
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            showError(getString(R.string.service_needs_microphone))
            return
        }
        if (!settingsSnapshot.hasSttKey()) {
            showError(getString(R.string.service_needs_keys))
            return
        }

        _uiState.value = _uiState.value.copy(
            phase = OverlayPhase.STARTING,
            statusText = null,
            isError = false,
            pendingPaste = null,
        )
        serviceScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    recorder.start(
                        sensitivity = settingsSnapshot.sensitivity,
                        autoStopEnabled = settingsSnapshot.autoStopEnabled,
                        silenceDurationMs = settingsSnapshot.silenceDurationMs,
                    )
                }
                acquireWakeLock()
                _uiState.value = _uiState.value.copy(phase = OverlayPhase.RECORDING)
            } catch (error: Exception) {
                showError(error.message ?: getString(R.string.recording_error, error.message.orEmpty()))
            }
        }
    }

    private fun stopRecordingManually() {
        if (_uiState.value.phase != OverlayPhase.RECORDING) return
        _uiState.value = _uiState.value.copy(phase = OverlayPhase.PROCESSING)
        serviceScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { recorder.stop() }
                if (file != null) handleRecordingFile(file)
            } catch (error: Exception) {
                showError(error.message ?: getString(R.string.recording_error, error.message.orEmpty()))
            }
        }
    }

    private fun handleRecordingFile(file: java.io.File) {
        processingJob?.cancel()
        _uiState.value = _uiState.value.copy(
            phase = OverlayPhase.PROCESSING,
            statusText = null,
            isError = false,
        )
        processingJob = serviceScope.launch {
            try {
                val result = app.container.transcriptionRepository.transcribe(file)
                val outcome = injectText(result.finalText)
                val status = when (outcome) {
                    InjectionOutcome.Inserted -> when (result.refinementStatus) {
                        com.vanilegal.app.data.RefinementStatus.APPLIED ->
                            getString(R.string.status_inserted)
                        com.vanilegal.app.data.RefinementStatus.FAILED ->
                            getString(R.string.status_inserted) + " · " + getString(R.string.status_refinement_failed)
                        com.vanilegal.app.data.RefinementStatus.DISABLED ->
                            getString(R.string.status_inserted) + " · " + getString(R.string.status_refinement_disabled)
                        com.vanilegal.app.data.RefinementStatus.MISSING_KEY ->
                            getString(R.string.status_inserted) + " · " + getString(R.string.status_refinement_missing_key)
                    }
                    else -> outcome.statusMessage(this@FloatingOverlayService)
                }
                _uiState.value = _uiState.value.copy(
                    phase = OverlayPhase.IDLE,
                    statusText = status,
                    isError = outcome is InjectionOutcome.Failed,
                    pendingPaste = synchronizedPendingPaste(),
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                file.delete()
                showError(
                    when (error) {
                        is TranscriptionException -> error.message.orEmpty()
                        is AudioRecordingException -> error.message.orEmpty()
                        else -> error.message ?: getString(R.string.transcription_empty)
                    },
                )
            } finally {
                releaseWakeLock()
            }
        }
    }

    fun insertQuickText(text: String) {
        if (_uiState.value.phase == OverlayPhase.PROCESSING ||
            _uiState.value.phase == OverlayPhase.STARTING
        ) return
        val outcome = injectText(text)
        _uiState.value = _uiState.value.copy(
            statusText = outcome.statusMessage(this),
            isError = outcome is InjectionOutcome.Failed,
            pendingPaste = synchronizedPendingPaste(),
        )
    }

    private fun injectText(text: String): InjectionOutcome {
        val outcome = LegalDictationAccessibilityService.insert(text, currentSettings.autoPasteFallback)
        when (outcome) {
            InjectionOutcome.Inserted, InjectionOutcome.Pasted -> {
                _uiState.value = _uiState.value.copy(pendingPaste = null)
            }
            InjectionOutcome.ServiceDisabled -> copyLocally(text)
            else -> Unit
        }
        return outcome
    }

    fun pastePending() {
        val outcome = if (LegalDictationAccessibilityService.connected.value) {
            LegalDictationAccessibilityService.pastePending(currentSettings.autoPasteFallback)
        } else {
            _uiState.value.pendingPaste?.let { copyLocally(it) }
            InjectionOutcome.ServiceDisabled
        }
        _uiState.value = _uiState.value.copy(
            statusText = outcome.statusMessage(this),
            isError = outcome == InjectionOutcome.ServiceDisabled || outcome is InjectionOutcome.Failed,
            pendingPaste = synchronizedPendingPaste(),
        )
    }

    fun undoLast() {
        val outcome = LegalDictationAccessibilityService.undoLast()
        _uiState.value = _uiState.value.copy(
            statusText = outcome.statusMessage(this),
            isError = outcome is InjectionOutcome.Failed,
        )
    }

    fun setExpanded(expanded: Boolean) {
        _uiState.value = _uiState.value.copy(expanded = expanded)
        overlayView?.post { clampOverlayIntoDisplay() }
    }

    fun setDragging(dragging: Boolean) {
        _uiState.value = _uiState.value.copy(dragging = dragging)
    }

    fun setMode(mode: DictationMode) {
        app.container.settingsRepository.update { it.copy(mode = mode) }
    }

    fun moveOverlayBy(dx: Float, dy: Float) {
        if (overlayView == null) return
        layoutParams.x += dx.roundToInt()
        layoutParams.y += dy.roundToInt()
        clampOverlayIntoDisplay()
        runCatching { windowManager.updateViewLayout(overlayView, layoutParams) }
    }

    fun finishDragging() {
        overlayView?.post {
            getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_X, layoutParams.x)
                .putInt(KEY_Y, layoutParams.y)
                .apply()
        }
    }

    fun dismissStatus() {
        _uiState.value = _uiState.value.copy(statusText = null, isError = false)
    }

    fun stopAssistant() {
        recorder.cancel()
        processingJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createOverlay() {
        if (overlayView != null) return
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val initialPosition = loadInitialPosition()
        layoutParams.x = initialPosition.first
        layoutParams.y = initialPosition.second

        val view = ComposeView(this).apply {
            ViewTreeLifecycleOwner.set(this, this@FloatingOverlayService)
            ViewTreeSavedStateRegistryOwner.set(this, this@FloatingOverlayService)
            ViewTreeViewModelStoreOwner.set(this, this@FloatingOverlayService)
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                clampOverlayIntoDisplay()
            }
            setContent {
                val state by uiState.collectAsStateWithLifecycle()
                val current by settings.collectAsStateWithLifecycle()
                val amplitude by recorder.amplitude.collectAsStateWithLifecycle()
                val accessibilityPending by LegalDictationAccessibilityService.pendingPaste
                    .collectAsStateWithLifecycle()
                VaniLegalTheme {
                    FloatingOverlayContent(
                        state = state.copy(pendingPaste = accessibilityPending ?: state.pendingPaste),
                        settings = current,
                        amplitude = amplitude,
                        onToggleRecording = ::toggleRecording,
                        onModeSelected = ::setMode,
                        onExpandedChange = ::setExpanded,
                        onDrag = ::moveOverlayBy,
                        onDragStateChanged = ::setDragging,
                        onDragFinished = ::finishDragging,
                        onInsert = ::insertQuickText,
                        onUndo = ::undoLast,
                        onPastePending = ::pastePending,
                        onDismissStatus = ::dismissStatus,
                        onStop = ::stopAssistant,
                    )
                }
            }
        }
        overlayView = view
        runCatching { windowManager.addView(view, layoutParams) }.onFailure {
            overlayView = null
            showError(it.message ?: getString(R.string.service_start_failed))
            stopSelf()
        }
    }

    private fun clampOverlayIntoDisplay() {
        val view = overlayView ?: return
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds
        } else {
            val display = windowManager.defaultDisplay
            val metrics = android.util.DisplayMetrics()
            display.getRealMetrics(metrics)
            android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
        val insetLeft: Int
        val insetTop: Int
        val insetRight: Int
        val insetBottom: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            insetLeft = insets.left
            insetTop = insets.top
            insetRight = insets.right
            insetBottom = insets.bottom
        } else {
            insetLeft = 0
            insetTop = 0
            insetRight = 0
            insetBottom = 0
        }
        val width = view.width.takeIf { it > 0 } ?: dp(320)
        val height = view.height.takeIf { it > 0 } ?: dp(96)
        val margin = dp(8)
        val minX = insetLeft + margin
        val maxX = (bounds.width() - insetRight - width - margin).coerceAtLeast(minX)
        val minY = insetTop + margin
        val maxY = (bounds.height() - insetBottom - height - margin).coerceAtLeast(minY)
        layoutParams.x = layoutParams.x.coerceIn(minX, maxX)
        layoutParams.y = layoutParams.y.coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(view, layoutParams) }
    }

    private fun loadInitialPosition(): Pair<Int, Int> {
        val prefs = getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE)
        val fallbackX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width() - dp(352)
        } else {
            resources.displayMetrics.widthPixels - dp(352)
        }
        val x = prefs.getInt(KEY_X, fallbackX)
        val y = prefs.getInt(KEY_Y, dp(160))
        return x to y
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun synchronizedPendingPaste(): String? =
        LegalDictationAccessibilityService.pendingPaste.value ?: _uiState.value.pendingPaste

    private fun copyLocally(text: String) {
        _uiState.value = _uiState.value.copy(pendingPaste = text)
        runCatching {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("VaniLegal dictation", text))
        }
    }

    private fun showError(message: String) {
        _uiState.value = _uiState.value.copy(
            phase = OverlayPhase.IDLE,
            statusText = message,
            isError = true,
        )
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }

    private fun startForegroundNotification() {
        val contentIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.notification_stop), stopIntent)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            },
        )
    }

    private fun InjectionOutcome.statusMessage(context: Context): String = when (this) {
        InjectionOutcome.Inserted -> context.getString(R.string.status_inserted)
        InjectionOutcome.Pasted -> context.getString(R.string.status_pasted)
        InjectionOutcome.ClipboardReady -> context.getString(R.string.status_copied)
        InjectionOutcome.PasteBlocked -> context.getString(R.string.status_paste_blocked)
        InjectionOutcome.ServiceDisabled -> context.getString(R.string.status_service_disabled)
        InjectionOutcome.Undone -> context.getString(R.string.undo_success)
        InjectionOutcome.UndoUnavailable -> context.getString(R.string.undo_unavailable)
        is InjectionOutcome.Failed -> message
    }

    companion object {
        const val ACTION_START = "com.vanilegal.app.action.START_OVERLAY"
        const val ACTION_STOP = "com.vanilegal.app.action.STOP_OVERLAY"
        private const val CHANNEL_ID = "vanilegal_dictation"
        private const val NOTIFICATION_ID = 1001
        private const val WAKE_LOCK_TAG = "VaniLegal:dictation"
        private const val WAKE_LOCK_TIMEOUT_MS = 11 * 60 * 1_000L
        private const val POSITION_PREFS = "overlay_position"
        private const val KEY_X = "x"
        private const val KEY_Y = "y"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FloatingOverlayService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}
