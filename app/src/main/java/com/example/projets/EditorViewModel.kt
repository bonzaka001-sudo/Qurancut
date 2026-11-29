package com.example.projets

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiSubtitleService
import com.example.audio.AudioEngine
import com.example.data.db.AppDatabase
import com.example.data.db.LibraryItemEntity
import com.example.data.db.SurahEntity
import com.example.data.model.AspectRatioPreset
import com.example.data.model.AudioClip
import com.example.data.model.AudioProcessingSettings
import com.example.data.model.AudioTrackRole
import com.example.data.model.AutoSubtitleClip
import com.example.data.model.AutoSubtitleStyle
import com.example.data.model.EffectPreset
import com.example.data.model.FilterPreset
import com.example.data.model.LegendStyleSettings
import com.example.data.model.LibraryCategory
import com.example.data.model.ProjectDocument
import com.example.data.model.QuranEvent
import com.example.data.model.StickerOverlayClip
import com.example.data.model.TextAnimationType
import com.example.data.model.TextOverlayClip
import com.example.data.model.VideoClip
import com.example.data.repository.ProjectRepository
import com.example.data.repository.QuranSyncRepository
import com.example.export.ExportResolution
import com.example.export.ExportState
import com.example.export.ProjectBackupManager
import com.example.export.VideoExporter
import com.example.legendes.AlQuranRepository
import com.example.legendes.AnalyseParseResult
import com.example.legendes.AnalyseJsonParser
import com.example.legendes.WordGroup
import com.example.legendes.WordGroupingEngine
import com.example.rendu.MediaFrameProvider
import com.example.rendu.SharedCanvasRenderer
import com.example.timeline.TimelineSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AiSubtitleUiState {
    data object Idle : AiSubtitleUiState
    data object Loading : AiSubtitleUiState
    data class Success(val message: String, val quranWarning: Boolean = false) : AiSubtitleUiState
    data class Error(val message: String) : AiSubtitleUiState
}

