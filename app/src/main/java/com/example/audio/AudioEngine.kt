package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.data.model.AudioClip
import com.example.data.model.AudioProcessingSettings
import com.example.data.model.AudioTrackRole
import com.example.data.model.ProjectDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Moteur audio unifié (Partie 2, 3 et 8) :
 * - Décode les pistes audio/vidéo en PCM 44100 Hz mono/stéréo ;
 * - Mixage identique entre l'aperçu temps réel (AudioTrack) et l'export (AAC) ;
 * - Traitement DSP : volume, fondu entrée/sortie, égaliseur (graves/aigus),
 *   réduction de bruit (passe-haut, passe-bas, porte de bruit), et ducking automatique.
 */
class AudioEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 44100
        const val CHANNELS = 2
    }

    private val decodedCache = object : LinkedHashMap<String, ShortArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>?): Boolean {
            return size > 8
        }
    }
    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null

    suspend fun getDecodedPcm(uriString: String): ShortArray = withContext(Dispatchers.IO) {
        synchronized(decodedCache) {
            decodedCache[uriString]?.let { return@withContext it }
        }
        val pcm = decodeToStereoPcm44100(Uri.parse(uriString))
        synchronized(decodedCache) {
            decodedCache[uriString] = pcm
        }
        pcm
    }

    suspend fun extractDurationSec(uriString: String): Double = withContext(Dispatchers.IO) {
        val pcm = getDecodedPcm(uriString)
        if (pcm.isEmpty()) 5.0 else pcm.size.toDouble() / (SAMPLE_RATE * CHANNELS)
    }

    /**
     * Démarre la lecture audio synchronisée à partir de [startTimeSec].
     */
    fun startPreview(
        scope: CoroutineScope,
        project: ProjectDocument,
        startTimeSec: Double,
        onTimeUpdate: (Double) -> Unit,
        onPlaybackEnded: () -> Unit
    ) {
        stopPreview()
        playbackJob = scope.launch(Dispatchers.Default) {
            // Précharger toutes les sources audio actives
            val allAudioClips = buildEffectiveAudioClips(project)
            val pcmMap = mutableMapOf<String, ShortArray>()
            for (clip in allAudioClips) {
                if (!clip.isMuted && clip.volume > 0.001f) {
                    pcmMap[clip.uriString] = getDecodedPcm(clip.uriString)
                }
            }

            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            track.play()

            val dspState = DspFilterState()
            val totalDuration = project.totalDurationSec
            val blockFrames = 1024 // ~23 ms par bloc
            val mixBuffer = ShortArray(blockFrames * CHANNELS)
            var currentSampleIndex = (startTimeSec * SAMPLE_RATE).toLong().coerceAtLeast(0L)

            while (isActive) {
                val blockStartSec = currentSampleIndex.toDouble() / SAMPLE_RATE
                if (blockStartSec >= totalDuration) {
                    withContext(Dispatchers.Main) { onPlaybackEnded() }
                    break
                }

                mixBlock(
                    outStereo = mixBuffer,
                    startFrameIndex = currentSampleIndex,
                    frameCount = blockFrames,
                    clips = allAudioClips,
                    pcmMap = pcmMap,
                    processing = project.audioProcessing,
                    dspState = dspState
                )

                val written = track.write(mixBuffer, 0, mixBuffer.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) break

                currentSampleIndex += blockFrames
                val newTime = currentSampleIndex.toDouble() / SAMPLE_RATE
                withContext(Dispatchers.Main) {
                    onTimeUpdate(newTime.coerceAtMost(totalDuration))
                }
                delay(1)
            }
        }
    }

    fun stopPreview() {
        playbackJob?.cancel()
        playbackJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    fun release() {
        stopPreview()
        synchronized(decodedCache) {
            decodedCache.clear()
        }
    }

    fun buildEffectiveAudioClips(project: ProjectDocument): List<AudioClip> {
        val videoAudio = project.videoClips
            .filter { !it.isImage && !it.isMuted && it.volume > 0.01f }
            .map { vc ->
                AudioClip(
                    id = "va_${vc.id}",
                    uriString = vc.uriString,
                    displayName = vc.displayName,
                    role = AudioTrackRole.VOIX,
                    startTimeSec = vc.startTimeSec,
                    durationSec = vc.durationSec,
                    trimStartSec = vc.trimStartSec,
                    sourceDurationSec = vc.sourceDurationSec,
                    speed = vc.speed,
                    volume = vc.volume,
                    isMuted = vc.isMuted
                )
            }
        return project.audioClips + videoAudio
    }

    /**
     * Mixe un bloc exact de trames stéréo (utilisé à la fois par l'aperçu ET l'export MP4).
     */
    fun mixBlock(
        outStereo: ShortArray,
        startFrameIndex: Long,
        frameCount: Int,
        clips: List<AudioClip>,
        pcmMap: Map<String, ShortArray>,
        processing: AudioProcessingSettings,
        dspState: DspFilterState
    ) {
        val leftAcc = FloatArray(frameCount)
        val rightAcc = FloatArray(frameCount)
        val speechEnergyAcc = FloatArray(frameCount)
        val musicLeftAcc = FloatArray(frameCount)
        val musicRightAcc = FloatArray(frameCount)

        for (clip in clips) {
            if (clip.isMuted || clip.volume <= 0.001f) continue
            val pcm = pcmMap[clip.uriString] ?: continue
            if (pcm.isEmpty()) continue

            val clipStartFrame = (clip.startTimeSec * SAMPLE_RATE).toLong()
            val clipEndFrame = ((clip.startTimeSec + clip.durationSec) * SAMPLE_RATE).toLong()
            val blockEndFrame = startFrameIndex + frameCount
            if (clipEndFrame <= startFrameIndex || clipStartFrame >= blockEndFrame) continue

            val totalClipFrames = pcm.size / CHANNELS
            val isMusic = clip.role == AudioTrackRole.MUSIQUE
            val isSpeech = clip.role == AudioTrackRole.RECITATION || clip.role == AudioTrackRole.VOIX

            for (i in 0 until frameCount) {
                val globalFrame = startFrameIndex + i
                if (globalFrame < clipStartFrame || globalFrame >= clipEndFrame) continue

                val localSec = (globalFrame - clipStartFrame).toDouble() / SAMPLE_RATE
                val srcTimeSec = clip.trimStartSec + localSec * clip.speed
                val srcFrame = (srcTimeSec * SAMPLE_RATE).toInt()
                if (srcFrame < 0 || srcFrame >= totalClipFrames) continue

                var lSample = pcm[srcFrame * 2] / 32768f
                var rSample = pcm[srcFrame * 2 + 1] / 32768f

                // Fondu d'entrée / sortie par clip
                var gain = clip.volume
                if (clip.fadeInSec > 0.01f && localSec < clip.fadeInSec) {
                    gain *= (localSec / clip.fadeInSec).toFloat().coerceIn(0f, 1f)
                }
                val remainingSec = clip.durationSec - localSec
                if (clip.fadeOutSec > 0.01f && remainingSec < clip.fadeOutSec) {
                    gain *= (remainingSec / clip.fadeOutSec).toFloat().coerceIn(0f, 1f)
                }

                lSample *= gain
                rSample *= gain

                // Égaliseur simple (graves / aigus) par clip
                if (abs(clip.eqBassDb) > 0.3f || abs(clip.eqTrebleDb) > 0.3f) {
                    val bassGain = 10f.pow(clip.eqBassDb / 20f)
                    val trebleGain = 10f.pow(clip.eqTrebleDb / 20f)
                    val mono = 0.5f * (lSample + rSample)
                    dspState.eqLow = dspState.eqLow + 0.03f * (mono - dspState.eqLow)
                    val high = mono - dspState.eqLow
                    val shapedDelta = dspState.eqLow * (bassGain - 1f) + high * (trebleGain - 1f)
                    lSample += shapedDelta
                    rSample += shapedDelta
                }

                if (isMusic) {
                    musicLeftAcc[i] += lSample
                    musicRightAcc[i] += rSample
                } else {
                    leftAcc[i] += lSample
                    rightAcc[i] += rSample
                    if (isSpeech) {
                        val energy = 0.5f * (abs(lSample) + abs(rSample))
                        speechEnergyAcc[i] = maxOf(speechEnergyAcc[i], energy)
                    }
                }
            }
        }

        // Application réduction de bruit + ducking automatique sur la musique
        val applyNr = processing.noiseReductionEnabled && !processing.compareBypass
        val hpAlpha = computeHighPassAlpha(processing.highPassHz)
        val lpAlpha = computeLowPassAlpha(processing.lowPassHz)
        val gateThreshold = 10f.pow(processing.noiseGateThresholdDb / 20f)

        for (i in 0 until frameCount) {
            var voiceL = leftAcc[i]
            var voiceR = rightAcc[i]

            if (applyNr) {
                // Filtre passe-haut 1er ordre
                val hpL = hpAlpha * (dspState.hpPrevOutL + voiceL - dspState.hpPrevInL)
                val hpR = hpAlpha * (dspState.hpPrevOutR + voiceR - dspState.hpPrevInR)
                dspState.hpPrevInL = voiceL
                dspState.hpPrevInR = voiceR
                dspState.hpPrevOutL = hpL
                dspState.hpPrevOutR = hpR

                // Filtre passe-bas 1er ordre
                dspState.lpPrevL += lpAlpha * (hpL - dspState.lpPrevL)
                dspState.lpPrevR += lpAlpha * (hpR - dspState.lpPrevR)

                // Porte de bruit (Noise Gate) douce avec suiveur d'enveloppe
                val env = 0.5f * (abs(dspState.lpPrevL) + abs(dspState.lpPrevR))
                dspState.gateEnv = 0.992f * dspState.gateEnv + 0.008f * env
                val targetGate = if (dspState.gateEnv >= gateThreshold) 1f else 0.08f
                dspState.gateGain = 0.985f * dspState.gateGain + 0.015f * targetGate

                voiceL = dspState.lpPrevL * dspState.gateGain
                voiceR = dspState.lpPrevR * dspState.gateGain
            }

            // Ducking automatique : baisse la musique quand la récitation/voix est présente
            val speechLevel = speechEnergyAcc[i]
            dspState.duckEnvelope = if (speechLevel > 0.018f) {
                0.98f * dspState.duckEnvelope + 0.02f * 1f
            } else {
                0.9992f * dspState.duckEnvelope
            }
            val duckFactor = if (processing.duckingEnabled) {
                (1f - processing.duckingAmount.coerceIn(0f, 0.92f) * dspState.duckEnvelope).coerceIn(0.08f, 1f)
            } else {
                1f
            }

            val mixedL = (voiceL + musicLeftAcc[i] * duckFactor).coerceIn(-1f, 1f)
            val mixedR = (voiceR + musicRightAcc[i] * duckFactor).coerceIn(-1f, 1f)

            outStereo[i * 2] = (mixedL * 32767f).toInt().toShort()
            outStereo[i * 2 + 1] = (mixedR * 32767f).toInt().toShort()
        }
    }

    private fun computeHighPassAlpha(cutoffHz: Float): Float {
        val fc = cutoffHz.coerceIn(20f, 1000f)
        val rc = 1.0 / (2.0 * PI * fc)
        val dt = 1.0 / SAMPLE_RATE
        return (rc / (rc + dt)).toFloat()
    }

    private fun computeLowPassAlpha(cutoffHz: Float): Float {
        val fc = cutoffHz.coerceIn(1000f, 20000f)
        val rc = 1.0 / (2.0 * PI * fc)
        val dt = 1.0 / SAMPLE_RATE
        return (dt / (rc + dt)).toFloat()
    }

    private fun decodeToStereoPcm44100(uri: Uri): ShortArray {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return ShortArray(0)

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return ShortArray(0)
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val decodedChunks = ArrayList<ShortArray>()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shorts = ShortArray(info.size / 2)
                        outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        decodedChunks.add(shorts)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            codec.stop()
            codec.release()

            val totalShorts = decodedChunks.sumOf { it.size }
            val raw = ShortArray(totalShorts)
            var offset = 0
            for (c in decodedChunks) {
                System.arraycopy(c, 0, raw, offset, c.size)
                offset += c.size
            }
            resampleToStereo44100(raw, srcRate, srcChannels)
        } catch (_: Exception) {
            ShortArray(0)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun resampleToStereo44100(src: ShortArray, srcRate: Int, srcChannels: Int): ShortArray {
        if (src.isEmpty() || srcRate <= 0 || srcChannels <= 0) return ShortArray(0)
        val srcFrames = src.size / srcChannels
        if (srcRate == SAMPLE_RATE && srcChannels == CHANNELS) return src

        val dstFrames = ((srcFrames.toLong() * SAMPLE_RATE) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * CHANNELS)
        val ratio = srcRate.toDouble() / SAMPLE_RATE

        for (i in 0 until dstFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = (srcPos - idx0).toFloat()

            val l0 = src[idx0 * srcChannels].toFloat()
            val l1 = src[idx1 * srcChannels].toFloat()
            val l = (l0 + (l1 - l0) * frac).toInt().coerceIn(-32768, 32767).toShort()

            val r = if (srcChannels >= 2) {
                val r0 = src[idx0 * srcChannels + 1].toFloat()
                val r1 = src[idx1 * srcChannels + 1].toFloat()
                (r0 + (r1 - r0) * frac).toInt().coerceIn(-32768, 32767).toShort()
            } else {
                l
            }

            out[i * 2] = l
            out[i * 2 + 1] = r
        }
        return out
    }
}

class DspFilterState {
    var hpPrevInL = 0f
    var hpPrevInR = 0f
    var hpPrevOutL = 0f
    var hpPrevOutR = 0f
    var lpPrevL = 0f
    var lpPrevR = 0f
    var gateEnv = 0f
    var gateGain = 1f
    var eqLow = 0f
    var duckEnvelope = 0f
}
