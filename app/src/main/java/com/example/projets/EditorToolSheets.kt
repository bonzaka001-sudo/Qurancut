package com.example.projets

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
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
import com.example.data.model.StickerOverlayClip
import com.example.data.model.TextAnimationType
import com.example.data.model.TextOverlayClip
import com.example.data.model.VideoClip
import com.example.export.ExportResolution
import com.example.export.ExportState
import com.example.timeline.TimelineSelection
import com.example.timeline.formatSeconds
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SoftGold
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusValidGreen
import com.example.ui.theme.StatusVerifyOrange
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

enum class EditorToolTab {
    NONE,
    MEDIAS,
    DECOUPER,
    LEGENDES_CORAN,
    TEXTE,
    FILTRES,
    EFFETS,
    STICKERS,
    AUDIO,
    SOUS_TITRES_AUTO,
    EXPORTER,
    REGLAGES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorToolBottomSheet(
    activeTab: EditorToolTab,
    project: ProjectDocument,
    libraryItems: List<LibraryItemEntity>,
    cachedSurahs: List<SurahEntity>,
    roomSyncedEventsCount: Int,
    roomSyncedWordsCount: Int,
    isDownloadingSurah: Boolean,
    playheadSec: Double,
    selection: TimelineSelection,
    exportState: ExportState,
    aiState: AiSubtitleUiState,
    onDismiss: () -> Unit,
    onImportVisual: (Uri, Boolean) -> Unit,
    onImportAudio: (Uri, AudioTrackRole) -> Unit,
    onImportFromLibrary: (LibraryItemEntity) -> Unit,
    onImportAnalyseJson: (Uri) -> Unit,
    onDownloadSurah: (Int) -> Unit,
    onImportSticker: (Uri) -> Unit,
    onOpenVerify: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUpdateVideoClip: ((VideoClip) -> VideoClip) -> Unit,
    onUpdateAudioClip: ((AudioClip) -> AudioClip) -> Unit,
    onSetSelectedSpeed: (Float) -> Unit,
    onDetachAudioFromVideo: () -> Unit,
    onUpdateLegendStyle: ((LegendStyleSettings) -> LegendStyleSettings) -> Unit,
    onAddFreeText: (String, String, Long, TextAnimationType) -> Unit,
    onUpdateTextOverlay: (String, (TextOverlayClip) -> TextOverlayClip) -> Unit,
    onUpdateSticker: (String, (StickerOverlayClip) -> StickerOverlayClip) -> Unit,
    onSetFilter: (FilterPreset, Float, Boolean) -> Unit,
    onSetEffect: (EffectPreset, Float, Boolean) -> Unit,
    onUpdateAudioProcessing: ((AudioProcessingSettings) -> AudioProcessingSettings) -> Unit,
    onGenerateAutoSubtitles: (Uri, String) -> Unit,
    onTranslateAutoSubtitles: (String) -> Unit,
    onUpdateAutoSubtitle: (String, (AutoSubtitleClip) -> AutoSubtitleClip) -> Unit,
    onSplitAutoSubtitle: (String) -> Unit,
    onMergeAutoSubtitle: (String) -> Unit,
    onShiftAutoSubtitleTiming: (String, Double, Double) -> Unit,
    onAddManualAutoSubtitle: (String) -> Unit,
    onDeleteAutoSubtitle: (String) -> Unit,
    onFindReplaceSubtitles: (String, String) -> Unit,
    onUpdateAutoSubtitleStyle: ((AutoSubtitleStyle) -> AutoSubtitleStyle) -> Unit,
    onClearAiState: () -> Unit,
    onStartExport: (ExportResolution) -> Unit,
    onCancelExport: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShareExported: () -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onRenameProject: (String) -> Unit
) {
    if (activeTab == EditorToolTab.NONE) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                EditorToolTab.MEDIAS -> MediasSheetContent(
                    libraryItems = libraryItems,
                    onImportVisual = onImportVisual,
                    onImportAudio = onImportAudio,
                    onImportFromLibrary = onImportFromLibrary,
                    onDismiss = onDismiss
                )
                EditorToolTab.DECOUPER -> MontageToolsSheetContent(
                    project = project,
                    selection = selection,
                    onSplit = onSplit,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                    onUpdateVideoClip = onUpdateVideoClip,
                    onUpdateAudioClip = onUpdateAudioClip,
                    onSetSelectedSpeed = onSetSelectedSpeed,
                    onDetachAudioFromVideo = onDetachAudioFromVideo
                )
                EditorToolTab.LEGENDES_CORAN -> QuranLegendsSheetContent(
                    project = project,
                    cachedSurahs = cachedSurahs,
                    roomSyncedEventsCount = roomSyncedEventsCount,
                    roomSyncedWordsCount = roomSyncedWordsCount,
                    isDownloadingSurah = isDownloadingSurah,
                    onImportAnalyseJson = onImportAnalyseJson,
                    onDownloadSurah = onDownloadSurah,
                    onUpdateLegendStyle = onUpdateLegendStyle,
                    onOpenVerify = {
                        onDismiss()
                        onOpenVerify()
                    }
                )
                EditorToolTab.TEXTE -> FreeTextSheetContent(
                    project = project,
                    libraryItems = libraryItems,
                    selection = selection,
                    onAddFreeText = { txt, font, col, anim ->
                        onAddFreeText(txt, font, col, anim)
                        onDismiss()
                    },
                    onUpdateTextOverlay = onUpdateTextOverlay,
                    onDelete = onDelete
                )
                EditorToolTab.FILTRES -> FiltersSheetContent(
                    project = project,
                    selection = selection,
                    onSetFilter = onSetFilter
                )
                EditorToolTab.EFFETS -> EffectsSheetContent(
                    project = project,
                    selection = selection,
                    onSetEffect = onSetEffect
                )
                EditorToolTab.STICKERS -> StickersSheetContent(
                    project = project,
                    playheadSec = playheadSec,
                    selection = selection,
                    onImportSticker = onImportSticker,
                    onUpdateSticker = onUpdateSticker,
                    onDelete = onDelete
                )
                EditorToolTab.AUDIO -> AudioDspSheetContent(
                    project = project,
                    selection = selection,
                    onImportAudio = onImportAudio,
                    onUpdateAudioClip = onUpdateAudioClip,
                    onUpdateAudioProcessing = onUpdateAudioProcessing
                )
                EditorToolTab.SOUS_TITRES_AUTO -> AutoSubtitlesSheetContent(
                    project = project,
                    libraryItems = libraryItems,
                    aiState = aiState,
                    onGenerate = onGenerateAutoSubtitles,
                    onTranslate = onTranslateAutoSubtitles,
                    onUpdateSubtitle = onUpdateAutoSubtitle,
                    onSplitSubtitle = onSplitAutoSubtitle,
                    onMergeSubtitle = onMergeAutoSubtitle,
                    onShiftSubtitleTiming = onShiftAutoSubtitleTiming,
                    onAddManualSubtitle = onAddManualAutoSubtitle,
                    onDeleteSubtitle = onDeleteAutoSubtitle,
                    onFindReplace = onFindReplaceSubtitles,
                    onUpdateStyle = onUpdateAutoSubtitleStyle,
                    onClearAiState = onClearAiState
                )
                EditorToolTab.EXPORTER -> ExportSheetContent(
                    project = project,
                    exportState = exportState,
                    onOpenVerify = {
                        onDismiss()
                        onOpenVerify()
                    },
                    onStartExport = onStartExport,
                    onCancelExport = onCancelExport,
                    onSaveToGallery = onSaveToGallery,
                    onShareExported = onShareExported
                )
                EditorToolTab.REGLAGES -> ProjectSettingsSheetContent(
                    project = project,
                    onSetAspectRatio = onSetAspectRatio,
                    onRenameProject = onRenameProject
                )
                EditorToolTab.NONE -> Unit
            }
        }
    }
}

