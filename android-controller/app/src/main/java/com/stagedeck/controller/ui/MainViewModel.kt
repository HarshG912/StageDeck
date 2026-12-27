package com.stagedeck.controller.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stagedeck.controller.data.ActiveSessionInfo
import com.stagedeck.controller.data.LocalNotesStore
import com.stagedeck.controller.data.NotesParser
import com.stagedeck.controller.data.NotesTtsController
import com.stagedeck.controller.data.PdfConverter
import com.stagedeck.controller.data.SupabaseRepository
import com.stagedeck.controller.data.TalkTimerReducer
import com.stagedeck.controller.data.TalkTimerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface StageScreen {
    data object Home : StageScreen
    data class Processing(
        val statusText: String,
        val currentStep: Int,
        val totalSteps: Int,
    ) : StageScreen
    data class Remote(val session: ActiveSessionInfo) : StageScreen
}

data class StageUiState(
    val screen: StageScreen = StageScreen.Home,
    val selectedPdfUri: Uri? = null,
    val selectedPdfName: String? = null,
    val selectedPageCount: Int? = null,
    val privacyMode: Boolean = false, // Default to Performance Mode
    val targetDurationMinutes: Int? = null,
    val notesSourceName: String? = null,
    val notesMap: Map<Int, String> = emptyMap(),
    val showPptxWarningDialog: Boolean = false,
    val errorMessage: String? = null,
    val isConfigured: Boolean = true,

    // Remote state
    val currentSlide: Int = 1,
    val timerState: TalkTimerState = TalkTimerState(),
    val notesVisible: Boolean = false,
    val notesFullscreen: Boolean = false,
    val notesFontSizeSp: Int = 18,
    val isSpeakingTts: Boolean = false,
    val isEndingSession: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SupabaseRepository()
    private val notesStore = LocalNotesStore(application)
    private val ttsController = NotesTtsController(application)

    private val _uiState = MutableStateFlow(
        StageUiState(
            isConfigured = repository.isConfigured,
            notesMap = notesStore.loadNotes(),
        ),
    )
    val uiState: StateFlow<StageUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            ttsController.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeakingTts = speaking) }
            }
        }
    }

    fun onDeckFilePicked(uri: Uri) {
        val context = getApplication<Application>()
        if (PdfConverter.isPptxSelection(context, uri)) {
            _uiState.update { it.copy(showPptxWarningDialog = true, errorMessage = null) }
            return
        }

        viewModelScope.launch {
            runCatching {
                val name = PdfConverter.getFileName(context, uri)
                val pages = PdfConverter.getPageCount(context, uri)
                name to pages
            }.onSuccess { (name, pages) ->
                _uiState.update {
                    it.copy(
                        selectedPdfUri = uri,
                        selectedPdfName = name,
                        selectedPageCount = pages,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Unable to read selected PDF.")
                }
            }
        }
    }

    fun onSharedPdfReceived(uri: Uri) {
        val currentScreen = _uiState.value.screen
        if (currentScreen !is StageScreen.Home) {
            return
        }

        val context = getApplication<Application>()
        if (PdfConverter.isPptxSelection(context, uri)) {
            _uiState.update { it.copy(showPptxWarningDialog = true, errorMessage = null) }
            return
        }

        viewModelScope.launch {
            runCatching {
                val (localUri, name) = PdfConverter.stageSharedPdf(context, uri)
                val pages = PdfConverter.getPageCount(context, localUri)
                Triple(localUri, name, pages)
            }.onSuccess { (localUri, name, pages) ->
                _uiState.update {
                    it.copy(
                        selectedPdfUri = localUri,
                        selectedPdfName = name,
                        selectedPageCount = pages,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Unable to import shared PDF.")
                }
            }
        }
    }

    fun dismissPptxDialog() {
        _uiState.update { it.copy(showPptxWarningDialog = false) }
    }

    fun setPrivacyMode(enabled: Boolean) {
        _uiState.update { it.copy(privacyMode = enabled) }
    }

    fun setTargetDurationMinutes(minutes: Int?) {
        _uiState.update {
            it.copy(
                targetDurationMinutes = minutes,
                timerState = TalkTimerState(targetDurationMinutes = minutes),
            )
        }
    }

    fun importNotesFile(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                val maxSlides = _uiState.value.selectedPageCount
                val parsed = NotesParser.readNotesFromUri(context, uri, maxSlides)
                val fileName = PdfConverter.getFileName(context, uri)
                fileName to parsed
            }.onSuccess { (fileName, parsed) ->
                notesStore.saveNotes(parsed)
                _uiState.update {
                    it.copy(
                        notesSourceName = fileName,
                        notesMap = parsed,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Failed to parse notes file.")
                }
            }
        }
    }

    fun importNotesText(rawText: String) {
        val maxSlides = _uiState.value.selectedPageCount
        val parsed = NotesParser.parse(rawText, maxSlides)
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "No presenter notes found in pasted text.")
            }
            return
        }
        notesStore.saveNotes(parsed)
        _uiState.update {
            it.copy(
                notesSourceName = "Pasted script",
                notesMap = parsed,
                errorMessage = null,
            )
        }
    }

    fun updateSlideNote(slideIndex: Int, noteText: String) {
        val cleaned = noteText.trim()
        val updated = _uiState.value.notesMap.toMutableMap()
        if (cleaned.isEmpty()) {
            updated.remove(slideIndex)
        } else {
            updated[slideIndex] = cleaned
        }
        notesStore.saveNotes(updated)
        _uiState.update { it.copy(notesMap = updated) }
    }

    fun clearLocalNotes() {
        notesStore.clearAll()
        _uiState.update { it.copy(notesMap = emptyMap(), notesSourceName = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun startSession() {
        val state = _uiState.value
        val pdfUri = state.selectedPdfUri ?: return
        if (!repository.isConfigured) {
            _uiState.update {
                it.copy(
                    errorMessage = "Supabase keys missing. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties.",
                )
            }
            return
        }

        val context = getApplication<Application>()
        val sessionId = UUID.randomUUID().toString()

        viewModelScope.launch {
            try {
                PdfConverter.clearCachedSlides(context)
                val totalPages = state.selectedPageCount ?: PdfConverter.getPageCount(context, pdfUri)

                _uiState.update {
                    it.copy(
                        screen = StageScreen.Processing(
                            statusText = "Rendering slide 1 of $totalPages...",
                            currentStep = 0,
                            totalSteps = totalPages,
                        ),
                        errorMessage = null,
                    )
                }

                val renderedSlides = PdfConverter.convertPdfToWebpSlides(
                    context = context,
                    pdfUri = pdfUri,
                    sessionId = sessionId,
                ) { rendered, total ->
                    _uiState.update {
                        it.copy(
                            screen = StageScreen.Processing(
                                statusText = "Rendering slide $rendered of $total...",
                                currentStep = rendered,
                                totalSteps = total,
                            ),
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        screen = StageScreen.Processing(
                            statusText = "Creating secure session...",
                            currentStep = 0,
                            totalSteps = renderedSlides.size,
                        ),
                    )
                }

                val session = repository.createSessionRecord(
                    sessionId = sessionId,
                    slideCount = renderedSlides.size,
                    privacyMode = state.privacyMode,
                )

                repository.uploadSlides(
                    sessionId = session.sessionId,
                    slides = renderedSlides,
                ) { uploaded, total ->
                    _uiState.update {
                        it.copy(
                            screen = StageScreen.Processing(
                                statusText = "Uploading slide $uploaded of $total...",
                                currentStep = uploaded,
                                totalSteps = total,
                            ),
                        )
                    }
                }

                repository.connectRoomChannel(session.code)

                _uiState.update {
                    it.copy(
                        screen = StageScreen.Remote(session),
                        currentSlide = 1,
                        timerState = TalkTimerState(targetDurationMinutes = it.targetDurationMinutes),
                        notesVisible = false,
                        notesFullscreen = false,
                        isEndingSession = false,
                    )
                }
            } catch (e: Exception) {
                PdfConverter.clearCachedSlides(context)
                _uiState.update {
                    it.copy(
                        screen = StageScreen.Home,
                        errorMessage = e.message ?: "Failed to start presentation session.",
                    )
                }
            }
        }
    }

    fun getCurrentSlideFile(): File? {
        val remote = _uiState.value.screen as? StageScreen.Remote ?: return null
        val file = PdfConverter.getCachedSlideFile(
            context = getApplication(),
            sessionId = remote.session.sessionId,
            slideIndex = _uiState.value.currentSlide,
        )
        return file.takeIf { it.exists() }
    }

    fun nextSlide() {
        val remote = _uiState.value.screen as? StageScreen.Remote ?: return
        val current = _uiState.value.currentSlide
        val next = (current + 1).coerceAtMost(remote.session.slideCount)

        if (next != current) {
            ttsController.stop()
        }

        val updatedTimer = TalkTimerReducer.onNextSlidePressed(_uiState.value.timerState)
        if (updatedTimer.isRunning && !_uiState.value.timerState.isRunning) {
            ensureTimerLoopRunning()
        }

        _uiState.update {
            it.copy(
                currentSlide = next,
                timerState = updatedTimer,
            )
        }

        if (next != current) {
            viewModelScope.launch {
                runCatching { repository.broadcastControl(remote.session.code, "NEXT") }
            }
        }
    }

    fun prevSlide() {
        val remote = _uiState.value.screen as? StageScreen.Remote ?: return
        val current = _uiState.value.currentSlide
        val prev = (current - 1).coerceAtLeast(1)

        if (prev != current) {
            ttsController.stop()
        }

        _uiState.update { it.copy(currentSlide = prev) }

        if (prev != current) {
            viewModelScope.launch {
                runCatching { repository.broadcastControl(remote.session.code, "PREV") }
            }
        }
    }

    fun goToSlide(targetSlide: Int) {
        val remote = _uiState.value.screen as? StageScreen.Remote ?: return
        val clamped = targetSlide.coerceIn(1, remote.session.slideCount)
        if (clamped != _uiState.value.currentSlide) {
            ttsController.stop()
        }
        _uiState.update { it.copy(currentSlide = clamped) }

        viewModelScope.launch {
            runCatching { repository.broadcastControl(remote.session.code, "GOTO", clamped) }
        }
    }

    fun toggleTimerRunning() {
        val current = _uiState.value.timerState
        val next = if (current.isRunning) {
            TalkTimerReducer.pause(current)
        } else {
            TalkTimerReducer.start(current)
        }
        _uiState.update { it.copy(timerState = next) }
        if (next.isRunning) {
            ensureTimerLoopRunning()
        } else {
            timerJob?.cancel()
            timerJob = null
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        timerJob = null
        _uiState.update {
            it.copy(timerState = TalkTimerReducer.reset(it.timerState))
        }
    }

    fun toggleAutoStartOnNext() {
        _uiState.update {
            it.copy(
                timerState = it.timerState.copy(autoStartOnNext = !it.timerState.autoStartOnNext),
            )
        }
    }

    private fun ensureTimerLoopRunning() {
        if (timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val timer = _uiState.value.timerState
                if (!timer.isRunning) break
                _uiState.update {
                    it.copy(timerState = TalkTimerReducer.tick(it.timerState, 1L))
                }
            }
        }
    }

    fun toggleNotesVisibility() {
        _uiState.update {
            val nextVisible = !it.notesVisible
            it.copy(
                notesVisible = nextVisible,
                notesFullscreen = if (!nextVisible) false else it.notesFullscreen,
            )
        }
    }

    fun setNotesFullscreen(enabled: Boolean) {
        _uiState.update {
            it.copy(
                notesFullscreen = enabled,
                notesVisible = if (enabled) true else it.notesVisible,
            )
        }
    }

    fun adjustNotesFontSize(deltaSp: Int) {
        _uiState.update {
            it.copy(notesFontSizeSp = (it.notesFontSizeSp + deltaSp).coerceIn(12, 34))
        }
    }

    fun toggleSpeakCurrentNote() {
        if (_uiState.value.screen !is StageScreen.Remote) return
        if (ttsController.isSpeaking.value) {
            ttsController.stop()
            return
        }
        val slide = _uiState.value.currentSlide
        val note = _uiState.value.notesMap[slide]?.trim().orEmpty()
        val speechText = if (note.isNotEmpty()) {
            note
        } else {
            "No presenter notes for slide $slide."
        }
        ttsController.speak(speechText)
    }

    fun endSessionAndWipe() {
        val remote = _uiState.value.screen as? StageScreen.Remote ?: return
        val context = getApplication<Application>()

        ttsController.stop()
        timerJob?.cancel()
        timerJob = null
        _uiState.update { it.copy(isEndingSession = true) }

        viewModelScope.launch {
            try {
                repository.endSession(
                    sessionId = remote.session.sessionId,
                    code = remote.session.code,
                )
            } finally {
                PdfConverter.clearCachedSlides(context)
                notesStore.clearAll()
                _uiState.value = StageUiState(
                    isConfigured = repository.isConfigured,
                    notesMap = emptyMap(),
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        ttsController.shutdown()
    }
}
