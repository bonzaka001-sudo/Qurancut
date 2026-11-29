package com.example.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AudioClip
import com.example.data.model.ProjectDocument
import com.example.data.model.QuranEvent
import com.example.data.model.VideoClip
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.StatusValidGreen
import com.example.ui.theme.StatusVerifyOrange
import com.example.ui.theme.TrackAudioMusicColor
import com.example.ui.theme.TrackAudioRecitationColor
import com.example.ui.theme.TrackLegendColor
import com.example.ui.theme.TrackTextColor
import com.example.ui.theme.TrackVideoColor
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Élément actuellement sélectionné sur la timeline.
 */
sealed interface TimelineSelection {
    data object None : TimelineSelection
    data class Video(val clipId: String) : TimelineSelection
    data class Audio(val clipId: String) : TimelineSelection
    data class Quran(val eventId: String) : TimelineSelection
    data class TextOverlay(val clipId: String) : TimelineSelection
    data class Sticker(val clipId: String) : TimelineSelection
    data class AutoSubtitle(val clipId: String) : TimelineSelection
}

/**
 * Timeline multipistes interactive (Partie 2 & Partie 3) :
 * - Piste Vidéo/Image, Piste Légendes Coran, Piste Texte/Stickers/Sous-titres, Piste Audio ;
 * - Déplacement des clips au doigt avec aimantation (tête de lecture + bords des clips) ;
 * - Rognage début/fin par poignées tactiles ;
 * - Zoom par pincement + boutons +/- et défilement horizontal.
 */
