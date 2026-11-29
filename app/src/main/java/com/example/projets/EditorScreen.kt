package com.example.projets

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.LibraryItemEntity
import com.example.data.model.ProjectDocument
import com.example.export.ExportState
import com.example.legendes.WordGroup
import com.example.rendu.MediaFrameProvider
import com.example.rendu.SharedCanvasRenderer
import com.example.timeline.TimelineEditor
import com.example.timeline.TimelineSelection
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.SoftGold
import com.example.ui.theme.StatusValidGreen
import com.example.ui.theme.StatusVerifyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

/**
 * Écran d'édition principal (format portrait, mobile d'abord) en trois zones :
 * 1. En haut : Aperçu vidéo Canvas partagé + contrôles lecteur + Annuler/Rétablir toujours visibles ;
 * 2. Au milieu : Timeline multipistes tactile ;
 * 3. En bas : Barre d'outils défilante horizontalement.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    project: ProjectDocument,
    libraryItems: List<LibraryItemEntity>,
    wordGroupsByEvent: Map<String, List<WordGroup>>,
    playheadSec: Double,
    isPlaying: Boolean,
    selection: TimelineSelection,
    canUndo: Boolean,
    canRedo: Boolean,
    statusBanner: String?,
    exportState: ExportState,
    aiState: AiSubtitleUiState,
    renderer: SharedCanvasRenderer,
    frameProvider: MediaFrameProvider,
    viewModel: EditorViewModel,
    onBackToHome: () -> Unit,
    onOpenVerify: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(EditorToolTab.NONE) }
    val cachedSurahs by viewModel.cachedSurahs.collectAsStateWithLifecycle()
    val roomSyncedTimings by viewModel.roomSyncedTimings.collectAsStateWithLifecycle()
    val isDownloadingSurah by viewModel.isDownloadingSurah.collectAsStateWithLifecycle()

    BackHandler {
        if (activeTab != EditorToolTab.NONE) {
            activeTab = EditorToolTab.NONE
        } else {
            viewModel.pausePlayback()
            onBackToHome()
        }
    }

    // Garder l'écran allumé pendant l'export vidéo (Partie 6)
    DisposableEffect(exportState is ExportState.Exporting) {
        val window = (context as? Activity)?.window
        if (exportState is ExportState.Exporting) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusBanner)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.pausePlayback()
                            onBackToHome()
                        },
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Accueil", tint = Color.White)
                    }
                },
                title = {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    // Annuler / Rétablir toujours visibles (Partie 3)
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = canUndo,
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Annuler",
                            tint = if (canUndo) BurnishedGold else TextMuted
                        )
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = canRedo,
                        modifier = Modifier.testTag("redo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Rétablir",
                            tint = if (canRedo) BurnishedGold else TextMuted
                        )
                    }
                    IconButton(
                        onClick = { activeTab = EditorToolTab.REGLAGES },
                        modifier = Modifier.testTag("project_settings_button")
                    ) {
                        Icon(Icons.Default.AspectRatio, contentDescription = "Format vidéo", tint = Color.White)
                    }
                    if (project.quranEvents.isNotEmpty()) {
                        IconButton(
                            onClick = onOpenVerify,
                            modifier = Modifier.testTag("top_verify_button")
                        ) {
                            Icon(
                                Icons.Default.VerifiedUser,
                                contentDescription = "Vérifier les légendes",
                                tint = if (project.hasPendingVerification) StatusVerifyOrange else StatusValidGreen
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // ZONE 1 : Aperçu vidéo Canvas unique + Contrôles du lecteur
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.47f)
                    .background(ObsidianBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val ratioFloat = project.aspectRatio.width.toFloat() / project.aspectRatio.height.toFloat()
                val previewModifier = Modifier
                    .aspectRatio(ratioFloat)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                    .pointerInput(selection) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / size.width.toFloat().coerceAtLeast(1f)
                            val dy = dragAmount.y / size.height.toFloat().coerceAtLeast(1f)
                            when (selection) {
                                is TimelineSelection.TextOverlay -> viewModel.updateTextOverlay(selection.clipId) {
                                    it.copy(
                                        xPercent = (it.xPercent + dx).coerceIn(0.1f, 0.9f),
                                        yPercent = (it.yPercent + dy).coerceIn(0.1f, 0.9f)
                                    )
                                }
                                is TimelineSelection.Sticker -> viewModel.updateSticker(selection.clipId) {
                                    it.copy(
                                        xPercent = (it.xPercent + dx).coerceIn(0.05f, 0.95f),
                                        yPercent = (it.yPercent + dy).coerceIn(0.05f, 0.95f)
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }

                Canvas(modifier = previewModifier) {
                    drawIntoCanvas { composeCanvas ->
                        renderer.renderFrame(
                            canvas = composeCanvas.nativeCanvas,
                            width = size.width.toInt(),
                            height = size.height.toInt(),
                            timeSec = playheadSec,
                            project = project,
                            wordGroupsByEvent = wordGroupsByEvent,
                            frameProvider = frameProvider,
                            isExport = false
                        )
                    }
                }
            }

            // Barre de transport du lecteur
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.jumpToStart() },
                    modifier = Modifier.size(44.dp).testTag("player_jump_start")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Aller au début", tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = { viewModel.togglePlayback() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(BurnishedGold)
                        .testTag("player_play_pause")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Lecture",
                        tint = ObsidianBg
                    )
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = { viewModel.stepForwardOneFrame() },
                    modifier = Modifier.size(44.dp).testTag("player_step_frame")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Avancer d'une image", tint = Color.White)
                }
            }

            // ZONE 2 : Timeline multipistes
            TimelineEditor(
                project = project,
                playheadSec = playheadSec,
                selection = selection,
                onSeek = { viewModel.seekTo(it) },
                onSelect = { viewModel.selectElement(it) },
                onDragStartRecordUndo = { viewModel.recordUndoCheckpoint() },
                onMoveVideoClip = { id, start -> viewModel.moveVideoClip(id, start) },
                onTrimVideoClip = { id, start, dur -> viewModel.trimVideoClip(id, start, dur) },
                onMoveAudioClip = { id, start -> viewModel.moveAudioClip(id, start) },
                onTrimAudioClip = { id, start, dur -> viewModel.trimAudioClip(id, start, dur) },
                onMoveTextOverlay = { id, start -> viewModel.moveTextOverlay(id, start) },
                onMoveSticker = { id, start -> viewModel.moveSticker(id, start) },
                modifier = Modifier.weight(0.38f)
            )

            // ZONE 3 : Barre d'outils inférieure défilante horizontalement (boutons >= 44 px / 48 dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurfaceVariant)
                    .border(1.dp, ObsidianBorder)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolbarButton("Médias", Icons.Default.Movie, tag = "tool_medias") { activeTab = EditorToolTab.MEDIAS }
                ToolbarButton("Découper", Icons.Default.ContentCut, tag = "tool_split") { activeTab = EditorToolTab.DECOUPER }
                ToolbarButton("Légendes Coran", Icons.Default.MenuBook, highlight = true, tag = "tool_quran_legends") {
                    activeTab = EditorToolTab.LEGENDES_CORAN
                }
                if (project.quranEvents.isNotEmpty()) {
                    ToolbarButton(
                        label = "Vérifier",
                        icon = Icons.Default.VerifiedUser,
                        badgeColor = if (project.hasPendingVerification) StatusVerifyOrange else StatusValidGreen,
                        tag = "tool_verify"
                    ) { onOpenVerify() }
                }
                ToolbarButton("Texte", Icons.Default.TextFields, tag = "tool_text") { activeTab = EditorToolTab.TEXTE }
                ToolbarButton("Filtres", Icons.Default.FilterVintage, tag = "tool_filters") { activeTab = EditorToolTab.FILTRES }
                ToolbarButton("Effets", Icons.Default.Tune, tag = "tool_effects") { activeTab = EditorToolTab.EFFETS }
                ToolbarButton("Stickers", Icons.Default.EmojiEmotions, tag = "tool_stickers") { activeTab = EditorToolTab.STICKERS }
                ToolbarButton("Audio", Icons.Default.Audiotrack, tag = "tool_audio") { activeTab = EditorToolTab.AUDIO }
                ToolbarButton("Sous-titres", Icons.Default.Subtitles, tag = "tool_auto_subtitles") {
                    activeTab = EditorToolTab.SOUS_TITRES_AUTO
                }
                ToolbarButton(
                    label = "Exporter",
                    icon = Icons.Default.Publish,
                    highlight = !project.hasPendingVerification,
                    badgeColor = if (project.hasPendingVerification) StatusVerifyOrange else null,
                    tag = "tool_export"
                ) { activeTab = EditorToolTab.EXPORTER }
            }
        }
    }

    EditorToolBottomSheet(
        activeTab = activeTab,
        project = project,
        libraryItems = libraryItems,
        cachedSurahs = cachedSurahs,
        roomSyncedEventsCount = roomSyncedTimings.size,
        roomSyncedWordsCount = roomSyncedTimings.sumOf { it.mots.size },
        isDownloadingSurah = isDownloadingSurah,
        playheadSec = playheadSec,
        selection = selection,
        exportState = exportState,
        aiState = aiState,
        onDismiss = { activeTab = EditorToolTab.NONE },
        onImportVisual = { uri, isImg -> viewModel.importVisualMedia(uri, isImg) },
        onImportAudio = { uri, role -> viewModel.importAudioMedia(uri, role) },
        onImportFromLibrary = { item -> viewModel.importLibraryItemIntoProject(item) },
        onImportAnalyseJson = { uri -> viewModel.importAnalyseJsonUri(uri) },
        onDownloadSurah = { surah -> viewModel.downloadSurahOffline(surah) },
        onImportSticker = { uri -> viewModel.addSticker(uri) },
        onOpenVerify = onOpenVerify,
        onSplit = { viewModel.splitSelectedAtPlayhead() },
        onDuplicate = { viewModel.duplicateSelected() },
        onDelete = { viewModel.deleteSelected() },
        onUpdateVideoClip = { viewModel.updateSelectedVideoClip(it) },
        onUpdateAudioClip = { viewModel.updateSelectedAudioClip(it) },
        onSetSelectedSpeed = { viewModel.setSelectedClipSpeed(it) },
        onDetachAudioFromVideo = { viewModel.detachAudioFromSelectedVideo() },
        onUpdateLegendStyle = { viewModel.updateLegendStyle(it) },
        onAddFreeText = { txt, font, col, anim -> viewModel.addFreeText(txt, font, col, anim) },
        onUpdateTextOverlay = { id, fn -> viewModel.updateTextOverlay(id, fn) },
        onUpdateSticker = { id, fn -> viewModel.updateSticker(id, fn) },
        onSetFilter = { preset, intensity, clipOnly ->
            if (clipOnly) {
                viewModel.updateSelectedVideoClip { it.copy(filterPreset = preset, filterIntensity = intensity) }
            } else {
                viewModel.setGlobalFilter(preset, intensity)
            }
        },
        onSetEffect = { preset, intensity, clipOnly ->
            if (clipOnly) {
                viewModel.updateSelectedVideoClip { it.copy(effectPreset = preset, effectIntensity = intensity) }
            } else {
                viewModel.setGlobalEffect(preset, intensity)
            }
        },
        onUpdateAudioProcessing = { viewModel.updateAudioProcessing(it) },
        onGenerateAutoSubtitles = { uri, lang -> viewModel.generateAutoSubtitles(uri, lang) },
        onTranslateAutoSubtitles = { lang -> viewModel.translateAutoSubtitles(lang) },
        onUpdateAutoSubtitle = { id, fn -> viewModel.updateAutoSubtitle(id, fn) },
        onSplitAutoSubtitle = { id -> viewModel.splitAutoSubtitle(id) },
        onMergeAutoSubtitle = { id -> viewModel.mergeAutoSubtitleWithNext(id) },
        onShiftAutoSubtitleTiming = { id, ds, de -> viewModel.shiftAutoSubtitleTiming(id, ds, de) },
        onAddManualAutoSubtitle = { txt -> viewModel.addManualAutoSubtitle(txt) },
        onDeleteAutoSubtitle = { id -> viewModel.deleteAutoSubtitle(id) },
        onFindReplaceSubtitles = { f, r -> viewModel.findAndReplaceSubtitles(f, r) },
        onUpdateAutoSubtitleStyle = { viewModel.updateAutoSubtitleStyle(it) },
        onClearAiState = { viewModel.clearAiStatus() },
        onStartExport = { res -> viewModel.startExport(res) },
        onCancelExport = { viewModel.cancelExport() },
        onSaveToGallery = { viewModel.saveExportedToGallery() },
        onShareExported = {
            viewModel.buildShareVideoIntent()?.let { context.startActivity(it) }
        },
        onSetAspectRatio = { preset -> viewModel.setAspectRatio(preset) },
        onRenameProject = { newName -> viewModel.renameCurrentProject(newName) }
    )
}

@Composable
private fun ToolbarButton(
    label: String,
    icon: ImageVector,
    highlight: Boolean = false,
    badgeColor: Color? = null,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) BurnishedGold.copy(alpha = 0.16f) else ObsidianCardElevated)
            .border(
                width = 1.dp,
                color = badgeColor ?: if (highlight) BurnishedGold.copy(alpha = 0.6f) else ObsidianBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = badgeColor ?: if (highlight) BurnishedGold else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (highlight) SoftGold else TextSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
