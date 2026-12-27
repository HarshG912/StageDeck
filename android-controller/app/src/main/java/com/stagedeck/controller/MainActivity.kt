package com.stagedeck.controller

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import com.stagedeck.controller.ui.HomeUploadScreen
import com.stagedeck.controller.ui.MainViewModel
import com.stagedeck.controller.ui.ProcessingScreen
import com.stagedeck.controller.ui.RemoteControlScreen
import com.stagedeck.controller.ui.StageScreen
import com.stagedeck.controller.ui.theme.StageDeckTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val volumeHandler = Handler(Looper.getMainLooper())
    private var pendingVolumeRunnable: Runnable? = null
    private var lastVolumeTapTimeMs: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            StageDeckTheme {
                val state by viewModel.uiState.collectAsState()

                when (val screen = state.screen) {
                    StageScreen.Home -> {
                        HomeUploadScreen(
                            state = state,
                            onPdfPicked = viewModel::onDeckFilePicked,
                            onDismissPptxDialog = viewModel::dismissPptxDialog,
                            onPrivacyModeChange = viewModel::setPrivacyMode,
                            onTargetDurationChange = viewModel::setTargetDurationMinutes,
                            onImportNotes = viewModel::importNotesFile,
                            onPasteNotesText = viewModel::importNotesText,
                            onClearNotes = viewModel::clearLocalNotes,
                            onStartSession = viewModel::startSession,
                        )
                    }

                    is StageScreen.Processing -> {
                        ProcessingScreen(processing = screen)
                    }

                    is StageScreen.Remote -> {
                        val previewFile = viewModel.getCurrentSlideFile()
                        RemoteControlScreen(
                            session = screen.session,
                            state = state,
                            slidePreviewFile = previewFile,
                            onPrev = viewModel::prevSlide,
                            onNext = viewModel::nextSlide,
                            onToggleTimer = viewModel::toggleTimerRunning,
                            onResetTimer = viewModel::resetTimer,
                            onToggleNotes = viewModel::toggleNotesVisibility,
                            onSetNotesFullscreen = viewModel::setNotesFullscreen,
                            onAdjustNotesFontSize = viewModel::adjustNotesFontSize,
                            onToggleSpeakNote = viewModel::toggleSpeakCurrentNote,
                            onSaveSlideNote = viewModel::updateSlideNote,
                            onConfirmEndSession = viewModel::endSessionAndWipe,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        val sharedUri: Uri? = when (incoming.action) {
            Intent.ACTION_VIEW -> incoming.data
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: incoming.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
        if (sharedUri != null) {
            viewModel.onSharedPdfReceived(sharedUri)
        }
    }

    /**
     * Intercepts hardware Volume Up / Volume Down keys while on the Remote screen:
     * - Single tap: Next Slide (Volume Up) / Previous Slide (Volume Down)
     * - Double tap (either volume key within 280ms): Speak / Stop current slide's notes via TTS
     * Always suppresses the system media volume HUD.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isRemoteActive = viewModel.uiState.value.screen is StageScreen.Remote
        if (isRemoteActive &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val now = SystemClock.uptimeMillis()
                val existing = pendingVolumeRunnable
                if (existing != null && (now - lastVolumeTapTimeMs) <= DOUBLE_TAP_TIMEOUT_MS) {
                    volumeHandler.removeCallbacks(existing)
                    pendingVolumeRunnable = null
                    lastVolumeTapTimeMs = 0L
                    viewModel.toggleSpeakCurrentNote()
                } else {
                    existing?.let { volumeHandler.removeCallbacks(it) }
                    lastVolumeTapTimeMs = now
                    val isVolumeUp = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
                    val runnable = Runnable {
                        pendingVolumeRunnable = null
                        if (isVolumeUp) {
                            viewModel.nextSlide()
                        } else {
                            viewModel.prevSlide()
                        }
                    }
                    pendingVolumeRunnable = runnable
                    volumeHandler.postDelayed(runnable, DOUBLE_TAP_TIMEOUT_MS)
                }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        volumeHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private companion object {
        const val DOUBLE_TAP_TIMEOUT_MS = 280L
    }
}