@Composable
fun TimelineEditor(
    project: ProjectDocument,
    playheadSec: Double,
    selection: TimelineSelection,
    onSeek: (Double) -> Unit,
    onSelect: (TimelineSelection) -> Unit,
    onMoveVideoClip: (String, Double) -> Unit,
    onTrimVideoClip: (String, Double, Double) -> Unit,
    onMoveAudioClip: (String, Double) -> Unit,
    onTrimAudioClip: (String, Double, Double) -> Unit,
    onMoveTextOverlay: (String, Double) -> Unit = { _, _ -> },
    onMoveSticker: (String, Double) -> Unit = { _, _ -> },
    onDragStartRecordUndo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pixelsPerSec by remember { mutableFloatStateOf(42f) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    val totalSec = maxOf(project.totalDurationSec + 4.0, 20.0)
    val trackWidthDp = with(density) { ((totalSec * pixelsPerSec).toFloat()).dp.coerceAtLeast(360.dp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (abs(zoom - 1f) > 0.01f) {
                        pixelsPerSec = (pixelsPerSec * zoom).coerceIn(18f, 140f)
                    }
                }
            }
    ) {
        // Barre supérieure de la timeline : temps actuel + contrôles zoom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurfaceVariant)
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${formatSeconds(playheadSec)} / ${formatSeconds(project.totalDurationSec)}",
                style = MaterialTheme.typography.labelMedium,
                color = BurnishedGold,
                fontWeight = FontWeight.SemiBold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { pixelsPerSec = (pixelsPerSec * 0.8f).coerceIn(18f, 140f) },
                    modifier = Modifier.size(48.dp).testTag("timeline_zoom_out")
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Dézoomer la timeline", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { pixelsPerSec = (pixelsPerSec * 1.25f).coerceIn(18f, 140f) },
                    modifier = Modifier.size(48.dp).testTag("timeline_zoom_in")
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoomer la timeline", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Zone défilante horizontalement avec les pistes + tête de lecture
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(scrollState)
        ) {
            Box(
                modifier = Modifier
                    .width(trackWidthDp)
                    .fillMaxHeight()
                    .pointerInput(pixelsPerSec, totalSec) {
                        detectTapGestures { offset ->
                            val tappedSec = (offset.x / pixelsPerSec).toDouble().coerceIn(0.0, totalSec)
                            onSeek(tappedSec)
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Règle graduée en secondes
                    TimeRulerRow(totalSec = totalSec.toInt(), pixelsPerSec = pixelsPerSec)

                    // Piste 1 : Vidéo / Images
                    TrackLane(
                        label = "Vidéo",
                        icon = Icons.Default.Movie,
                        accent = TrackVideoColor
                    ) {
                        project.videoClips.forEach { clip ->
                            VideoClipBlock(
                                clip = clip,
                                pixelsPerSec = pixelsPerSec,
                                isSelected = (selection as? TimelineSelection.Video)?.clipId == clip.id,
                                snapTargetsSec = buildSnapTargets(project, playheadSec, excludeId = clip.id),
                                onSelect = { onSelect(TimelineSelection.Video(clip.id)) },
                                onDragStartRecordUndo = onDragStartRecordUndo,
                                onMove = { newStart -> onMoveVideoClip(clip.id, newStart) },
                                onTrim = { newStart, newDur -> onTrimVideoClip(clip.id, newStart, newDur) }
                            )
                        }
                    }

                    // Piste 2 : Légendes Coraniques
                    TrackLane(
                        label = "Coran",
                        icon = Icons.Default.MenuBook,
                        accent = TrackLegendColor
                    ) {
                        project.quranEvents.forEach { ev ->
                            QuranEventBlock(
                                event = ev,
                                pixelsPerSec = pixelsPerSec,
                                isSelected = (selection as? TimelineSelection.Quran)?.eventId == ev.id,
                                onSelect = {
                                    onSelect(TimelineSelection.Quran(ev.id))
                                    onSeek(ev.debut)
                                }
                            )
                        }
                    }

                    // Piste 3 : Textes libres, Stickers & Sous-titres auto
                    TrackLane(
                        label = "Texte",
                        icon = Icons.Default.Subtitles,
                        accent = TrackTextColor
                    ) {
                        project.textOverlays.forEach { txt ->
                            SimpleOverlayBlock(
                                id = txt.id,
                                title = txt.text,
                                startSec = txt.startTimeSec,
                                durationSec = txt.durationSec,
                                pixelsPerSec = pixelsPerSec,
                                color = TrackTextColor,
                                isSelected = (selection as? TimelineSelection.TextOverlay)?.clipId == txt.id,
                                onClick = { onSelect(TimelineSelection.TextOverlay(txt.id)) },
                                onDragStartRecordUndo = onDragStartRecordUndo,
                                onMove = { newStart -> onMoveTextOverlay(txt.id, newStart) }
                            )
                        }
                        project.stickerOverlays.forEach { stk ->
                            SimpleOverlayBlock(
                                id = stk.id,
                                title = "Sticker: ${stk.displayName}",
                                startSec = stk.startTimeSec,
                                durationSec = stk.durationSec,
                                pixelsPerSec = pixelsPerSec,
                                color = Color(0xFF4A5D7E),
                                isSelected = (selection as? TimelineSelection.Sticker)?.clipId == stk.id,
                                onClick = { onSelect(TimelineSelection.Sticker(stk.id)) },
                                onDragStartRecordUndo = onDragStartRecordUndo,
                                onMove = { newStart -> onMoveSticker(stk.id, newStart) }
                            )
                        }
                        project.autoSubtitles.forEach { sub ->
                            SimpleOverlayBlock(
                                id = sub.id,
                                title = sub.text,
                                startSec = sub.startTimeSec,
                                durationSec = (sub.endTimeSec - sub.startTimeSec).coerceAtLeast(0.4),
                                pixelsPerSec = pixelsPerSec,
                                color = Color(0xFF2D5B6B),
                                isSelected = (selection as? TimelineSelection.AutoSubtitle)?.clipId == sub.id,
                                onClick = {
                                    onSelect(TimelineSelection.AutoSubtitle(sub.id))
                                    onSeek(sub.startTimeSec)
                                }
                            )
                        }
                    }

                    // Piste 4 : Audio multipiste (Récitation, Musique, Effets, Voix)
                    TrackLane(
                        label = "Audio",
                        icon = Icons.Default.Audiotrack,
                        accent = TrackAudioRecitationColor
                    ) {
                        project.audioClips.forEach { clip ->
                            AudioClipBlock(
                                clip = clip,
                                pixelsPerSec = pixelsPerSec,
                                isSelected = (selection as? TimelineSelection.Audio)?.clipId == clip.id,
                                snapTargetsSec = buildSnapTargets(project, playheadSec, excludeId = clip.id),
                                onSelect = { onSelect(TimelineSelection.Audio(clip.id)) },
                                onDragStartRecordUndo = onDragStartRecordUndo,
                                onMove = { newStart -> onMoveAudioClip(clip.id, newStart) },
                                onTrim = { newStart, newDur -> onTrimAudioClip(clip.id, newStart, newDur) }
                            )
                        }
                    }
                }

                // Tête de lecture verticale dorée
                val playheadX = (playheadSec * pixelsPerSec).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(playheadX, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(BurnishedGold)
                )
            }
        }
    }
}

@Composable
private fun TimeRulerRow(totalSec: Int, pixelsPerSec: Float) {
    val step = if (pixelsPerSec < 28f) 5 else 2
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .background(ObsidianBg)
    ) {
        for (s in 0..totalSec step step) {
            val xPx = (s * pixelsPerSec).roundToInt()
            Text(
                text = "${s}s",
                fontSize = 9.sp,
                color = Color(0xFF8C94A6),
                modifier = Modifier.offset { IntOffset(xPx + 2, 0) }
            )
        }
    }
}

