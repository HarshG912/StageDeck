package com.stagedeck.agasty.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stagedeck.agasty.data.ScriptPromptTemplate
import com.stagedeck.agasty.ui.theme.StageAmber
import com.stagedeck.agasty.ui.theme.StageBorder
import com.stagedeck.agasty.ui.theme.StageEmerald
import com.stagedeck.agasty.ui.theme.StageRed
import com.stagedeck.agasty.ui.theme.StageSurface
import com.stagedeck.agasty.ui.theme.StageSurfaceElevated
import com.stagedeck.agasty.ui.theme.StageTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeUploadScreen(
    state: StageUiState,
    onPdfPicked: (Uri) -> Unit,
    onDismissPptxDialog: () -> Unit,
    onPrivacyModeChange: (Boolean) -> Unit,
    onTargetDurationChange: (Int?) -> Unit,
    onImportNotes: (Uri) -> Unit,
    onPasteNotesText: (String) -> Unit,
    onClearNotes: () -> Unit,
    onStartSession: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showCustomDurationDialog by remember { mutableStateOf(false) }
    var showPasteScriptDialog by remember { mutableStateOf(false) }
    var promptCopied by remember { mutableStateOf(false) }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onPdfPicked(uri)
        }
    }

    val notesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportNotes(uri)
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Presentation Deck",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Wireless 6-digit presentation launcher & phone remote",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StageTextSecondary,
                )
                Text(
                    text = "Open deck.agasty.cloud in your desktop browser to present online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StageEmerald,
                )
            }

            if (!state.isConfigured) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StageAmber.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, StageAmber.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = "Missing Supabase config. Add SUPABASE_URL and SUPABASE_ANON_KEY to android-controller/local.properties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StageAmber,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            if (state.errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StageRed.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, StageRed.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StageRed,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // 1. PDF Deck Picker Card
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = StageEmerald,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Presentation Deck (.pdf)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (state.selectedPdfName != null) {
                                    "${state.selectedPdfName} • ${state.selectedPageCount ?: "?"} slides"
                                } else {
                                    "Converted on-device • or Share → Presentation Deck as PDF from PowerPoint/Slides"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.selectedPdfName != null) StageEmerald else StageTextSecondary,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            pdfPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.ms-powerpoint",
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.selectedPdfUri == null) "Select PDF Deck" else "Change PDF Deck")
                    }
                }
            }

            // 2. Privacy Mode Toggle
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (state.privacyMode) StageEmerald else StageTextSecondary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Privacy Mode (1-slide lookahead)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (state.privacyMode) {
                                "Guest laptop holds at most 2 slides in RAM and revokes past slides immediately."
                            } else {
                                "Performance Mode (Default): Preloads all slides in memory for zero-latency switching."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StageTextSecondary,
                        )
                    }
                    Switch(
                        checked = state.privacyMode,
                        onCheckedChange = onPrivacyModeChange,
                    )
                }
            }

            // 3. Target Talk Duration
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = StageTextSecondary,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Target Talk Duration",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Optional countdown with <2m amber & overtime red alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = StageTextSecondary,
                            )
                        }
                    }

                    val presets = listOf<Int?>(null, 5, 10, 15, 30)
                    val isCustom = state.targetDurationMinutes != null &&
                        state.targetDurationMinutes !in listOf(5, 10, 15, 30)

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        presets.forEach { preset ->
                            val label = if (preset == null) "Off" else "${preset}m"
                            val selected = state.targetDurationMinutes == preset
                            FilterChip(
                                selected = selected,
                                onClick = { onTargetDurationChange(preset) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StageEmerald.copy(alpha = 0.2f),
                                    selectedLabelColor = StageEmerald,
                                ),
                            )
                        }
                        FilterChip(
                            selected = isCustom,
                            onClick = { showCustomDurationDialog = true },
                            label = {
                                Text(
                                    if (isCustom) "${state.targetDurationMinutes}m" else "Custom",
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StageEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = StageEmerald,
                            ),
                        )
                    }
                }
            }

            // 4. Local Presenter Notes (.txt / .md)
            Card(
                colors = CardDefaults.cardColors(containerColor = StageSurface),
                border = BorderStroke(1.dp, StageBorder),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = StageTextSecondary,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Presenter Notes (100% Local)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (state.notesMap.isNotEmpty()) {
                                    "${state.notesMap.size} slide note(s) loaded locally • Never uploaded"
                                } else {
                                    "Import .txt/.md split by '---' or 'Slide X:', or jot notes live on stage"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = StageTextSecondary,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                notesPicker.launch(arrayOf("text/plain", "text/markdown", "text/*"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Import (.txt / .md)")
                        }
                        OutlinedButton(
                            onClick = { showPasteScriptDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste Script")
                        }
                        if (state.notesMap.isNotEmpty()) {
                            TextButton(onClick = onClearNotes) {
                                Text("Clear", color = StageRed)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val prompt = ScriptPromptTemplate.buildLlmPrompt(
                                slideCount = state.selectedPageCount,
                                targetDurationMinutes = state.targetDurationMinutes,
                            )
                            clipboard.setText(AnnotatedString(prompt))
                            promptCopied = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = if (promptCopied) Icons.Outlined.ContentCopy else Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = StageEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (promptCopied) {
                                "LLM Prompt Copied! Paste into ChatGPT / Gemini with your PPT"
                            } else {
                                "Copy LLM Script Prompt (for PPT / PDF)"
                            },
                            color = StageEmerald,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Primary Launch Button
            Button(
                onClick = onStartSession,
                enabled = state.selectedPdfUri != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StageEmerald,
                    disabledContainerColor = StageSurfaceElevated,
                ),
            ) {
                Text(
                    text = "Convert & Start Session",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (state.showPptxWarningDialog) {
        AlertDialog(
            onDismissRequest = onDismissPptxDialog,
            title = { Text("Export PPTX as PDF First") },
            text = {
                Text(
                    "Presentation Deck renders slides directly via Android's native PDF engine to keep the app lean and private.\n\n" +
                        "In PowerPoint or Google Slides, tap Share / Export -> Send as PDF -> Presentation Deck (or Save as PDF and select it here).",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissPptxDialog()
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://docs.google.com/presentation/"),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                ) {
                    Text("Open Google Slides")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPptxDialog) {
                    Text("Got it")
                }
            },
        )
    }

    if (showCustomDurationDialog) {
        var minutesInput by remember {
            mutableStateOf((state.targetDurationMinutes ?: 20).toString())
        }
        AlertDialog(
            onDismissRequest = { showCustomDurationDialog = false },
            title = { Text("Custom Talk Duration (minutes)") },
            text = {
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { raw ->
                        minutesInput = raw.filter { it.isDigit() }.take(3)
                    },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = minutesInput.toIntOrNull()
                        if (parsed != null && parsed > 0) {
                            onTargetDurationChange(parsed)
                        }
                        showCustomDurationDialog = false
                    },
                ) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDurationDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showPasteScriptDialog) {
        var scriptDraft by remember {
            mutableStateOf(clipboard.getText()?.text.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showPasteScriptDialog = false },
            title = { Text("Paste Generated Script") },
            text = {
                OutlinedTextField(
                    value = scriptDraft,
                    onValueChange = { scriptDraft = it },
                    placeholder = { Text("Slide 1:\nOpening hook...\n\nSlide 2:\nKey point...") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPasteNotesText(scriptDraft)
                        showPasteScriptDialog = false
                    },
                    enabled = scriptDraft.isNotBlank(),
                ) {
                    Text("Import Script")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteScriptDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