/**
 * ViewModel central (store global) gérant :
 * - la liste des projets et la bibliothèque (Room) ;
 * - l'état de l'éditeur, la timeline, l'historique Annuler/Rétablir (>= 30 actions) ;
 * - la lecture synchronisée et le moteur de rendu partagé ;
 * - la vérification coranique, l'export MP4 et les sous-titres Gemini.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val repository = ProjectRepository(db.projectDao(), db.libraryDao())
    private val alQuranRepository = AlQuranRepository(db.quranCacheDao(), db.surahDao())
    private val quranSyncRepository = QuranSyncRepository(db.quranTimingDao())
    private val geminiService = GeminiSubtitleService()
    private val backupManager = ProjectBackupManager(application)

    val frameProvider = MediaFrameProvider(application)
    val renderer = SharedCanvasRenderer(application)
    val audioEngine = AudioEngine(application)
    private val exporter = VideoExporter(application, renderer, frameProvider, audioEngine)

    val projects: StateFlow<List<ProjectDocument>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val libraryItems: StateFlow<List<LibraryItemEntity>> = repository.libraryItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedSurahs: StateFlow<List<SurahEntity>> = alQuranRepository.observeCachedSurahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentProject = MutableStateFlow<ProjectDocument?>(null)
    val currentProject: StateFlow<ProjectDocument?> = _currentProject.asStateFlow()

    val roomSyncedTimings: StateFlow<List<QuranEvent>> = _currentProject
        .flatMapLatest { project ->
            if (project == null) flowOf(emptyList())
            else quranSyncRepository.observeProjectTimings(project.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _wordGroupsByEvent = MutableStateFlow<Map<String, List<WordGroup>>>(emptyMap())
    val wordGroupsByEvent: StateFlow<Map<String, List<WordGroup>>> = _wordGroupsByEvent.asStateFlow()

    private val _playheadSec = MutableStateFlow(0.0)
    val playheadSec: StateFlow<Double> = _playheadSec.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _selection = MutableStateFlow<TimelineSelection>(TimelineSelection.None)
    val selection: StateFlow<TimelineSelection> = _selection.asStateFlow()

    private val undoStack = ArrayDeque<ProjectDocument>()
    private val redoStack = ArrayDeque<ProjectDocument>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _aiState = MutableStateFlow<AiSubtitleUiState>(AiSubtitleUiState.Idle)
    val aiState: StateFlow<AiSubtitleUiState> = _aiState.asStateFlow()

    private val _isFetchingVerse = MutableStateFlow(false)
    val isFetchingVerse: StateFlow<Boolean> = _isFetchingVerse.asStateFlow()

    private val _isDownloadingSurah = MutableStateFlow(false)
    val isDownloadingSurah: StateFlow<Boolean> = _isDownloadingSurah.asStateFlow()

    private var videoOnlyPlaybackJob: Job? = null
    private var exportJob: Job? = null

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    // -------------------------------------------------------------------------
    // PARTIE 1 : Projets (Créer, Ouvrir, Renommer, Supprimer, Paramètres)
    // -------------------------------------------------------------------------

    fun createAndOpenProject(name: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val doc = repository.createProject(name)
            loadProjectIntoEditor(doc)
            onReady(doc.id)
        }
    }

    fun openProject(projectId: String, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            val doc = repository.getProject(projectId)
            if (doc != null) {
                loadProjectIntoEditor(doc)
                onReady()
            } else {
                _statusBanner.value = "Projet introuvable."
            }
        }
    }

    private fun loadProjectIntoEditor(doc: ProjectDocument) {
        pausePlayback()
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _playheadSec.value = 0.0
        _selection.value = TimelineSelection.None
        _exportState.value = ExportState.Idle
        _currentProject.value = doc
        recomputeWordGroups(doc.quranEvents)
        viewModelScope.launch {
            if (doc.quranEvents.isNotEmpty() && quranSyncRepository.getProjectTimingsOnce(doc.id).isEmpty()) {
                quranSyncRepository.syncProjectEvents(doc.id, doc.quranEvents)
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newName)
            if (_currentProject.value?.id == projectId) {
                _currentProject.value = _currentProject.value?.copy(name = newName.trim())
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            quranSyncRepository.deleteProjectTimings(projectId)
        }
    }

    fun setAspectRatio(preset: AspectRatioPreset) {
        mutateProject { it.copy(aspectRatio = preset) }
    }

    fun renameCurrentProject(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        mutateProject { it.copy(name = trimmed) }
    }

    // -------------------------------------------------------------------------
    // Gestion des mutations + Historique Annuler / Rétablir (>= 30 actions)
    // -------------------------------------------------------------------------

    private fun mutateProject(recordHistory: Boolean = true, transform: (ProjectDocument) -> ProjectDocument) {
        val current = _currentProject.value ?: return
        val updated = transform(current)
        if (updated == current) return

        if (recordHistory) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }

        _currentProject.value = updated
        val quranEventsChanged = updated.quranEvents !== current.quranEvents
        if (quranEventsChanged) {
            recomputeWordGroups(updated.quranEvents)
        }
        viewModelScope.launch {
            repository.saveProject(updated)
            if (quranEventsChanged) {
                quranSyncRepository.syncProjectEvents(updated.id, updated.quranEvents)
            }
        }
    }

    private fun recomputeWordGroups(events: List<QuranEvent>) {
        _wordGroupsByEvent.value = WordGroupingEngine.buildAllGroups(events)
    }

    fun undo() {
        val current = _currentProject.value ?: return
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        _currentProject.value = previous
        recomputeWordGroups(previous.quranEvents)
        viewModelScope.launch {
            repository.saveProject(previous)
            if (previous.quranEvents !== current.quranEvents) {
                quranSyncRepository.syncProjectEvents(previous.id, previous.quranEvents)
            }
        }
    }

    fun redo() {
        val current = _currentProject.value ?: return
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        _currentProject.value = next
        recomputeWordGroups(next.quranEvents)
        viewModelScope.launch {
            repository.saveProject(next)
            if (next.quranEvents !== current.quranEvents) {
                quranSyncRepository.syncProjectEvents(next.id, next.quranEvents)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Lecteur & Synchronisation (Partie 2)
    // -------------------------------------------------------------------------

    fun seekTo(sec: Double) {
        val total = _currentProject.value?.totalDurationSec ?: 1.0
        val clamped = sec.coerceIn(0.0, total)
        _playheadSec.value = clamped
        if (_isPlaying.value) {
            pausePlayback()
            startPlayback()
        }
    }

    fun stepForwardOneFrame() {
        pausePlayback()
        val total = _currentProject.value?.totalDurationSec ?: 1.0
        _playheadSec.value = (_playheadSec.value + (1.0 / 30.0)).coerceAtMost(total)
    }

    fun jumpToStart() {
        seekTo(0.0)
    }

    fun togglePlayback() {
        if (_isPlaying.value) pausePlayback() else startPlayback()
    }

    fun startPlayback(fromSec: Double? = null) {
        val doc = _currentProject.value ?: return
        pausePlayback()
        val startPos = (fromSec ?: _playheadSec.value).let {
            if (it >= doc.totalDurationSec - 0.05) 0.0 else it
        }
        _playheadSec.value = startPos
        _isPlaying.value = true

        val hasAnyAudio = audioEngine.buildEffectiveAudioClips(doc).any { !it.isMuted && it.volume > 0.01f }
        if (hasAnyAudio) {
            audioEngine.startPreview(
                scope = viewModelScope,
                project = doc,
                startTimeSec = startPos,
                onTimeUpdate = { newTime -> _playheadSec.value = newTime },
                onPlaybackEnded = {
                    _isPlaying.value = false
                    _playheadSec.value = doc.totalDurationSec
                }
            )
        } else {
            // Horloge vidéo fluide à 30 fps lorsqu'il n'y a pas d'audio actif
            videoOnlyPlaybackJob = viewModelScope.launch {
                val startWall = System.currentTimeMillis()
                while (isActive) {
                    val elapsed = (System.currentTimeMillis() - startWall) / 1000.0
                    val nextTime = startPos + elapsed
                    if (nextTime >= doc.totalDurationSec) {
                        _playheadSec.value = doc.totalDurationSec
                        _isPlaying.value = false
                        break
                    }
                    _playheadSec.value = nextTime
                    delay(33L)
                }
            }
        }
    }

    fun pausePlayback() {
        _isPlaying.value = false
        audioEngine.stopPreview()
        videoOnlyPlaybackJob?.cancel()
        videoOnlyPlaybackJob = null
    }

    fun selectElement(sel: TimelineSelection) {
        _selection.value = sel
    }

    /**
     * Enregistre un instantané dans l'historique Annuler/Rétablir avant un glisser-déposer.
     */
    fun recordUndoCheckpoint() {
        val current = _currentProject.value ?: return
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(current)
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
    }

    // -------------------------------------------------------------------------
    // PARTIE 2 : Importer Médias (Vidéos, Images, Audio)
    // -------------------------------------------------------------------------

    fun importVisualMedia(uri: Uri, isImage: Boolean) {
        viewModelScope.launch {
            persistUriPermission(uri)
            val name = queryDisplayName(uri) ?: if (isImage) "Image" else "Vidéo"
            val dur = frameProvider.extractMediaDurationSec(uri.toString(), isImage)

            mutateProject { doc ->
                val appendAt = doc.videoClips.maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
                val newClip = VideoClip(
                    uriString = uri.toString(),
                    displayName = name,
                    isImage = isImage,
                    startTimeSec = appendAt,
                    durationSec = dur,
                    sourceDurationSec = dur
                )
                _selection.value = TimelineSelection.Video(newClip.id)
                doc.copy(
                    videoClips = doc.videoClips + newClip,
                    thumbnailUri = doc.thumbnailUri ?: uri.toString()
                )
            }
        }
    }

    fun importAudioMedia(uri: Uri, role: AudioTrackRole) {
        viewModelScope.launch {
            persistUriPermission(uri)
            val name = queryDisplayName(uri) ?: "Audio"
            val dur = audioEngine.extractDurationSec(uri.toString())

            mutateProject { doc ->
                val startAt = if (role == AudioTrackRole.RECITATION) {
                    0.0
                } else {
                    doc.audioClips.filter { it.role == role }
                        .maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
                }
                val newClip = AudioClip(
                    uriString = uri.toString(),
                    displayName = name,
                    role = role,
                    startTimeSec = startAt,
                    durationSec = dur,
                    sourceDurationSec = dur,
                    volume = if (role == AudioTrackRole.MUSIQUE) 0.45f else 1.0f
                )
                _selection.value = TimelineSelection.Audio(newClip.id)
                doc.copy(audioClips = doc.audioClips + newClip)
            }
        }
    }

    // -------------------------------------------------------------------------
    // PARTIE 3 : Outils de montage de base (Scinder, Supprimer, Dupliquer, Rogner...)
    // -------------------------------------------------------------------------

    fun moveVideoClip(clipId: String, newStartSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                videoClips = doc.videoClips.map {
                    if (it.id == clipId) it.copy(startTimeSec = newStartSec.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    fun trimVideoClip(clipId: String, newStartSec: Double, newDurationSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                videoClips = doc.videoClips.map { clip ->
                    if (clip.id == clipId) {
                        val deltaTrim = (newStartSec - clip.startTimeSec) * clip.speed
                        clip.copy(
                            startTimeSec = newStartSec.coerceAtLeast(0.0),
                            durationSec = newDurationSec.coerceAtLeast(0.3),
                            trimStartSec = (clip.trimStartSec + deltaTrim).coerceAtLeast(0.0)
                        )
                    } else clip
                }
            )
        }
    }

    fun moveAudioClip(clipId: String, newStartSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                audioClips = doc.audioClips.map {
                    if (it.id == clipId) it.copy(startTimeSec = newStartSec.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    fun trimAudioClip(clipId: String, newStartSec: Double, newDurationSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                audioClips = doc.audioClips.map { clip ->
                    if (clip.id == clipId) {
                        val deltaTrim = (newStartSec - clip.startTimeSec) * clip.speed
                        clip.copy(
                            startTimeSec = newStartSec.coerceAtLeast(0.0),
                            durationSec = newDurationSec.coerceAtLeast(0.3),
                            trimStartSec = (clip.trimStartSec + deltaTrim).coerceAtLeast(0.0)
                        )
                    } else clip
                }
            )
        }
    }

    fun moveTextOverlay(clipId: String, newStartSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                textOverlays = doc.textOverlays.map {
                    if (it.id == clipId) it.copy(startTimeSec = newStartSec.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    fun moveSticker(clipId: String, newStartSec: Double) {
        mutateProject(recordHistory = false) { doc ->
            doc.copy(
                stickerOverlays = doc.stickerOverlays.map {
                    if (it.id == clipId) it.copy(startTimeSec = newStartSec.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    fun splitSelectedAtPlayhead() {
        val t = _playheadSec.value
        when (val sel = _selection.value) {
            is TimelineSelection.Video -> {
                val clip = _currentProject.value?.videoClips?.firstOrNull { it.id == sel.clipId } ?: return
                if (t <= clip.startTimeSec + 0.15 || t >= clip.startTimeSec + clip.durationSec - 0.15) {
                    _statusBanner.value = "Placez la tête de lecture à l'intérieur du clip pour le scinder."
                    return
                }
                val leftDur = t - clip.startTimeSec
                val rightDur = clip.durationSec - leftDur
                val leftClip = clip.copy(durationSec = leftDur)
                val rightClip = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = t,
                    durationSec = rightDur,
                    trimStartSec = if (clip.isImage) 0.0 else clip.trimStartSec + leftDur * clip.speed
                )
                mutateProject { doc ->
                    doc.copy(
                        videoClips = doc.videoClips.flatMap {
                            if (it.id == clip.id) listOf(leftClip, rightClip) else listOf(it)
                        }
                    )
                }
                _selection.value = TimelineSelection.Video(rightClip.id)
            }
            is TimelineSelection.Audio -> {
                val clip = _currentProject.value?.audioClips?.firstOrNull { it.id == sel.clipId } ?: return
                if (t <= clip.startTimeSec + 0.15 || t >= clip.startTimeSec + clip.durationSec - 0.15) {
                    _statusBanner.value = "Placez la tête de lecture à l'intérieur du clip audio pour le scinder."
                    return
                }
                val leftDur = t - clip.startTimeSec
                val rightDur = clip.durationSec - leftDur
                val leftClip = clip.copy(durationSec = leftDur)
                val rightClip = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = t,
                    durationSec = rightDur,
                    trimStartSec = clip.trimStartSec + leftDur * clip.speed
                )
                mutateProject { doc ->
                    doc.copy(
                        audioClips = doc.audioClips.flatMap {
                            if (it.id == clip.id) listOf(leftClip, rightClip) else listOf(it)
                        }
                    )
                }
                _selection.value = TimelineSelection.Audio(rightClip.id)
            }
            else -> _statusBanner.value = "Sélectionnez un clip vidéo ou audio sur la timeline."
        }
    }

    fun duplicateSelected() {
        when (val sel = _selection.value) {
            is TimelineSelection.Video -> {
                val clip = _currentProject.value?.videoClips?.firstOrNull { it.id == sel.clipId } ?: return
                val copy = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = clip.startTimeSec + clip.durationSec
                )
                mutateProject { it.copy(videoClips = it.videoClips + copy) }
                _selection.value = TimelineSelection.Video(copy.id)
            }
            is TimelineSelection.Audio -> {
                val clip = _currentProject.value?.audioClips?.firstOrNull { it.id == sel.clipId } ?: return
                val copy = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = clip.startTimeSec + clip.durationSec
                )
                mutateProject { it.copy(audioClips = it.audioClips + copy) }
                _selection.value = TimelineSelection.Audio(copy.id)
            }
            is TimelineSelection.TextOverlay -> {
                val clip = _currentProject.value?.textOverlays?.firstOrNull { it.id == sel.clipId } ?: return
                val copy = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = clip.startTimeSec + clip.durationSec
                )
                mutateProject { it.copy(textOverlays = it.textOverlays + copy) }
                _selection.value = TimelineSelection.TextOverlay(copy.id)
            }
            is TimelineSelection.Sticker -> {
                val clip = _currentProject.value?.stickerOverlays?.firstOrNull { it.id == sel.clipId } ?: return
                val copy = clip.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = clip.startTimeSec + clip.durationSec
                )
                mutateProject { it.copy(stickerOverlays = it.stickerOverlays + copy) }
                _selection.value = TimelineSelection.Sticker(copy.id)
            }
            is TimelineSelection.AutoSubtitle -> {
                val sub = _currentProject.value?.autoSubtitles?.firstOrNull { it.id == sel.clipId } ?: return
                val dur = (sub.endTimeSec - sub.startTimeSec).coerceAtLeast(0.4)
                val copy = sub.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeSec = sub.endTimeSec,
                    endTimeSec = sub.endTimeSec + dur
                )
                mutateProject { it.copy(autoSubtitles = it.autoSubtitles + copy) }
                _selection.value = TimelineSelection.AutoSubtitle(copy.id)
            }
            else -> Unit
        }
    }

    fun deleteSelected() {
        when (val sel = _selection.value) {
            is TimelineSelection.Video -> mutateProject { doc ->
                doc.copy(videoClips = doc.videoClips.filterNot { it.id == sel.clipId })
            }
            is TimelineSelection.Audio -> mutateProject { doc ->
                doc.copy(audioClips = doc.audioClips.filterNot { it.id == sel.clipId })
            }
            is TimelineSelection.TextOverlay -> mutateProject { doc ->
                doc.copy(textOverlays = doc.textOverlays.filterNot { it.id == sel.clipId })
            }
            is TimelineSelection.Sticker -> mutateProject { doc ->
                doc.copy(stickerOverlays = doc.stickerOverlays.filterNot { it.id == sel.clipId })
            }
            is TimelineSelection.AutoSubtitle -> mutateProject { doc ->
                doc.copy(autoSubtitles = doc.autoSubtitles.filterNot { it.id == sel.clipId })
            }
            else -> Unit
        }
        _selection.value = TimelineSelection.None
    }

    fun updateSelectedVideoClip(transform: (VideoClip) -> VideoClip) {
        val sel = _selection.value as? TimelineSelection.Video ?: return
        mutateProject { doc ->
            doc.copy(
                videoClips = doc.videoClips.map { if (it.id == sel.clipId) transform(it) else it }
            )
        }
    }

    fun updateSelectedAudioClip(transform: (AudioClip) -> AudioClip) {
        val sel = _selection.value as? TimelineSelection.Audio ?: return
        mutateProject { doc ->
            doc.copy(
                audioClips = doc.audioClips.map { if (it.id == sel.clipId) transform(it) else it }
            )
        }
    }

    fun setSelectedClipSpeed(newSpeed: Float) {
        val clamped = newSpeed.coerceIn(0.25f, 4.0f)
        when (val sel = _selection.value) {
            is TimelineSelection.Video -> mutateProject { doc ->
                doc.copy(
                    videoClips = doc.videoClips.map { clip ->
                        if (clip.id == sel.clipId && !clip.isImage) {
                            val newDur = (clip.durationSec * (clip.speed / clamped)).coerceAtLeast(0.3)
                            clip.copy(speed = clamped, durationSec = newDur)
                        } else clip
                    }
                )
            }
            is TimelineSelection.Audio -> mutateProject { doc ->
                doc.copy(
                    audioClips = doc.audioClips.map { clip ->
                        if (clip.id == sel.clipId) {
                            val newDur = (clip.durationSec * (clip.speed / clamped)).coerceAtLeast(0.3)
                            clip.copy(speed = clamped, durationSec = newDur)
                        } else clip
                    }
                )
            }
            else -> Unit
        }
    }

    fun detachAudioFromSelectedVideo() {
        val sel = _selection.value as? TimelineSelection.Video ?: return
        val clip = _currentProject.value?.videoClips?.firstOrNull { it.id == sel.clipId } ?: return
        if (clip.isImage) return

        val detached = AudioClip(
            uriString = clip.uriString,
            displayName = "${clip.displayName} (Audio)",
            role = AudioTrackRole.VOIX,
            startTimeSec = clip.startTimeSec,
            durationSec = clip.durationSec,
            trimStartSec = clip.trimStartSec,
            sourceDurationSec = clip.sourceDurationSec,
            speed = clip.speed,
            volume = clip.volume,
            isMuted = false
        )
        mutateProject { doc ->
            doc.copy(
                videoClips = doc.videoClips.map { if (it.id == clip.id) it.copy(isMuted = true) else it },
                audioClips = doc.audioClips + detached
            )
        }
        _selection.value = TimelineSelection.Audio(detached.id)
        _statusBanner.value = "Audio détaché sur la piste Voix."
    }

    // -------------------------------------------------------------------------
    // PARTIE 4 : Légendes Coraniques (Import analyse.json + Réglages style)
    // -------------------------------------------------------------------------

    fun importAnalyseJsonUri(uri: Uri) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
            }
            if (content == null) {
                _statusBanner.value = "Impossible de lire le fichier analyse.json."
                return@launch
            }
            when (val res = AnalyseJsonParser.parse(content)) {
                is AnalyseParseResult.Error -> {
                    _statusBanner.value = res.message
                }
                is AnalyseParseResult.Success -> {
                    val ratio = when {
                        res.document.largeur > res.document.hauteur -> AspectRatioPreset.RATIO_16_9
                        res.document.largeur == res.document.hauteur -> AspectRatioPreset.RATIO_1_1
                        else -> AspectRatioPreset.RATIO_9_16
                    }
                    mutateProject { doc ->
                        doc.copy(
                            aspectRatio = ratio,
                            quranEvents = res.document.evenements
                        )
                    }
                    val toVerify = res.document.evenements.count { it.requiresVerification }
                    _statusBanner.value = if (toVerify > 0) {
                        "${res.document.evenements.size} versets importés ($toVerify à vérifier avant export)."
                    } else {
                        "${res.document.evenements.size} versets importés avec succès."
                    }
                }
            }
        }
    }

    fun updateLegendStyle(transform: (LegendStyleSettings) -> LegendStyleSettings) {
        mutateProject { doc -> doc.copy(legendStyle = transform(doc.legendStyle)) }
    }

    // -------------------------------------------------------------------------
    // PARTIE 5 : Vérification et correction obligatoires
    // -------------------------------------------------------------------------

    fun auditionEvent(event: QuranEvent) {
        val startAt = (event.debut - 3.0).coerceAtLeast(0.0)
        startPlayback(fromSec = startAt)
    }

    fun shiftEventTiming(eventId: String, deltaStart: Double, deltaEnd: Double) {
        mutateProject { doc ->
            doc.copy(
                quranEvents = doc.quranEvents.map { ev ->
                    if (ev.id == eventId) {
                        val newStart = (ev.debut + deltaStart).coerceAtLeast(0.0)
                        val newEnd = (ev.fin + deltaEnd).coerceAtLeast(newStart + 0.4)
                        val spanOld = (ev.fin - ev.debut).coerceAtLeast(0.1)
                        val spanNew = (newEnd - newStart).coerceAtLeast(0.1)
                        val adjustedWords = ev.mots.map { w ->
                            val relStart = ((w.debut - ev.debut) / spanOld).coerceIn(0.0, 1.0)
                            val relEnd = ((w.fin - ev.debut) / spanOld).coerceIn(relStart, 1.0)
                            w.copy(
                                debut = newStart + relStart * spanNew,
                                fin = (newStart + relEnd * spanNew).coerceAtLeast(newStart + relStart * spanNew + 0.05)
                            )
                        }
                        ev.copy(debut = newStart, fin = newEnd, mots = adjustedWords)
                    } else ev
                }
            )
        }
    }

    fun reloadEventFromAlQuranCloud(eventId: String, surah: Int, ayah: Int) {
        viewModelScope.launch {
            _isFetchingVerse.value = true
            val result = alQuranRepository.fetchAyah(surah, ayah)
            _isFetchingVerse.value = false
            result.onSuccess { fetched ->
                mutateProject { doc ->
                    doc.copy(
                        quranEvents = doc.quranEvents.map { ev ->
                            if (ev.id == eventId) alQuranRepository.applyFetchedAyahToEvent(ev, fetched) else ev
                        }
                    )
                }
                _statusBanner.value = "Verset $surah:$ayah rechargé depuis api.alquran.cloud."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Erreur lors du chargement du verset."
            }
        }
    }

    fun downloadSurahOffline(surahNumber: Int) {
        viewModelScope.launch {
            _isDownloadingSurah.value = true
            val result = alQuranRepository.fetchAndCacheSurah(surahNumber)
            _isDownloadingSurah.value = false
            result.onSuccess { cached ->
                _statusBanner.value = "Sourate ${cached.surah.surahNumber} (${cached.surah.englishName}) enregistrée dans Room (${cached.verses.size} versets)."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Erreur lors du téléchargement de la sourate."
            }
        }
    }

    fun deleteQuranEvent(eventId: String) {
        mutateProject { doc ->
            doc.copy(quranEvents = doc.quranEvents.filterNot { it.id == eventId })
        }
    }

    fun markEventValidated(eventId: String) {
        mutateProject { doc ->
            doc.copy(
                quranEvents = doc.quranEvents.map { ev ->
                    if (ev.id == eventId) ev.copy(isValidated = true) else ev
                }
            )
        }
    }

    fun validateAllEvents() {
        mutateProject { doc ->
            doc.copy(
                quranEvents = doc.quranEvents.map { it.copy(isValidated = true) }
            )
        }
        _statusBanner.value = "Tous les versets sont marqués comme validés."
    }

    // -------------------------------------------------------------------------
    // PARTIE 7 : Textes libres, Filtres, Effets, Stickers
    // -------------------------------------------------------------------------

    fun addFreeText(
        text: String,
        fontName: String = "PlusJakarta",
        colorHex: Long = 0xFFFFFFFF,
        animation: TextAnimationType = TextAnimationType.FONDU
    ) {
        if (text.isBlank()) return
        val start = _playheadSec.value
        val clip = TextOverlayClip(
            text = text.trim(),
            fontName = fontName,
            colorHex = colorHex,
            startTimeSec = start,
            durationSec = 4.0,
            animation = animation
        )
        mutateProject { doc -> doc.copy(textOverlays = doc.textOverlays + clip) }
        _selection.value = TimelineSelection.TextOverlay(clip.id)
    }

    fun updateTextOverlay(clipId: String, transform: (TextOverlayClip) -> TextOverlayClip) {
        mutateProject { doc ->
            doc.copy(
                textOverlays = doc.textOverlays.map { if (it.id == clipId) transform(it) else it }
            )
        }
    }

    fun addSticker(uri: Uri) {
        viewModelScope.launch {
            persistUriPermission(uri)
            val name = queryDisplayName(uri) ?: "Sticker"
            val clip = StickerOverlayClip(
                uriString = uri.toString(),
                displayName = name,
                startTimeSec = _playheadSec.value,
                durationSec = 4.0
            )
            mutateProject { doc -> doc.copy(stickerOverlays = doc.stickerOverlays + clip) }
            _selection.value = TimelineSelection.Sticker(clip.id)
        }
    }

    fun updateSticker(clipId: String, transform: (StickerOverlayClip) -> StickerOverlayClip) {
        mutateProject { doc ->
            doc.copy(
                stickerOverlays = doc.stickerOverlays.map { if (it.id == clipId) transform(it) else it }
            )
        }
    }

    fun setGlobalFilter(preset: FilterPreset, intensity: Float) {
        mutateProject { it.copy(globalFilter = preset, globalFilterIntensity = intensity) }
    }

    fun setGlobalEffect(preset: EffectPreset, intensity: Float) {
        mutateProject { it.copy(globalEffect = preset, globalEffectIntensity = intensity) }
    }

    // -------------------------------------------------------------------------
    // PARTIE 8 : Traitement Audio (Réduction de bruit & Ducking)
    // -------------------------------------------------------------------------

    fun updateAudioProcessing(transform: (AudioProcessingSettings) -> AudioProcessingSettings) {
        mutateProject { doc -> doc.copy(audioProcessing = transform(doc.audioProcessing)) }
    }

    // -------------------------------------------------------------------------
    // PARTIE 9 : Sous-titres automatiques (Gemini API, hors Coran)
    // -------------------------------------------------------------------------

    fun generateAutoSubtitles(audioUri: Uri, spokenLanguage: String) {
        viewModelScope.launch {
            _aiState.value = AiSubtitleUiState.Loading
            val res = geminiService.transcribeAudio(getApplication(), audioUri, spokenLanguage)
            res.onSuccess { outcome ->
                mutateProject { doc -> doc.copy(autoSubtitles = outcome.segments) }
                _aiState.value = AiSubtitleUiState.Success(
                    message = "${outcome.segments.size} phrases transcrites (${outcome.detectedLanguage}).",
                    quranWarning = outcome.containsQuranWarning
                )
            }.onFailure { err ->
                _aiState.value = AiSubtitleUiState.Error(
                    err.message ?: "Erreur lors de la transcription Gemini."
                )
            }
        }
    }

    fun translateAutoSubtitles(targetLanguage: String) {
        val subs = _currentProject.value?.autoSubtitles.orEmpty()
        if (subs.isEmpty()) return
        viewModelScope.launch {
            _aiState.value = AiSubtitleUiState.Loading
            val res = geminiService.translateSubtitles(subs, targetLanguage)
            res.onSuccess { translated ->
                mutateProject { doc ->
                    doc.copy(
                        autoSubtitles = translated,
                        autoSubtitleStyle = doc.autoSubtitleStyle.copy(showTranslation = true)
                    )
                }
                _aiState.value = AiSubtitleUiState.Success("Sous-titres traduits vers : $targetLanguage.")
            }.onFailure { err ->
                _aiState.value = AiSubtitleUiState.Error(err.message ?: "Échec de la traduction.")
            }
        }
    }

    fun updateAutoSubtitle(subId: String, transform: (AutoSubtitleClip) -> AutoSubtitleClip) {
        mutateProject { doc ->
            doc.copy(
                autoSubtitles = doc.autoSubtitles.map { if (it.id == subId) transform(it) else it }
            )
        }
    }

    fun splitAutoSubtitle(subId: String) {
        mutateProject { doc ->
            val target = doc.autoSubtitles.firstOrNull { it.id == subId } ?: return@mutateProject doc
            val words = target.text.trim().split(" ")
            if (words.size < 2) return@mutateProject doc
            val mid = words.size / 2
            val midTime = (target.startTimeSec + target.endTimeSec) / 2.0
            val first = target.copy(
                text = words.subList(0, mid).joinToString(" "),
                endTimeSec = midTime
            )
            val second = target.copy(
                id = UUID.randomUUID().toString(),
                text = words.subList(mid, words.size).joinToString(" "),
                startTimeSec = midTime
            )
            doc.copy(
                autoSubtitles = doc.autoSubtitles.flatMap {
                    if (it.id == subId) listOf(first, second) else listOf(it)
                }
            )
        }
    }

    fun mergeAutoSubtitleWithNext(subId: String) {
        mutateProject { doc ->
            val list = doc.autoSubtitles
            val idx = list.indexOfFirst { it.id == subId }
            if (idx < 0 || idx >= list.lastIndex) return@mutateProject doc
            val first = list[idx]
            val second = list[idx + 1]
            val merged = first.copy(
                text = "${first.text.trim()} ${second.text.trim()}".trim(),
                translatedText = if (first.translatedText.isNotBlank() || second.translatedText.isNotBlank()) {
                    "${first.translatedText.trim()} ${second.translatedText.trim()}".trim()
                } else "",
                endTimeSec = maxOf(first.endTimeSec, second.endTimeSec)
            )
            val newList = list.toMutableList().apply {
                removeAt(idx + 1)
                set(idx, merged)
            }
            doc.copy(autoSubtitles = newList)
        }
    }

    fun shiftAutoSubtitleTiming(subId: String, deltaStart: Double, deltaEnd: Double) {
        mutateProject { doc ->
            doc.copy(
                autoSubtitles = doc.autoSubtitles.map { sub ->
                    if (sub.id == subId) {
                        val newStart = (sub.startTimeSec + deltaStart).coerceAtLeast(0.0)
                        val newEnd = (sub.endTimeSec + deltaEnd).coerceAtLeast(newStart + 0.3)
                        sub.copy(startTimeSec = newStart, endTimeSec = newEnd)
                    } else sub
                }
            )
        }
    }

    fun findAndReplaceSubtitles(findText: String, replaceText: String) {
        if (findText.isEmpty()) return
        mutateProject { doc ->
            doc.copy(
                autoSubtitles = doc.autoSubtitles.map { sub ->
                    sub.copy(
                        text = sub.text.replace(findText, replaceText, ignoreCase = true),
                        translatedText = sub.translatedText.replace(findText, replaceText, ignoreCase = true)
                    )
                }
            )
        }
    }

    fun addManualAutoSubtitle(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val start = _playheadSec.value
        val newSub = AutoSubtitleClip(
            text = trimmed,
            startTimeSec = start,
            endTimeSec = start + 2.5
        )
        mutateProject { doc ->
            doc.copy(autoSubtitles = (doc.autoSubtitles + newSub).sortedBy { it.startTimeSec })
        }
    }

    fun deleteAutoSubtitle(subId: String) {
        mutateProject { doc ->
            doc.copy(autoSubtitles = doc.autoSubtitles.filterNot { it.id == subId })
        }
    }

    fun updateAutoSubtitleStyle(transform: (AutoSubtitleStyle) -> AutoSubtitleStyle) {
        mutateProject { doc -> doc.copy(autoSubtitleStyle = transform(doc.autoSubtitleStyle)) }
    }

    fun clearAiStatus() {
        _aiState.value = AiSubtitleUiState.Idle
    }

    // -------------------------------------------------------------------------
    // PARTIE 6 : Export MP4
    // -------------------------------------------------------------------------

    fun startExport(resolution: ExportResolution) {
        val doc = _currentProject.value ?: return
        if (doc.hasPendingVerification) {
            _exportState.value = ExportState.Failed(
                "Export bloqué : vérifiez et validez tous les versets dans « Vérifier » avant d'exporter."
            )
            return
        }
        pausePlayback()
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportState.Exporting(com.example.export.ExportProgress())
            val res = exporter.exportProjectToMp4(
                project = doc,
                resolution = resolution,
                fps = 30,
                onProgress = { prog -> _exportState.value = ExportState.Exporting(prog) }
            )
            res.onSuccess { completed ->
                _exportState.value = completed
            }.onFailure { err ->
                _exportState.value = ExportState.Failed(err.message ?: "Erreur d'export.")
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _exportState.value = ExportState.Idle
    }

    fun saveExportedToGallery() {
        val state = _exportState.value as? ExportState.Completed ?: return
        val name = _currentProject.value?.name ?: "QuranCut"
        viewModelScope.launch {
            val res = exporter.saveVideoToGallery(state.file, "${name}_${System.currentTimeMillis()}")
            res.onSuccess { uri ->
                _exportState.value = state.copy(galleryUri = uri)
                _statusBanner.value = "Vidéo enregistrée dans la galerie (Movies/QuranCut)."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Impossible d'enregistrer dans la galerie."
            }
        }
    }

    fun buildShareVideoIntent(): Intent? {
        val state = _exportState.value as? ExportState.Completed ?: return null
        return exporter.buildShareVideoIntent(state.shareUri)
    }

    // -------------------------------------------------------------------------
    // PARTIE 10 : Bibliothèque personnelle & Sauvegarde complète
    // -------------------------------------------------------------------------

    fun addToPersonalLibrary(uri: Uri, category: LibraryCategory) {
        viewModelScope.launch {
            persistUriPermission(uri)
            val name = queryDisplayName(uri) ?: category.label
            val storedUri = if (category == LibraryCategory.POLICES) {
                copyFontToInternalStorage(uri) ?: uri.toString()
            } else {
                uri.toString()
            }
            repository.addLibraryItem(name, storedUri, category)
            _statusBanner.value = "Ajouté à la bibliothèque (${category.label})."
        }
    }

    private suspend fun copyFontToInternalStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(getApplication<Application>().filesDir, "custom_fonts").apply { mkdirs() }
            val fileName = "font_${UUID.randomUUID()}.ttf"
            val outFile = File(dir, fileName)
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { inp ->
                outFile.outputStream().use { out -> inp.copyTo(out) }
            } ?: return@withContext null
            "libfont:$fileName"
        }.getOrNull()
    }

    fun importLibraryItemIntoProject(item: LibraryItemEntity) {
        val uri = Uri.parse(item.uriString)
        when (item.category) {
            LibraryCategory.VIDEOS_AMBIANCE.name -> importVisualMedia(uri, isImage = false)
            LibraryCategory.MUSIQUE.name -> importAudioMedia(uri, AudioTrackRole.MUSIQUE)
            LibraryCategory.EFFETS_SONORES.name -> importAudioMedia(uri, AudioTrackRole.EFFETS)
            else -> _statusBanner.value = "Police « ${item.displayName} » disponible dans Texte et Sous-titres."
        }
    }

    fun toggleLibraryFavorite(item: LibraryItemEntity) {
        viewModelScope.launch {
            repository.toggleLibraryFavorite(item.id, !item.isFavorite)
        }
    }

    fun deleteLibraryItem(id: String) {
        viewModelScope.launch {
            val target = libraryItems.value.firstOrNull { it.id == id }
            if (target != null && target.uriString.startsWith("libfont:")) {
                val fileName = target.uriString.removePrefix("libfont:")
                runCatching {
                    File(File(getApplication<Application>().filesDir, "custom_fonts"), fileName).delete()
                }
            }
            repository.deleteLibraryItem(id)
        }
    }

    fun buildProjectBackupShareIntent(project: ProjectDocument): Intent {
        val json = repository.exportProjectToJson(project)
        return backupManager.createShareBackupIntent(project.name, json)
    }

    fun importProjectBackupUri(uri: Uri) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
            }
            if (content == null) {
                _statusBanner.value = "Impossible de lire le fichier de sauvegarde."
                return@launch
            }
            repository.importProjectFromJson(content)
                .onSuccess { imported ->
                    _statusBanner.value = "Projet « ${imported.name} » restauré."
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Sauvegarde invalide."
                }
        }
    }

    private fun persistUriPermission(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
        frameProvider.release()
    }
}