@Composable
private fun TrackLane(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(ObsidianSurfaceVariant.copy(alpha = 0.65f))
    ) {
        content()

        // Étiquette flottante discrète à gauche
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianBg.copy(alpha = 0.78f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            Text(label, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun VideoClipBlock(
    clip: VideoClip,
    pixelsPerSec: Float,
    isSelected: Boolean,
    snapTargetsSec: List<Double>,
    onSelect: () -> Unit,
    onDragStartRecordUndo: () -> Unit,
    onMove: (Double) -> Unit,
    onTrim: (Double, Double) -> Unit
) {
    val leftPx = (clip.startTimeSec * pixelsPerSec).roundToInt()
    val widthDp = with(LocalDensity.current) { (clip.durationSec * pixelsPerSec).toFloat().dp.coerceAtLeast(36.dp) }

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, 2) }
            .width(widthDp)
            .height(38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TrackVideoColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) BurnishedGold else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, pixelsPerSec, snapTargetsSec) {
                detectDragGestures(
                    onDragStart = {
                        onSelect()
                        onDragStartRecordUndo()
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val deltaSec = dragAmount.x / pixelsPerSec
                    val rawStart = (clip.startTimeSec + deltaSec).coerceAtLeast(0.0)
                    val snapped = applySnap(rawStart, clip.durationSec, snapTargetsSec, pixelsPerSec)
                    onMove(snapped)
                }
            }
            .clickable { onSelect() }
    ) {
        Text(
            text = "${clip.displayName}${if (clip.speed != 1f) " (${clip.speed}×)" else ""}",
            color = Color.White,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 12.dp)
        )

        if (isSelected) {
            // Poignée gauche de rognage
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(BurnishedGold)
                    .pointerInput(clip.id, pixelsPerSec) {
                        detectDragGestures(onDragStart = { onDragStartRecordUndo() }) { change, dragAmount ->
                            change.consume()
                            val delta = (dragAmount.x / pixelsPerSec).toDouble()
                            val newStart = (clip.startTimeSec + delta).coerceIn(0.0, clip.startTimeSec + clip.durationSec - 0.3)
                            val actualDelta = newStart - clip.startTimeSec
                            val newDur = (clip.durationSec - actualDelta).coerceAtLeast(0.3)
                            onTrim(newStart, newDur)
                        }
                    }
            )
            // Poignée droite de rognage
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(BurnishedGold)
                    .pointerInput(clip.id, pixelsPerSec) {
                        detectDragGestures(onDragStart = { onDragStartRecordUndo() }) { change, dragAmount ->
                            change.consume()
                            val delta = (dragAmount.x / pixelsPerSec).toDouble()
                            val newDur = (clip.durationSec + delta).coerceAtLeast(0.3)
                            onTrim(clip.startTimeSec, newDur)
                        }
                    }
            )
        }
    }
}

@Composable
private fun AudioClipBlock(
    clip: AudioClip,
    pixelsPerSec: Float,
    isSelected: Boolean,
    snapTargetsSec: List<Double>,
    onSelect: () -> Unit,
    onDragStartRecordUndo: () -> Unit,
    onMove: (Double) -> Unit,
    onTrim: (Double, Double) -> Unit
) {
    val leftPx = (clip.startTimeSec * pixelsPerSec).roundToInt()
    val widthDp = with(LocalDensity.current) { (clip.durationSec * pixelsPerSec).toFloat().dp.coerceAtLeast(36.dp) }
    val bgColor = if (clip.role.name == "MUSIQUE") TrackAudioMusicColor else TrackAudioRecitationColor

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, 2) }
            .width(widthDp)
            .height(38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (clip.isMuted) bgColor.copy(alpha = 0.45f) else bgColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) BurnishedGold else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, pixelsPerSec, snapTargetsSec) {
                detectDragGestures(onDragStart = {
                    onSelect()
                    onDragStartRecordUndo()
                }) { change, dragAmount ->
                    change.consume()
                    val deltaSec = dragAmount.x / pixelsPerSec
                    val rawStart = (clip.startTimeSec + deltaSec).coerceAtLeast(0.0)
                    val snapped = applySnap(rawStart, clip.durationSec, snapTargetsSec, pixelsPerSec)
                    onMove(snapped)
                }
            }
            .clickable { onSelect() }
    ) {
        Text(
            text = "${clip.role.label} • ${clip.displayName}",
            color = Color.White,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 12.dp)
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(BurnishedGold)
                    .pointerInput(clip.id, pixelsPerSec) {
                        detectDragGestures(onDragStart = { onDragStartRecordUndo() }) { change, dragAmount ->
                            change.consume()
                            val delta = (dragAmount.x / pixelsPerSec).toDouble()
                            val newStart = (clip.startTimeSec + delta).coerceIn(0.0, clip.startTimeSec + clip.durationSec - 0.3)
                            val newDur = (clip.durationSec - (newStart - clip.startTimeSec)).coerceAtLeast(0.3)
                            onTrim(newStart, newDur)
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(BurnishedGold)
                    .pointerInput(clip.id, pixelsPerSec) {
                        detectDragGestures(onDragStart = { onDragStartRecordUndo() }) { change, dragAmount ->
                            change.consume()
                            val delta = (dragAmount.x / pixelsPerSec).toDouble()
                            val newDur = (clip.durationSec + delta).coerceAtLeast(0.3)
                            onTrim(clip.startTimeSec, newDur)
                        }
                    }
            )
        }
    }
}