@Composable
private fun MediasSheetContent(
    libraryItems: List<LibraryItemEntity>,
    onImportVisual: (Uri, Boolean) -> Unit,
    onImportAudio: (Uri, AudioTrackRole) -> Unit,
    onImportFromLibrary: (LibraryItemEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            onImportVisual(it, false)
            onDismiss()
        }
    }
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            onImportVisual(it, true)
            onDismiss()
        }
    }
    var pendingRole by remember { mutableStateOf(AudioTrackRole.RECITATION) }
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            onImportAudio(it, pendingRole)
            onDismiss()
        }
    }

    Text("Importer des médias locaux", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
    Text(
        "Aucun téléversement externe : tout reste stocké localement sur votre téléphone.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
            modifier = Modifier.weight(1f).height(48.dp).testTag("import_video_button")
        ) {
            Icon(Icons.Default.Movie, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Vidéo", fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            colors = ButtonDefaults.buttonColors(containerColor = ObsidianCardElevated, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(48.dp).testTag("import_image_button")
        ) {
            Icon(Icons.Default.Image, contentDescription = null, tint = BurnishedGold)
            Spacer(Modifier.width(6.dp))
            Text("Image")
        }
    }

    HorizontalDivider(color = ObsidianBorder)
    Text("Importer un fichier audio :", style = MaterialTheme.typography.labelMedium, color = SoftGold)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AudioTrackRole.entries.forEach { role ->
            OutlinedButton(
                onClick = {
                    pendingRole = role
                    audioPicker.launch(arrayOf("audio/*"))
                },
                modifier = Modifier.height(46.dp)
            ) {
                Icon(Icons.Default.Audiotrack, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(role.label, color = Color.White)
            }
        }
    }

    val mediaLibItems = libraryItems.filter {
        it.category == LibraryCategory.VIDEOS_AMBIANCE.name ||
            it.category == LibraryCategory.MUSIQUE.name ||
            it.category == LibraryCategory.EFFETS_SONORES.name
    }
    if (mediaLibItems.isNotEmpty()) {
        HorizontalDivider(color = ObsidianBorder)
        Text("Depuis ma bibliothèque personnelle :", style = MaterialTheme.typography.labelMedium, color = SoftGold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            mediaLibItems.forEach { item ->
                OutlinedButton(
                    onClick = {
                        onImportFromLibrary(item)
                        onDismiss()
                    },
                    modifier = Modifier.height(46.dp)
                ) {
                    Text(item.displayName, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ProjectSettingsSheetContent(
    project: ProjectDocument,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onRenameProject: (String) -> Unit
) {
    var nameDraft by remember(project.id, project.name) { mutableStateOf(project.name) }

    Text("Réglages du projet", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
    Text(
        "Durée totale : ${formatSeconds(project.totalDurationSec)} • ${project.videoClips.size} médias • ${project.quranEvents.size} versets",
        style = MaterialTheme.typography.labelMedium,
        color = SoftGold
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = nameDraft,
            onValueChange = { nameDraft = it },
            label = { Text("Nom du projet") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = { onRenameProject(nameDraft) },
            enabled = nameDraft.isNotBlank() && nameDraft.trim() != project.name,
            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
            modifier = Modifier.height(52.dp)
        ) {
            Text("Renommer", fontWeight = FontWeight.Bold)
        }
    }

    HorizontalDivider(color = ObsidianBorder)
    Text("Ratio de l'image :", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
    AspectRatioPreset.entries.forEach { preset ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (project.aspectRatio == preset) BurnishedGold.copy(alpha = 0.2f) else ObsidianCardElevated)
                .border(1.dp, if (project.aspectRatio == preset) BurnishedGold else ObsidianBorder, RoundedCornerShape(10.dp))
                .clickable { onSetAspectRatio(preset) }
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(preset.label, color = Color.White, fontWeight = FontWeight.Medium)
            Text("${preset.width} × ${preset.height}", color = SoftGold)
        }
    }
}

@Composable
private fun MontageToolsSheetContent(
    project: ProjectDocument,
    selection: TimelineSelection,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUpdateVideoClip: ((VideoClip) -> VideoClip) -> Unit,
    onUpdateAudioClip: ((AudioClip) -> AudioClip) -> Unit,
    onSetSelectedSpeed: (Float) -> Unit,
    onDetachAudioFromVideo: () -> Unit
) {
    Text("Outils de montage", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSplit, modifier = Modifier.weight(1f).height(48.dp).testTag("split_clip_button")) {
            Icon(Icons.Default.ContentCut, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Scinder", color = Color.White)
        }
        OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f).height(48.dp).testTag("duplicate_clip_button")) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Dupliquer", color = Color.White)
        }
        OutlinedButton(onClick = onDelete, modifier = Modifier.height(48.dp).testTag("delete_clip_button")) {
            Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = StatusErrorRed)
        }
    }

    val selectedVideo = (selection as? TimelineSelection.Video)?.let { s ->
        project.videoClips.firstOrNull { it.id == s.clipId }
    }
    val selectedAudio = (selection as? TimelineSelection.Audio)?.let { s ->
        project.audioClips.firstOrNull { it.id == s.clipId }
    }

    if (selectedVideo != null) {
        Text("Clip vidéo/image : ${selectedVideo.displayName}", color = SoftGold, style = MaterialTheme.typography.labelMedium)

        if (selectedVideo.isImage) {
            Text("Durée de l'image : ${"%.1f".format(selectedVideo.durationSec)} s", color = TextSecondary)
            Slider(
                value = selectedVideo.durationSec.toFloat().coerceIn(1f, 30f),
                onValueChange = { dur -> onUpdateVideoClip { it.copy(durationSec = dur.toDouble()) } },
                valueRange = 1f..30f
            )
        } else {
            Text("Vitesse : ${"%.2f".format(selectedVideo.speed)}×", color = TextSecondary)
            Slider(
                value = selectedVideo.speed,
                onValueChange = { spd -> onSetSelectedSpeed((spd * 4).roundToInt() / 4f) },
                valueRange = 0.25f..4.0f
            )
            Text("Volume : ${(selectedVideo.volume * 100).toInt()}%", color = TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = selectedVideo.volume,
                    onValueChange = { vol -> onUpdateVideoClip { it.copy(volume = vol) } },
                    valueRange = 0f..2f,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onUpdateVideoClip { it.copy(isMuted = !it.isMuted) } }) {
                    Icon(
                        if (selectedVideo.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Sourdine",
                        tint = if (selectedVideo.isMuted) StatusErrorRed else BurnishedGold
                    )
                }
            }
            OutlinedButton(
                onClick = onDetachAudioFromVideo,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Audiotrack, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Détacher l'audio vers la piste Voix", color = Color.White)
            }
        }

        Text("Fondu enchaîné : ${"%.2f".format(selectedVideo.transitionFadeSec)} s", color = TextSecondary)
        Slider(
            value = selectedVideo.transitionFadeSec,
            onValueChange = { fade -> onUpdateVideoClip { it.copy(transitionFadeSec = fade) } },
            valueRange = 0f..1f
        )

        Text("Recadrage / Zoom : ${"%.2f".format(selectedVideo.zoom)}×", color = TextSecondary)
        Slider(
            value = selectedVideo.zoom,
            onValueChange = { z -> onUpdateVideoClip { it.copy(zoom = z) } },
            valueRange = 1f..3f
        )

        Text("Décalage horizontal / vertical (Pan X / Y)", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(
                value = selectedVideo.panX,
                onValueChange = { x -> onUpdateVideoClip { it.copy(panX = x) } },
                valueRange = -1f..1f,
                modifier = Modifier.weight(1f)
            )
            Slider(
                value = selectedVideo.panY,
                onValueChange = { y -> onUpdateVideoClip { it.copy(panY = y) } },
                valueRange = -1f..1f,
                modifier = Modifier.weight(1f)
            )
        }
        if (selectedVideo.zoom > 1.01f || selectedVideo.panX != 0f || selectedVideo.panY != 0f) {
            OutlinedButton(
                onClick = { onUpdateVideoClip { it.copy(zoom = 1f, panX = 0f, panY = 0f) } },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Réinitialiser cadrage", color = SoftGold)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onUpdateVideoClip { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) } },
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Default.RotateRight, contentDescription = null, tint = BurnishedGold)
                Spacer(Modifier.width(4.dp))
                Text("Rotation (${selectedVideo.rotationDeg}°)", color = Color.White)
            }
            OutlinedButton(
                onClick = { onUpdateVideoClip { it.copy(mirrorH = !it.mirrorH) } },
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Default.Flip, contentDescription = null, tint = BurnishedGold)
                Spacer(Modifier.width(4.dp))
                Text(if (selectedVideo.mirrorH) "Miroir ON" else "Miroir", color = Color.White)
            }
        }
    } else if (selectedAudio != null) {
        Text("Clip audio : ${selectedAudio.displayName}", color = SoftGold, style = MaterialTheme.typography.labelMedium)
        Text("Vitesse : ${"%.2f".format(selectedAudio.speed)}×", color = TextSecondary)
        Slider(
            value = selectedAudio.speed,
            onValueChange = { spd -> onSetSelectedSpeed((spd * 4).roundToInt() / 4f) },
            valueRange = 0.25f..4.0f
        )
        Text("Volume : ${(selectedAudio.volume * 100).toInt()}%", color = TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = selectedAudio.volume,
                onValueChange = { vol -> onUpdateAudioClip { it.copy(volume = vol) } },
                valueRange = 0f..2f,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onUpdateAudioClip { it.copy(isMuted = !it.isMuted) } }) {
                Icon(
                    if (selectedAudio.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = "Sourdine",
                    tint = if (selectedAudio.isMuted) StatusErrorRed else BurnishedGold
                )
            }
        }
    } else {
        Text("Touchez un clip sur la timeline pour modifier sa vitesse, son volume, sa rotation ou le découper.", color = TextSecondary)
    }
}

