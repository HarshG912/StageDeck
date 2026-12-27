package com.stagedeck.agasty.ui

import android.app.Activity
import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stagedeck.agasty.data.ActiveSessionInfo
import com.stagedeck.agasty.data.TimerUrgency
import com.stagedeck.agasty.ui.theme.StageAmber
import com.stagedeck.agasty.ui.theme.StageBlack
import com.stagedeck.agasty.ui.theme.StageBorder
import com.stagedeck.agasty.ui.theme.StageEmerald
import com.stagedeck.agasty.ui.theme.StageRed
import com.stagedeck.agasty.ui.theme.StageSurface
import com.stagedeck.agasty.ui.theme.StageSurfaceElevated
import com.stagedeck.agasty.ui.theme.StageTextSecondary
import java.io.File

@Composable
fun RemoteControlScreen(
    session: ActiveSessionInfo,
    state: StageUiState,
    slidePreviewFile: File?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleNotes: () -> Unit,
    onSetNotesFullscreen: (Boolean) -> Unit,
    onAdjustNotesFontSize: (Int) -> Unit,
    onToggleSpeakNote: () -> Unit,
    onSaveSlideNote: (Int, String) -> Unit,
    onConfirmEndSession: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showEndDialog by remember { mutableStateOf(false) }
    var showEditNoteDialog by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var copiedUrlFeedback by remember { mutableStateOf(false) }

    // Keep presenter's phone awake on stage
    DisposableEffect(context) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val previewBitmap = remember(slidePreviewFile?.absolutePath) {
        slidePreviewFile?.let { file ->
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }
    }

    val timerColor = when (state.timerState.urgency) {
        TimerUrgency.NORMAL -> Color.White
        TimerUrgency.WARNING_AMBER -> StageAmber
        TimerUrgency.OVERTIME_RED -> StageRed
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Bar: 6-digit Code + Talk Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 6-digit code card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = StageSurface),
                    border = BorderStroke(1.dp, StageBorder),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = if (copiedFeedback) "COPIED" else "CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copiedFeedback) StageEmerald else StageTextSecondary,
                            )
                            Text(
                                text = session.code,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                letterSpacing = 2.sp,
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(session.code))
                                copiedFeedback = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy 6-digit code",
                                tint = StageEmerald,
                            )
                        }
                    }
                }

                // Built-in Talk Timer card
                Card(
                    modifier = Modifier.weight(1.15f),
                    colors = CardDefaults.cardColors(containerColor = StageSurface),
                    border = BorderStroke(
                        1.dp,
                        when (state.timerState.urgency) {
                            TimerUrgency.NORMAL -> StageBorder
                            TimerUrgency.WARNING_AMBER -> StageAmber.copy(alpha = 0.6f)
                            TimerUrgency.OVERTIME_RED -> StageRed.copy(alpha = 0.7f)
                        },
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = if (state.timerState.isCountdownMode) "REMAINING" else "ELAPSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = StageTextSecondary,
                            )
                            Text(
                                text = state.timerState.formattedReadout(),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = timerColor,
                            )
                        }
                        Row {
                            IconButton(onClick = onToggleTimer) {
                                Icon(
                                    imageVector = if (state.timerState.isRunning) {
                                        Icons.Outlined.Pause
                                    } else {
                                        Icons.Outlined.PlayArrow
                                    },
                                    contentDescription = if (state.timerState.isRunning) "Pause timer" else "Start timer",
                                    tint = StageEmerald,
                                )
                            }
                            IconButton(onClick = onResetTimer) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Reset timer",
                                    tint = StageTextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Desktop Stage Viewer instruction banner
            Card(
                colors = CardDefaults.cardColors(containerColor = StageEmerald.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, StageEmerald.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (copiedUrlFeedback) {
                            "Copied https://deck.agasty.cloud to clipboard"
                        } else {
                            "Open deck.agasty.cloud in desktop browser & enter ${session.code}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = StageEmerald,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("https://deck.agasty.cloud"))
                            copiedUrlFeedback = true
                        },
                    ) {
                        Text(
                            text = if (copiedUrlFeedback) "Copied" else "Copy URL",
                            style = MaterialTheme.typography.labelSmall,
                            color = StageEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Live Slide Thumbnail Preview & Counter
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap,
                                contentDescription = "Slide ${state.currentSlide} preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "Slide ${state.currentSlide}",
                                color = StageTextSecondary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${state.currentSlide} / ${session.slideCount}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (session.privacyMode) "Privacy (1-slide lookahead)" else "Performance Mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (session.privacyMode) StageEmerald else StageTextSecondary,
                        )
                    }
                }
            }

            // Collapsible Presenter Notes Panel (Local Only)
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onToggleNotes) {
                                Text(
                                    text = if (state.notesVisible) "Hide Notes" else "Show Notes",
                                    color = StageEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (state.isSpeakingTts) {
                                Text(
                                    text = "Speaking...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StageAmber,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onToggleSpeakNote) {
                                Icon(
                                    imageVector = if (state.isSpeakingTts) {
                                        Icons.Outlined.StopCircle
                                    } else {
                                        Icons.Outlined.VolumeUp
                                    },
                                    contentDescription = if (state.isSpeakingTts) "Stop reading notes" else "Listen to notes",
                                    tint = if (state.isSpeakingTts) StageAmber else StageEmerald,
                                )
                            }

                            if (state.notesVisible) {
                                TextButton(onClick = { onAdjustNotesFontSize(-2) }) {
                                    Text("A-", color = StageTextSecondary)
                                }
                                TextButton(onClick = { onAdjustNotesFontSize(2) }) {
                                    Text("A+", color = StageTextSecondary)
                                }
                                IconButton(onClick = { showEditNoteDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit slide note",
                                        tint = StageEmerald,
                                    )
                                }
                                IconButton(onClick = { onSetNotesFullscreen(true) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInFull,
                                        contentDescription = "Full screen notes",
                                        tint = StageEmerald,
                                    )
                                }
                            } else {
                                IconButton(onClick = { onSetNotesFullscreen(true) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInFull,
                                        contentDescription = "Open full screen notes",
                                        tint = StageTextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.notesVisible) {
                        val currentNote = state.notesMap[state.currentSlide].orEmpty()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp, max = 140.dp)
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = currentNote.ifBlank {
                                    "No notes for Slide ${state.currentSlide}. Tap the edit icon to add talking points locally."
                                },
                                fontSize = state.notesFontSizeSp.sp,
                                lineHeight = (state.notesFontSizeSp + 6).sp,
                                color = if (currentNote.isBlank()) StageTextSecondary else Color.White,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Large Tactile Prev / Next Navigation Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onPrev,
                    enabled = state.currentSlide > 1,
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StageBorder),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Previous",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Button(
                    onClick = onNext,
                    enabled = state.currentSlide < session.slideCount,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(74.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StageEmerald,
                        disabledContainerColor = StageSurfaceElevated,
                    ),
                ) {
                    Text(
                        text = "Next",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Text(
                text = "Vol +/-: Next/Prev • Double-tap Vol: Listen to Notes",
                style = MaterialTheme.typography.labelSmall,
                color = StageTextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            // Prominent Red End Session & Wipe Data Button
            Button(
                onClick = { showEndDialog = true },
                enabled = !state.isEndingSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StageRed,
                    contentColor = Color.White,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isEndingSession) "Wiping Session..." else "End Session & Wipe Data",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (state.notesFullscreen) {
        val currentNote = state.notesMap[state.currentSlide].orEmpty()
        Dialog(
            onDismissRequest = { onSetNotesFullscreen(false) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = StageBlack,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Slide ${state.currentSlide} / ${session.slideCount}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = state.timerState.formattedReadout(),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = timerColor,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onToggleSpeakNote) {
                                Icon(
                                    imageVector = if (state.isSpeakingTts) {
                                        Icons.Outlined.StopCircle
                                    } else {
                                        Icons.Outlined.VolumeUp
                                    },
                                    contentDescription = if (state.isSpeakingTts) "Stop reading notes" else "Listen to notes",
                                    tint = if (state.isSpeakingTts) StageAmber else StageEmerald,
                                )
                            }
                            TextButton(onClick = { onAdjustNotesFontSize(-2) }) {
                                Text("A-", color = StageTextSecondary, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { onAdjustNotesFontSize(2) }) {
                                Text("A+", color = StageTextSecondary, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { showEditNoteDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit slide note",
                                    tint = StageEmerald,
                                )
                            }
                            IconButton(onClick = { onSetNotesFullscreen(false) }) {
                                Icon(
                                    imageVector = Icons.Outlined.CloseFullscreen,
                                    contentDescription = "Exit full screen notes",
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    // Scrollable full-screen notes content
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StageSurface)
                            .padding(18.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = currentNote.ifBlank {
                                "No presenter notes for Slide ${state.currentSlide}.\n\nTap the edit icon above to add talking points locally."
                            },
                            fontSize = state.notesFontSizeSp.sp,
                            lineHeight = (state.notesFontSizeSp + 10).sp,
                            color = if (currentNote.isBlank()) StageTextSecondary else Color.White,
                        )
                    }

                    // Quick slide navigation inside full-screen notes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPrev,
                            enabled = state.currentSlide > 1,
                            modifier = Modifier
                                .weight(1f)
                                .height(60.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StageBorder),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Previous", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = onNext,
                            enabled = state.currentSlide < session.slideCount,
                            modifier = Modifier
                                .weight(1.35f)
                                .height(60.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StageEmerald,
                                disabledContainerColor = StageSurfaceElevated,
                            ),
                        ) {
                            Text("Next", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditNoteDialog) {
        var noteDraft by remember(state.currentSlide) {
            mutableStateOf(state.notesMap[state.currentSlide].orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showEditNoteDialog = false },
            title = { Text("Slide ${state.currentSlide} Notes (Local)") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text("Enter talking points...") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSlideNote(state.currentSlide, noteDraft)
                        showEditNoteDialog = false
                    },
                ) {
                    Text("Save Locally")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNoteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showEndDialog) {
        AlertDialog(
            onDismissRequest = { showEndDialog = false },
            title = { Text("End Session & Wipe Data?") },
            text = {
                Text(
                    "This will immediately terminate the guest laptop viewer, delete all uploaded slides from Supabase Storage, and wipe cached slides and local notes from this phone.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndDialog = false
                        onConfirmEndSession()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StageRed),
                ) {
                    Text("End & Wipe")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