@Composable
private fun QuranEventBlock(
    event: QuranEvent,
    pixelsPerSec: Float,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val leftPx = (event.debut * pixelsPerSec).roundToInt()
    val dur = (event.fin - event.debut).coerceAtLeast(0.3)
    val widthDp = with(LocalDensity.current) { (dur * pixelsPerSec).toFloat().dp.coerceAtLeast(32.dp) }
    val statusBorder = if (event.requiresVerification) StatusVerifyOrange else StatusValidGreen

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, 2) }
            .width(widthDp)
            .height(38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TrackLegendColor)
            .border(
                width = if (isSelected) 2.dp else 1.5.dp,
                color = if (isSelected) BurnishedGold else statusBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable { onSelect() }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = "${event.sourate}:${event.verset} (${(event.fiabilite * 100).toInt()}%)",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SimpleOverlayBlock(
    id: String,
    title: String,
    startSec: Double,
    durationSec: Double,
    pixelsPerSec: Float,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDragStartRecordUndo: (() -> Unit)? = null,
    onMove: ((Double) -> Unit)? = null
) {
    val leftPx = (startSec * pixelsPerSec).roundToInt()
    val widthDp = with(LocalDensity.current) { (durationSec * pixelsPerSec).toFloat().dp.coerceAtLeast(32.dp) }
    val dragModifier = if (onMove != null) {
        Modifier.pointerInput(id, pixelsPerSec) {
            detectDragGestures(
                onDragStart = {
                    onClick()
                    onDragStartRecordUndo?.invoke()
                }
            ) { change, dragAmount ->
                change.consume()
                val deltaSec = dragAmount.x / pixelsPerSec
                onMove((startSec + deltaSec).coerceAtLeast(0.0))
            }
        }
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, 2) }
            .width(widthDp)
            .height(38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) BurnishedGold else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .then(dragModifier)
            .clickable { onClick() }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun buildSnapTargets(
    project: ProjectDocument,
    playheadSec: Double,
    excludeId: String
): List<Double> {
    val targets = mutableListOf(0.0, playheadSec)
    project.videoClips.filter { it.id != excludeId }.forEach {
        targets.add(it.startTimeSec)
        targets.add(it.startTimeSec + it.durationSec)
    }
    project.audioClips.filter { it.id != excludeId }.forEach {
        targets.add(it.startTimeSec)
        targets.add(it.startTimeSec + it.durationSec)
    }
    project.quranEvents.forEach {
        targets.add(it.debut)
        targets.add(it.fin)
    }
    return targets
}

private fun applySnap(
    proposedStart: Double,
    durationSec: Double,
    targets: List<Double>,
    pixelsPerSec: Float
): Double {
    val snapThresholdSec = (10.0 / pixelsPerSec.coerceAtLeast(18f)).coerceIn(0.08, 0.35)
    var bestStart = proposedStart
    var minDist = snapThresholdSec

    for (t in targets) {
        val dStart = abs(proposedStart - t)
        if (dStart < minDist) {
            minDist = dStart
            bestStart = t
        }
        val dEnd = abs((proposedStart + durationSec) - t)
        if (dEnd < minDist) {
            minDist = dEnd
            bestStart = (t - durationSec).coerceAtLeast(0.0)
        }
    }
    return bestStart.coerceAtLeast(0.0)
}

fun formatSeconds(sec: Double): String {
    val totalTenths = (sec.coerceAtLeast(0.0) * 10).roundToInt()
    val minutes = totalTenths / 600
    val seconds = (totalTenths % 600) / 10
    val tenths = totalTenths % 10
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}