@Composable
private fun QuranLegendsSheetContent(
    project: ProjectDocument,
    cachedSurahs: List<SurahEntity>,
    roomSyncedEventsCount: Int,
    roomSyncedWordsCount: Int,
    isDownloadingSurah: Boolean,
    onImportAnalyseJson: (Uri) -> Unit,
    onDownloadSurah: (Int) -> Unit,
    onUpdateLegendStyle: ((LegendStyleSettings) -> LegendStyleSettings) -> Unit,
    onOpenVerify: () -> Unit
) {
    val jsonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportAnalyseJson) }
    var surahInput by remember { mutableStateOf("1") }

    Text("Légendes coraniques (Amiri Quran)", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { jsonPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
            colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
            modifier = Modifier.weight(1f).height(48.dp).testTag("import_analyse_json_button")
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Importer l'analyse", fontWeight = FontWeight.Bold)
        }

        if (project.quranEvents.isNotEmpty()) {
            OutlinedButton(
                onClick = onOpenVerify,
                modifier = Modifier.height(48.dp).testTag("open_verify_from_sheet")
            ) {
                Text(
                    if (project.hasPendingVerification) "Vérifier !" else "Vérifié ✓",
                    color = if (project.hasPendingVerification) StatusVerifyOrange else StatusValidGreen
                )
            }
        }
    }

    HorizontalDivider(color = ObsidianBorder)
    Text("Base locale Room (Uthmani & Sync)", style = MaterialTheme.typography.labelMedium, color = SoftGold)
    Text(
        "Synchronisation sous-titres : $roomSyncedEventsCount versets • $roomSyncedWordsCount mots indexés",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = surahInput,
            onValueChange = { v -> surahInput = v.filter { it.isDigit() }.take(3) },
            label = { Text("Sourate (1-114)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.42f).testTag("room_surah_number_input")
        )
        Button(
            onClick = {
                surahInput.toIntOrNull()?.takeIf { it in 1..114 }?.let(onDownloadSurah)
            },
            enabled = !isDownloadingSurah && (surahInput.toIntOrNull() in 1..114),
            colors = ButtonDefaults.buttonColors(containerColor = ObsidianCardElevated, contentColor = BurnishedGold),
            modifier = Modifier.weight(0.58f).height(52.dp).testTag("download_surah_room_button")
        ) {
            if (isDownloadingSurah) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = BurnishedGold, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Download, contentDescription = null, tint = BurnishedGold)
            }
            Spacer(Modifier.width(6.dp))
            Text("Mettre en cache", maxLines = 1)
        }
    }
    if (cachedSurahs.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            cachedSurahs.forEach { surah ->
                FilterChip(
                    selected = surah.isFullSurahCached,
                    onClick = { surahInput = surah.surahNumber.toString() },
                    label = {
                        val badge = if (surah.isFullSurahCached) "✓" else "partiel"
                        Text("S.${surah.surahNumber} ${surah.englishName} ($badge)")
                    }
                )
            }
        }
    }

    val style = project.legendStyle
    HorizontalDivider(color = ObsidianBorder)
    Text("Options d'affichage (désactivées par défaut)", style = MaterialTheme.typography.labelMedium, color = SoftGold)

    SwitchRow("Titre (Sourate et verset en haut)", style.showTitle) { checked ->
        onUpdateLegendStyle { it.copy(showTitle = checked) }
    }
    SwitchRow("Traduction française en bas", style.showTranslation) { checked ->
        onUpdateLegendStyle { it.copy(showTranslation = checked) }
    }
    SwitchRow("Surbrillance mot par mot (doré)", style.highlightWordByWord) { checked ->
        onUpdateLegendStyle { it.copy(highlightWordByWord = checked) }
    }
    SwitchRow("Ombre légère", style.shadowEnabled) { checked ->
        onUpdateLegendStyle { it.copy(shadowEnabled = checked) }
    }

    Text("Taille du texte : ${(style.fontSizePercent * 100).toInt()} % de la largeur", color = TextSecondary)
    Slider(
        value = style.fontSizePercent,
        onValueChange = { v -> onUpdateLegendStyle { it.copy(fontSizePercent = v) } },
        valueRange = 0.035f..0.11f
    )

    Text("Position verticale : ${(style.verticalPositionPercent * 100).toInt()} %", color = TextSecondary)
    Slider(
        value = style.verticalPositionPercent,
        onValueChange = { v -> onUpdateLegendStyle { it.copy(verticalPositionPercent = v) } },
        valueRange = 0.18f..0.75f
    )

    Text("Durée du fondu : ${style.fadeDurationMs} ms", color = TextSecondary)
    Slider(
        value = style.fadeDurationMs.toFloat(),
        onValueChange = { v -> onUpdateLegendStyle { it.copy(fadeDurationMs = v.toInt()) } },
        valueRange = 0f..900f
    )

    Text("Couleur du texte :", color = TextSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(0xFFFFFFFFL, 0xFFF5E6C8L, 0xFFD4AF37L, 0xFFE2E8F0L).forEach { hex ->
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (style.textColorHex == hex) 3.dp else 1.dp,
                        color = if (style.textColorHex == hex) BurnishedGold else ObsidianBorder,
                        shape = CircleShape
                    )
                    .clickable { onUpdateLegendStyle { it.copy(textColorHex = hex) } }
            )
        }
    }

    if (style.highlightWordByWord) {
        Text("Couleur de surbrillance :", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0xFFD4AF37L, 0xFFFDE047L, 0xFF6EE7B7L, 0xFF93C5FDL).forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (style.highlightColorHex == hex) 3.dp else 1.dp,
                            color = if (style.highlightColorHex == hex) Color.White else ObsidianBorder,
                            shape = CircleShape
                        )
                        .clickable { onUpdateLegendStyle { it.copy(highlightColorHex = hex) } }
                )
            }
        }
    }
}

