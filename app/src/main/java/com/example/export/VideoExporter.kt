package com.example.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.audio.AudioEngine
import com.example.audio.DspFilterState
import com.example.data.model.AspectRatioPreset
import com.example.data.model.ProjectDocument
import com.example.legendes.WordGroupingEngine
import com.example.rendu.MediaFrameProvider
import com.example.rendu.SharedCanvasRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class ExportResolution(val label: String, val shortEdge: Int) {
    HD_720P("720p (Recommandé)", 720),
    FULL_HD_1080P("1080p (Haute qualité)", 1080)
}

data class ExportProgress(
    val progress: Float = 0f,
    val remainingSec: Int = 0,
    val statusText: String = "Préparation de l'export..."
)

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: ExportProgress) : ExportState
    data class Completed(val file: File, val galleryUri: Uri?, val shareUri: Uri) : ExportState
    data class Failed(val errorMessage: String) : ExportState
}

/**
 * Exportateur vidéo MP4 natif (Partie 6).
 * Utilise STRICTEMENT le même SharedCanvasRenderer et AudioEngine que l'aperçu.
 */
class VideoExporter(
    private val context: Context,
    private val renderer: SharedCanvasRenderer,
    private val frameProvider: MediaFrameProvider,
    private val audioEngine: AudioEngine
) {

    suspend fun exportProjectToMp4(
        project: ProjectDocument,
        resolution: ExportResolution,
        fps: Int = 30,
        onProgress: (ExportProgress) -> Unit
    ): Result<ExportState.Completed> = withContext(Dispatchers.Default) {
        if (project.hasPendingVerification) {
            return@withContext Result.failure(
                IllegalStateException("Export bloqué : certains versets doivent être vérifiés ou validés avant l'export.")
            )
        }

        val totalDuration = project.totalDurationSec.coerceAtLeast(1.0)
        val (outW, outH) = computeOutputDimensions(project.aspectRatio, resolution)

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "montage" }
        val outputFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.mp4")

        val wordGroupsByEvent = WordGroupingEngine.buildAllGroups(project.quranEvents)
        val effectiveAudioClips = audioEngine.buildEffectiveAudioClips(project)
        val pcmMap = mutableMapOf<String, ShortArray>()
        for (clip in effectiveAudioClips) {
            if (!clip.isMuted && clip.volume > 0.001f) {
                pcmMap[clip.uriString] = audioEngine.getDecodedPcm(clip.uriString)
            }
        }

        var videoCodec: MediaCodec? = null
        var audioCodec: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, if (resolution == ExportResolution.FULL_HD_1080P) 8_000_000 else 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            videoCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoCodec.createInputSurface()
            videoCodec.start()

            val audioFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                AudioEngine.SAMPLE_RATE,
                AudioEngine.CHANNELS
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioCodec.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioCodec.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            val videoInfo = MediaCodec.BufferInfo()
            val audioInfo = MediaCodec.BufferInfo()

            val totalFrames = (totalDuration * fps).toInt().coerceAtLeast(1)
            val totalAudioSamples = (totalDuration * AudioEngine.SAMPLE_RATE).toLong().coerceAtLeast(1024L)
            val audioBlockFrames = 1024
            val mixShorts = ShortArray(audioBlockFrames * AudioEngine.CHANNELS)
            val dspState = DspFilterState()

            var videoFrameIdx = 0
            var audioSampleCursor = 0L
            var videoEosSent = false
            var audioEosSent = false
            var videoDone = false
            var audioDone = false

            val startWallMs = System.currentTimeMillis()

            fun tryStartMuxer() {
                if (!muxerStarted && videoTrackIndex >= 0 && audioTrackIndex >= 0) {
                    muxer.start()
                    muxerStarted = true
                }
            }

            while (!videoDone || !audioDone) {
                if (!isActive) throw InterruptedException("Export annulé.")

                // 1. Générer la prochaine trame vidéo dans la Surface
                if (!videoEosSent && (muxerStarted || videoTrackIndex < 0)) {
                    if (videoFrameIdx < totalFrames) {
                        val timeSec = videoFrameIdx.toDouble() / fps
                        val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            runCatching { inputSurface.lockHardwareCanvas() }
                                .getOrElse { inputSurface.lockCanvas(null) }
                        } else {
                            inputSurface.lockCanvas(null)
                        }
                        try {
                            renderer.renderFrame(
                                canvas = canvas,
                                width = outW,
                                height = outH,
                                timeSec = timeSec,
                                project = project,
                                wordGroupsByEvent = wordGroupsByEvent,
                                frameProvider = frameProvider,
                                isExport = true
                            )
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        videoFrameIdx++

                        val progress = (videoFrameIdx.toFloat() / totalFrames).coerceIn(0f, 0.99f)
                        val elapsedWallSec = ((System.currentTimeMillis() - startWallMs) / 1000.0).coerceAtLeast(0.5)
                        val remaining = if (progress > 0.03f) {
                            ((elapsedWallSec / progress) * (1f - progress)).toInt().coerceAtLeast(0)
                        } else {
                            totalDuration.toInt()
                        }
                        onProgress(
                            ExportProgress(
                                progress = progress,
                                remainingSec = remaining,
                                statusText = "Rendu image $videoFrameIdx / $totalFrames"
                            )
                        )
                    } else {
                        videoCodec.signalEndOfInputStream()
                        videoEosSent = true
                    }
                }

                // 2. Fournir le prochain bloc audio PCM à l'encodeur AAC
                if (!audioEosSent) {
                    val inIdx = audioCodec.dequeueInputBuffer(2000)
                    if (inIdx >= 0) {
                        val inBuf = audioCodec.getInputBuffer(inIdx)
                        if (audioSampleCursor < totalAudioSamples && inBuf != null) {
                            audioEngine.mixBlock(
                                outStereo = mixShorts,
                                startFrameIndex = audioSampleCursor,
                                frameCount = audioBlockFrames,
                                clips = effectiveAudioClips,
                                pcmMap = pcmMap,
                                processing = project.audioProcessing,
                                dspState = dspState
                            )
                            inBuf.clear()
                            inBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(mixShorts)
                            val byteCount = mixShorts.size * 2
                            val ptsUs = (audioSampleCursor * 1_000_000L) / AudioEngine.SAMPLE_RATE
                            audioCodec.queueInputBuffer(inIdx, 0, byteCount, ptsUs, 0)
                            audioSampleCursor += audioBlockFrames
                        } else {
                            val ptsUs = (audioSampleCursor * 1_000_000L) / AudioEngine.SAMPLE_RATE
                            audioCodec.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                ptsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            audioEosSent = true
                        }
                    }
                }

                // 3. Drainer les sorties vidéo
                if (!videoDone) {
                    val outIdx = videoCodec.dequeueOutputBuffer(videoInfo, 2000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(videoCodec.outputFormat)
                            tryStartMuxer()
                        }
                        outIdx >= 0 -> {
                            val outBuf: ByteBuffer? = videoCodec.getOutputBuffer(outIdx)
                            if (outBuf != null && (videoInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && videoInfo.size > 0 && muxerStarted) {
                                outBuf.position(videoInfo.offset)
                                outBuf.limit(videoInfo.offset + videoInfo.size)
                                muxer.writeSampleData(videoTrackIndex, outBuf, videoInfo)
                            }
                            videoCodec.releaseOutputBuffer(outIdx, false)
                            if ((videoInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                videoDone = true
                            }
                        }
                    }
                }

                // 4. Drainer les sorties audio
                if (!audioDone) {
                    val outIdx = audioCodec.dequeueOutputBuffer(audioInfo, 2000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrackIndex = muxer.addTrack(audioCodec.outputFormat)
                            tryStartMuxer()
                        }
                        outIdx >= 0 -> {
                            val outBuf: ByteBuffer? = audioCodec.getOutputBuffer(outIdx)
                            if (outBuf != null && (audioInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioInfo.size > 0 && muxerStarted) {
                                outBuf.position(audioInfo.offset)
                                outBuf.limit(audioInfo.offset + audioInfo.size)
                                muxer.writeSampleData(audioTrackIndex, outBuf, audioInfo)
                            }
                            audioCodec.releaseOutputBuffer(outIdx, false)
                            if ((audioInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                audioDone = true
                            }
                        }
                    }
                }
            }

            onProgress(ExportProgress(progress = 1f, remainingSec = 0, statusText = "Finalisation..."))

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )

            Result.success(ExportState.Completed(file = outputFile, galleryUri = null, shareUri = shareUri))
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            Result.failure(
                IllegalStateException("Échec de l'exportation vidéo : ${e.localizedMessage ?: "erreur encodeur"}")
            )
        } finally {
            runCatching { videoCodec?.stop() }
            runCatching { videoCodec?.release() }
            runCatching { audioCodec?.stop() }
            runCatching { audioCodec?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    suspend fun saveVideoToGallery(file: File, displayName: String): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/QuranCut")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Impossible d'accéder à la galerie."))

                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { inp -> inp.copyTo(out) }
                }

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(uri)
            } else {
                val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                val target = File(moviesDir, "$displayName.mp4")
                file.copyTo(target, overwrite = true)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                Result.success(uri)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Impossible d'enregistrer dans la galerie : ${e.localizedMessage ?: "erreur"}")
            )
        }
    }

    fun buildShareVideoIntent(shareUri: Uri): Intent {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, "Partager la vidéo coranique")
    }

    private fun computeOutputDimensions(ratio: AspectRatioPreset, res: ExportResolution): Pair<Int, Int> {
        val base = res.shortEdge
        return when (ratio) {
            AspectRatioPreset.RATIO_9_16 -> base to ((base * 16) / 9)
            AspectRatioPreset.RATIO_16_9 -> ((base * 16) / 9) to base
            AspectRatioPreset.RATIO_1_1 -> base to base
        }.let { (w, h) ->
            // Dimensions paires requises par les encodeurs H.264
            (w - (w % 2)) to (h - (h % 2))
        }
    }
}