@Composable
private fun FreeTextSheetContent(
    project: ProjectDocument,
    libraryItems: List<LibraryItemEntity>,
    selection: TimelineSelection,
    onAddFreeText: (String, String, Long, TextAnimationType) -> Unit,
    onUpdateTextOverlay: (String, (TextOverlayClip) -> TextOverlayClip) -> Unit,
    onDelete: () -> Unit
) {
    val selectedText = (selection as? TimelineSelection.TextOverlay)?.let { sel ->
        project.textOverlays.firstOrNull { it.id == sel.clipId }
    }
    val fontOptions = remember(libraryItems) {
        val builtIn = listOf("PlusJakarta" to "PlusJakarta", "Inter" to "Inter", "Serif" to "Serif", "Monospace" to "Monospace")
        val custom = libraryItems
            .filter { it.category == LibraryCategory.POLICES.name && it.uriString.startsWith("libfont:") }
            .map { it.uriString to it.displayName }
        builtIn + custom
    }

    var text by remember { mutableStateOf("") }
    var fontName by remember { mutableStateOf("PlusJakarta") }
    var anim by remember { mutableStateOf(TextAnimationType.FONDU) }
    var colorHex by remember { mutableStateOf(0xFFFFFFFFL) }

    if (selectedText != null) {
        Text("Modifier le texte sélectionné", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
        OutlinedTextField(
            value = selectedText.text,
            onValueChange = { v -> onUpdateTextOverlay(selectedText.id) { it.copy(text = v) } },
            label = { Text("Contenu du texte") },
            modifier = Modifier.fillMaxWidth()
        )
        Text("Police :", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fontOptions.forEach { (value, label) ->
                FilterChip(
                    selected = selectedText.fontName == value,
                    onClick = { onUpdateTextOverlay(selectedText.id) { it.copy(fontName = value) } },
                    label = { Text(label) }
                )
            }
        }
        Text("Taille : ${(selectedText.fontSizePercent * 1000).roundToInt() / 10f} %", color = TextSecondary)
        Slider(
            value = selectedText.fontSizePercent,
            onValueChange = { s -> onUpdateTextOverlay(selectedText.id) { it.copy(fontSizePercent = s) } },
            valueRange = 0.025f..0.10f
        )
        Text("Contour : ${selectedText.strokeWidthPx.roundToInt()} px", color = TextSecondary)
        Slider(
            value = selectedText.strokeWidthPx,
            onValueChange = { w -> onUpdateTextOverlay(selectedText.id) { it.copy(strokeWidthPx = w) } },
            valueRange = 0f..10f
        )
        Text("Durée : ${"%.1f".format(selectedText.durationSec)} s", color = TextSecondary)
        Slider(
            value = selectedText.durationSec.toFloat().coerceIn(0.5f, 30f),
            onValueChange = { d -> onUpdateTextOverlay(selectedText.id) { it.copy(durationSec = d.toDouble()) } },
            valueRange = 0.5f..30f
        )
        Text("Animation :", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextAnimationType.entries.forEach { a ->
                FilterChip(
                    selected = selectedText.animation == a,
                    onClick = { onUpdateTextOverlay(selectedText.id) { it.copy(animation = a) } },
                    label = { Text(a.label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Couleur :", color = TextSecondary)
            listOf(0xFFFFFFFFL, 0xFFD4AF37L, 0xFF93C5FDL, 0xFFFCA5A5L).forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(2.dp, if (selectedText.colorHex == hex) BurnishedGold else ObsidianBorder, CircleShape)
                        .clickable { onUpdateTextOverlay(selectedText.id) { it.copy(colorHex = hex) } }
                )
            }
        }
        OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
            Text("Supprimer ce texte", color = StatusErrorRed)
        }
        HorizontalDivider(color = ObsidianBorder)
    }

    Text("Ajouter un texte libre", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
    Text(
        "Attention : cet outil ne doit jamais servir à saisir du texte coranique (utilisez Légendes Coran).",
        style = MaterialTheme.typography.bodyMedium,
        color = StatusVerifyOrange
    )

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text("Texte (français ou autre langue)") },
        modifier = Modifier.fillMaxWidth()
    )

    Text("Police :", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fontOptions.forEach { (value, label) ->
            FilterChip(selected = fontName == value, onClick = { fontName = value }, label = { Text(label) })
        }
    }

    Text("Animation :", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextAnimationType.entries.forEach { a ->
            FilterChip(selected = anim == a, onClick = { anim = a }, label = { Text(a.label) })
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Couleur :", color = TextSecondary)
        listOf(0xFFFFFFFFL, 0xFFD4AF37L, 0xFF93C5FDL, 0xFFFCA5A5L).forEach { hex ->
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(2.dp, if (colorHex == hex) BurnishedGold else ObsidianBorder, CircleShape)
                    .clickable { colorHex = hex }
            )
        }
    }

    Button(
        onClick = { onAddFreeText(text, fontName, colorHex, anim) },
        enabled = text.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Text("Ajouter sur la timeline", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FiltersSheetContent(
    project: ProjectDocument,
    selection: TimelineSelection,
    onSetFilter: (FilterPreset, Float, Boolean) -> Unit
) {
    val hasSelectedVideo = selection is TimelineSelection.Video
    var applyToClipOnly by remember { mutableStateOf(hasSelectedVideo) }
    val selectedClip = (selection as? TimelineSelection.Video)?.let { s ->
        project.videoClips.firstOrNull { it.id == s.clipId }
    }
    val currentPreset = if (applyToClipOnly && selectedClip != null) selectedClip.filterPreset else project.globalFilter
    val currentIntensity = if (applyToClipOnly && selectedClip != null) selectedClip.filterIntensity else project.globalFilterIntensity

    Text("Filtres visuels", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
    if (hasSelectedVideo) {
        SwitchRow("Appliquer uniquement au clip sélectionné", applyToClipOnly) {
            applyToClipOnly = it
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterPreset.entries.forEach { preset ->
            FilterChip(
                selected = currentPreset == preset,
                onClick = { onSetFilter(preset, currentIntensity, applyToClipOnly && hasSelectedVideo) },
                label = { Text(preset.label) }
            )
        }
    }

    Text("Intensité : ${(currentIntensity * 100).toInt()} %", color = TextSecondary)
    Slider(
        value = currentIntensity,
        onValueChange = { onSetFilter(currentPreset, it, applyToClipOnly && hasSelectedVideo) },
        valueRange = 0f..1f
    )
}

@Composable
private fun EffectsSheetContent(
    project: ProjectDocument,
    selection: TimelineSelection,
    onSetEffect: (EffectPreset, Float, Boolean) -> Unit
) {
    val hasSelectedVideo = selection is TimelineSelection.Video
    var applyToClipOnly by remember { mutableStateOf(hasSelectedVideo) }
    val selectedClip = (selection as? TimelineSelection.Video)?.let { s ->
        project.videoClips.firstOrNull { it.id == s.clipId }
    }
    val currentPreset = if (applyToClipOnly && selectedClip != null) selectedClip.effectPreset else project.globalEffect
    val currentIntensity = if (applyToClipOnly && selectedClip != null) selectedClip.effectIntensity else project.globalEffectIntensity

    Text("Effets visuels", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
    if (hasSelectedVideo) {
        SwitchRow("Appliquer uniquement au clip sélectionné", applyToClipOnly) {
            applyToClipOnly = it
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EffectPreset.entries.forEach { preset ->
            FilterChip(
                selected = currentPreset == preset,
                onClick = { onSetEffect(preset, currentIntensity, applyToClipOnly && hasSelectedVideo) },
                label = { Text(preset.label) }
            )
        }
    }

    Text("Intensité : ${(currentIntensity * 100).toInt()} %", color = TextSecondary)
    Slider(
        value = currentIntensity,
        onValueChange = { onSetEffect(currentPreset, it, applyToClipOnly && hasSelectedVideo) },
        valueRange = 0f..1f
    )
}

@Composable
private fun StickersSheetContent(
    project: ProjectDocument,
    playheadSec: Double,
    selection: TimelineSelection,
    onImportSticker: (Uri) -> Unit,
    onUpdateSticker: (String, (StickerOverlayClip) -> StickerOverlayClip) -> Unit,
    onDelete: () -> Unit
) {
    val stickerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onImportSticker) }

    Text("Stickers et images superposées", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    Button(
        onClick = { stickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Icon(Icons.Default.Image, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Importer un sticker (image)", fontWeight = FontWeight.Bold)
    }

    val selectedSticker = (selection as? TimelineSelection.Sticker)?.let { s ->
        project.stickerOverlays.firstOrNull { it.id == s.clipId }
    } ?: project.stickerOverlays.lastOrNull()

    if (selectedSticker != null) {
        Text("Réglages : ${selectedSticker.displayName}", color = SoftGold)
        Text("Taille : ${(selectedSticker.scale * 100).toInt()} %", color = TextSecondary)
        Slider(
            value = selectedSticker.scale,
            onValueChange = { sc -> onUpdateSticker(selectedSticker.id) { it.copy(scale = sc) } },
            valueRange = 0.1f..0.75f
        )
        Text("Position X / Y", color = TextSecondary)
        Slider(
            value = selectedSticker.xPercent,
            onValueChange = { x -> onUpdateSticker(selectedSticker.id) { it.copy(xPercent = x) } },
            valueRange = 0.1f..0.9f
        )
        Slider(
            value = selectedSticker.yPercent,
            onValueChange = { y -> onUpdateSticker(selectedSticker.id) { it.copy(yPercent = y) } },
            valueRange = 0.1f..0.9f
        )
        Text("Rotation : ${selectedSticker.rotationDeg.toInt()}°", color = TextSecondary)
        Slider(
            value = selectedSticker.rotationDeg,
            onValueChange = { r -> onUpdateSticker(selectedSticker.id) { it.copy(rotationDeg = r) } },
            valueRange = -180f..180f
        )
        Text("Durée : ${"%.1f".format(selectedSticker.durationSec)} s (début : ${formatSeconds(selectedSticker.startTimeSec)})", color = TextSecondary)
        Slider(
            value = selectedSticker.durationSec.toFloat().coerceIn(0.5f, 30f),
            onValueChange = { d -> onUpdateSticker(selectedSticker.id) { it.copy(durationSec = d.toDouble()) } },
            valueRange = 0.5f..30f
        )
        OutlinedButton(
            onClick = { onUpdateSticker(selectedSticker.id) { it.copy(startTimeSec = playheadSec) } },
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Text("Placer à la tête de lecture (${formatSeconds(playheadSec)})", color = SoftGold)
        }
        OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
            Text("Supprimer ce sticker", color = StatusErrorRed)
        }
    }
}

@Composable
private fun AudioDspSheetContent(
    project: ProjectDocument,
    selection: TimelineSelection,
    onImportAudio: (Uri, AudioTrackRole) -> Unit,
    onUpdateAudioClip: ((AudioClip) -> AudioClip) -> Unit,
    onUpdateAudioProcessing: ((AudioProcessingSettings) -> AudioProcessingSettings) -> Unit
) {
    var pendingRole by remember { mutableStateOf(AudioTrackRole.MUSIQUE) }
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { onImportAudio(it, pendingRole) } }

    Text("Audio multipiste, Réduction de bruit & Ducking", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AudioTrackRole.entries.forEach { role ->
            OutlinedButton(onClick = {
                pendingRole = role
                audioPicker.launch(arrayOf("audio/*"))
            }) {
                Text("+ ${role.label}", color = Color.White)
            }
        }
    }

    val selectedAudio = (selection as? TimelineSelection.Audio)?.let { s ->
        project.audioClips.firstOrNull { it.id == s.clipId }
    }
    if (selectedAudio != null) {
        HorizontalDivider(color = ObsidianBorder)
        Text("Clip : ${selectedAudio.displayName} (${selectedAudio.role.label})", color = SoftGold)
        Text("Volume : ${(selectedAudio.volume * 100).toInt()} %", color = TextSecondary)
        Slider(value = selectedAudio.volume, onValueChange = { v -> onUpdateAudioClip { it.copy(volume = v) } }, valueRange = 0f..2f)
        Text("Fondu entrée : ${"%.1f".format(selectedAudio.fadeInSec)} s • Sortie : ${"%.1f".format(selectedAudio.fadeOutSec)} s", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(value = selectedAudio.fadeInSec, onValueChange = { f -> onUpdateAudioClip { it.copy(fadeInSec = f) } }, valueRange = 0f..3f, modifier = Modifier.weight(1f))
            Slider(value = selectedAudio.fadeOutSec, onValueChange = { f -> onUpdateAudioClip { it.copy(fadeOutSec = f) } }, valueRange = 0f..3f, modifier = Modifier.weight(1f))
        }
        Text("Égaliseur Graves (${selectedAudio.eqBassDb.toInt()} dB) / Aigus (${selectedAudio.eqTrebleDb.toInt()} dB)", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(value = selectedAudio.eqBassDb, onValueChange = { b -> onUpdateAudioClip { it.copy(eqBassDb = b) } }, valueRange = -12f..12f, modifier = Modifier.weight(1f))
            Slider(value = selectedAudio.eqTrebleDb, onValueChange = { t -> onUpdateAudioClip { it.copy(eqTrebleDb = t) } }, valueRange = -12f..12f, modifier = Modifier.weight(1f))
        }
    }

    HorizontalDivider(color = ObsidianBorder)
    val proc = project.audioProcessing
    SwitchRow("Ducking auto (baisse musique sous récitation)", proc.duckingEnabled) { c ->
        onUpdateAudioProcessing { it.copy(duckingEnabled = c) }
    }
    if (proc.duckingEnabled) {
        Text("Atténuation musique : ${(proc.duckingAmount * 100).toInt()} %", color = TextSecondary)
        Slider(value = proc.duckingAmount, onValueChange = { a -> onUpdateAudioProcessing { it.copy(duckingAmount = a) } }, valueRange = 0.1f..0.9f)
    }

    SwitchRow("Réduction de bruit (Passe-haut, Passe-bas, Gate)", proc.noiseReductionEnabled) { c ->
        onUpdateAudioProcessing { it.copy(noiseReductionEnabled = c) }
    }
    if (proc.noiseReductionEnabled) {
        SwitchRow("Comparer avant / après (désactiver temporairement)", proc.compareBypass) { c ->
            onUpdateAudioProcessing { it.copy(compareBypass = c) }
        }
        Text("Passe-haut : ${proc.highPassHz.toInt()} Hz", color = TextSecondary)
        Slider(value = proc.highPassHz, onValueChange = { v -> onUpdateAudioProcessing { it.copy(highPassHz = v) } }, valueRange = 40f..400f)
        Text("Passe-bas : ${proc.lowPassHz.toInt()} Hz", color = TextSecondary)
        Slider(value = proc.lowPassHz, onValueChange = { v -> onUpdateAudioProcessing { it.copy(lowPassHz = v) } }, valueRange = 3000f..16000f)
        Text("Porte de bruit : ${proc.noiseGateThresholdDb.toInt()} dB", color = TextSecondary)
        Slider(value = proc.noiseGateThresholdDb, onValueChange = { v -> onUpdateAudioProcessing { it.copy(noiseGateThresholdDb = v) } }, valueRange = -70f..-15f)
    }
}

@Composable
private fun AutoSubtitlesSheetContent(
    project: ProjectDocument,
    libraryItems: List<LibraryItemEntity>,
    aiState: AiSubtitleUiState,
    onGenerate: (Uri, String) -> Unit,
    onTranslate: (String) -> Unit,
    onUpdateSubtitle: (String, (AutoSubtitleClip) -> AutoSubtitleClip) -> Unit,
    onSplitSubtitle: (String) -> Unit,
    onMergeSubtitle: (String) -> Unit,
    onShiftSubtitleTiming: (String, Double, Double) -> Unit,
    onAddManualSubtitle: (String) -> Unit,
    onDeleteSubtitle: (String) -> Unit,
    onFindReplace: (String, String) -> Unit,
    onUpdateStyle: ((AutoSubtitleStyle) -> AutoSubtitleStyle) -> Unit,
    onClearAiState: () -> Unit
) {
    var selectedLang by remember { mutableStateOf("auto") }
    var targetTransLang by remember { mutableStateOf("Anglais") }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var manualSubText by remember { mutableStateOf("") }

    val fontOptions = remember(libraryItems) {
        val builtIn = listOf("Inter" to "Inter", "PlusJakarta" to "PlusJakarta", "Serif" to "Serif", "Monospace" to "Monospace")
        val custom = libraryItems
            .filter { it.category == LibraryCategory.POLICES.name && it.uriString.startsWith("libfont:") }
            .map { it.uriString to it.displayName }
        builtIn + custom
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { onGenerate(it, selectedLang) } }

    Text("Sous-titres automatiques (hors Coran)", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    // Avertissement obligatoire (Partie 9)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StatusVerifyOrange.copy(alpha = 0.16f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StatusVerifyOrange)
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(id = R.string.auto_subtitles_quran_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White
        )
    }

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("auto" to "Détection auto", "fr" to "Français", "en" to "Anglais", "ar" to "Arabe (parlé)").forEach { (code, label) ->
            FilterChip(selected = selectedLang == code, onClick = { selectedLang = code }, label = { Text(label) })
        }
    }

    Button(
        onClick = {
            onClearAiState()
            audioPicker.launch(arrayOf("audio/*"))
        },
        enabled = aiState !is AiSubtitleUiState.Loading,
        colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        if (aiState is AiSubtitleUiState.Loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Transcription Gemini en cours...")
        } else {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Transcrire un audio parlé", fontWeight = FontWeight.Bold)
        }
    }

    val projectSpeechUri = remember(project.audioClips, project.videoClips) {
        project.audioClips.firstOrNull { it.role == AudioTrackRole.VOIX }?.uriString
            ?: project.videoClips.firstOrNull { !it.isImage && !it.isMuted }?.uriString
    }
    if (projectSpeechUri != null) {
        OutlinedButton(
            onClick = {
                onClearAiState()
                onGenerate(Uri.parse(projectSpeechUri), selectedLang)
            },
            enabled = aiState !is AiSubtitleUiState.Loading,
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Transcrire la piste Voix / Vidéo du projet", color = SoftGold)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = manualSubText,
            onValueChange = { manualSubText = it },
            label = { Text("Ajouter un sous-titre manuel") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = {
                onAddManualSubtitle(manualSubText)
                manualSubText = ""
            },
            enabled = manualSubText.isNotBlank(),
            modifier = Modifier.height(52.dp)
        ) {
            Text("+ Ajouter", color = BurnishedGold)
        }
    }

    when (aiState) {
        is AiSubtitleUiState.Error -> Text(aiState.message, color = StatusErrorRed)
        is AiSubtitleUiState.Success -> {
            Text(aiState.message, color = StatusValidGreen)
            if (aiState.quranWarning) {
                Text(stringResource(id = R.string.auto_subtitles_quran_warning), color = StatusVerifyOrange, fontWeight = FontWeight.Bold)
            }
        }
        else -> Unit
    }

    if (project.autoSubtitles.isNotEmpty()) {
        HorizontalDivider(color = ObsidianBorder)
        Text("Rechercher / Remplacer", style = MaterialTheme.typography.labelMedium, color = SoftGold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = findText, onValueChange = { findText = it }, label = { Text("Chercher") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = replaceText, onValueChange = { replaceText = it }, label = { Text("Remplacer") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        OutlinedButton(onClick = { onFindReplace(findText, replaceText) }, modifier = Modifier.fillMaxWidth()) {
            Text("Remplacer tout", color = Color.White)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = targetTransLang, onValueChange = { targetTransLang = it }, label = { Text("Traduire vers") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(
                onClick = { onTranslate(targetTransLang) },
                enabled = aiState !is AiSubtitleUiState.Loading,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianCardElevated, contentColor = BurnishedGold)
            ) {
                Text("Traduire")
            }
        }

        SwitchRow("Afficher la traduction", project.autoSubtitleStyle.showTranslation) { c ->
            onUpdateStyle { it.copy(showTranslation = c) }
        }

        val subStyle = project.autoSubtitleStyle
        Text("Style des sous-titres :", style = MaterialTheme.typography.labelMedium, color = SoftGold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fontOptions.forEach { (value, label) ->
                FilterChip(
                    selected = subStyle.fontName == value,
                    onClick = { onUpdateStyle { it.copy(fontName = value) } },
                    label = { Text(label) }
                )
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextAnimationType.entries.forEach { anim ->
                FilterChip(
                    selected = subStyle.animation == anim,
                    onClick = { onUpdateStyle { it.copy(animation = anim) } },
                    label = { Text(anim.label) }
                )
            }
        }
        Text("Taille : ${(subStyle.fontSizePercent * 1000).roundToInt() / 10f} % • Hauteur : ${(subStyle.yPercent * 100).toInt()} %", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(
                value = subStyle.fontSizePercent,
                onValueChange = { s -> onUpdateStyle { it.copy(fontSizePercent = s) } },
                valueRange = 0.025f..0.075f,
                modifier = Modifier.weight(1f)
            )
            Slider(
                value = subStyle.yPercent,
                onValueChange = { y -> onUpdateStyle { it.copy(yPercent = y) } },
                valueRange = 0.55f..0.92f,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Couleur :", color = TextSecondary)
            listOf(0xFFFFFFFFL, 0xFFFDE047L, 0xFFD4AF37L, 0xFF93C5FDL).forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(2.dp, if (subStyle.textColorHex == hex) BurnishedGold else ObsidianBorder, CircleShape)
                        .clickable { onUpdateStyle { it.copy(textColorHex = hex) } }
                )
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0x99000000L to "Fond sombre", 0xD912151AL to "Fond opaque", 0x00000000L to "Sans fond").forEach { (bgHex, bgLabel) ->
                FilterChip(
                    selected = subStyle.backgroundColorHex == bgHex,
                    onClick = { onUpdateStyle { it.copy(backgroundColorHex = bgHex) } },
                    label = { Text(bgLabel) }
                )
            }
        }

        project.autoSubtitles.forEachIndexed { idx, sub ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCardElevated, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${formatSeconds(sub.startTimeSec)} → ${formatSeconds(sub.endTimeSec)}", color = SoftGold, style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { onDeleteSubtitle(sub.id) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer le sous-titre", tint = StatusErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
                OutlinedTextField(
                    value = sub.text,
                    onValueChange = { txt -> onUpdateSubtitle(sub.id) { it.copy(text = txt) } },
                    modifier = Modifier.fillMaxWidth()
                )
                if (sub.translatedText.isNotBlank()) {
                    OutlinedTextField(
                        value = sub.translatedText,
                        onValueChange = { txt -> onUpdateSubtitle(sub.id) { it.copy(translatedText = txt) } },
                        label = { Text("Traduction") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onShiftSubtitleTiming(sub.id, -0.1, 0.0) }) {
                        Text("Début -0.1s", color = Color.White)
                    }
                    OutlinedButton(onClick = { onShiftSubtitleTiming(sub.id, 0.1, 0.0) }) {
                        Text("Début +0.1s", color = Color.White)
                    }
                    OutlinedButton(onClick = { onShiftSubtitleTiming(sub.id, 0.0, -0.1) }) {
                        Text("Fin -0.1s", color = Color.White)
                    }
                    OutlinedButton(onClick = { onShiftSubtitleTiming(sub.id, 0.0, 0.1) }) {
                        Text("Fin +0.1s", color = Color.White)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSplitSubtitle(sub.id) }) {
                        Text("Découper en 2", color = Color.White)
                    }
                    if (idx < project.autoSubtitles.lastIndex) {
                        OutlinedButton(onClick = { onMergeSubtitle(sub.id) }) {
                            Text("Fusionner suivant", color = SoftGold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportSheetContent(
    project: ProjectDocument,
    exportState: ExportState,
    onOpenVerify: () -> Unit,
    onStartExport: (ExportResolution) -> Unit,
    onCancelExport: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShareExported: () -> Unit
) {
    var selectedRes by remember { mutableStateOf(ExportResolution.HD_720P) }

    Text("Exporter la vidéo (MP4, 30 ips)", style = MaterialTheme.typography.titleMedium, color = BurnishedGold)

    if (project.hasPendingVerification) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StatusVerifyOrange.copy(alpha = 0.16f))
                .border(1.dp, StatusVerifyOrange, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Export bloqué : des versets nécessitent une vérification obligatoire avant publication.",
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Button(
                onClick = onOpenVerify,
                colors = ButtonDefaults.buttonColors(containerColor = StatusVerifyOrange, contentColor = ObsidianBg),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("export_blocked_verify_button")
            ) {
                Text("Vérifier les légendes maintenant", fontWeight = FontWeight.Bold)
            }
        }
    } else if (project.quranEvents.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StatusValidGreen.copy(alpha = 0.14f))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "✓ ${project.quranEvents.size} versets vérifiés — prêt pour l'export (${formatSeconds(project.totalDurationSec)})",
                color = StatusValidGreen,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExportResolution.entries.forEach { res ->
            val dims = when (project.aspectRatio) {
                AspectRatioPreset.RATIO_9_16 -> "${res.shortEdge}×${(res.shortEdge * 16) / 9}"
                AspectRatioPreset.RATIO_16_9 -> "${(res.shortEdge * 16) / 9}×${res.shortEdge}"
                AspectRatioPreset.RATIO_1_1 -> "${res.shortEdge}×${res.shortEdge}"
            }
            FilterChip(
                selected = selectedRes == res,
                onClick = { selectedRes = res },
                label = { Text("${res.label} ($dims)") }
            )
        }
    }

    when (exportState) {
        is ExportState.Idle, is ExportState.Failed -> {
            if (exportState is ExportState.Failed) {
                Text(exportState.errorMessage, color = StatusErrorRed)
            }
            Button(
                onClick = { onStartExport(selectedRes) },
                enabled = !project.hasPendingVerification,
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_export_button")
            ) {
                Text("Lancer l'export MP4", fontWeight = FontWeight.Bold)
            }
        }
        is ExportState.Exporting -> {
            Text(
                text = stringResource(id = R.string.export_keep_screen_on),
                color = StatusVerifyOrange,
                fontWeight = FontWeight.Medium
            )
            LinearProgressIndicator(
                progress = { exportState.progress.progress },
                color = BurnishedGold,
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
            Text(
                "${(exportState.progress.progress * 100).toInt()}% • ${exportState.progress.statusText} (reste ~${exportState.progress.remainingSec} s)",
                color = TextSecondary
            )
            OutlinedButton(onClick = onCancelExport, modifier = Modifier.fillMaxWidth()) {
                Text("Annuler l'export", color = StatusErrorRed)
            }
        }
        is ExportState.Completed -> {
            Text("Export terminé avec succès !", color = StatusValidGreen, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onSaveToGallery,
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Enregistrer sur le téléphone", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShareExported,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Partager", tint = BurnishedGold)
                    Spacer(Modifier.width(6.dp))
                    Text("Partager", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
