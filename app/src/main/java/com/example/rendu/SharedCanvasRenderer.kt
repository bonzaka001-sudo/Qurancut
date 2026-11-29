package com.example.rendu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.EffectPreset
import com.example.data.model.FilterPreset
import com.example.data.model.ProjectDocument
import com.example.data.model.QuranEvent
import com.example.data.model.StickerOverlayClip
import com.example.data.model.TextAnimationType
import com.example.data.model.TextOverlayClip
import com.example.data.model.VideoClip
import com.example.legendes.WordGroup
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * MOTEUR DE RENDU UNIQUE (PARTAGÉ ENTRE L'APERÇU ET L'EXPORT MP4).
 * Garantit que le résultat exporté est strictement identique à l'aperçu vidéo.
 *
 * RÈGLES CORANIQUES STRICTES :
 * - Police « Amiri Quran » chargée avant tout dessin coranique ;
 * - Direction de droite à gauche (TextDirectionHeuristics.RTL) ;
 * - Aucune modification ou transformation des caractères arabes du champ "raw".
 */
class SharedCanvasRenderer(private val context: Context) {

    private val amiriQuranTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.amiri_quran) ?: Typeface.DEFAULT

    private val plusJakartaTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT_BOLD

    private val interTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF

    private val customFontCache = mutableMapOf<String, Typeface>()

    private fun resolveNonQuranTypeface(fontName: String, fallback: Typeface): Typeface {
        return when {
            fontName == "PlusJakarta" -> plusJakartaTypeface
            fontName == "Inter" -> interTypeface
            fontName == "Serif" -> Typeface.SERIF
            fontName == "Monospace" -> Typeface.MONOSPACE
            fontName.startsWith("libfont:") -> {
                val fileName = fontName.removePrefix("libfont:")
                customFontCache[fileName]?.let { return it }
                val file = File(File(context.filesDir, "custom_fonts"), fileName)
                if (file.exists()) {
                    runCatching { Typeface.createFromFile(file) }.getOrNull()?.also { tf ->
                        customFontCache[fileName] = tf
                        return tf
                    }
                }
                fallback
            }
            else -> fallback
        }
    }

    private val bgPaint = Paint().apply { color = Color.BLACK }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val quranTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = amiriQuranTypeface
    }
    private val uiTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val strokeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        timeSec: Double,
        project: ProjectDocument,
        wordGroupsByEvent: Map<String, List<WordGroup>>,
        frameProvider: MediaFrameProvider,
        isExport: Boolean
    ) {
        if (width <= 0 || height <= 0) return

        // 1. Fond noir profond
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Clips vidéo / image + transitions en fondu enchaîné
        val activeClips = project.videoClips
            .filter { timeSec >= it.startTimeSec && timeSec <= it.startTimeSec + it.durationSec }
            .sortedBy { it.startTimeSec }

        if (activeClips.isEmpty() && project.videoClips.isEmpty()) {
            drawEmptyAtmosphere(canvas, width, height)
        } else {
            for (clip in activeClips) {
                val clipAlpha = computeClipTransitionAlpha(clip, activeClips, timeSec)
                drawVisualClip(
                    canvas = canvas,
                    width = width,
                    height = height,
                    clip = clip,
                    timeSec = timeSec,
                    alpha = clipAlpha,
                    project = project,
                    frameProvider = frameProvider,
                    isExport = isExport
                )
            }
        }

        // 3. Filtre / Effet global du projet
        applyFilterOverlay(canvas, width, height, project.globalFilter, project.globalFilterIntensity)
        applyEffectOverlay(canvas, width, height, project.globalEffect, project.globalEffectIntensity, timeSec, project.totalDurationSec)

        // 4. Légendes coraniques (Partie 4 — le cœur de l'application)
        drawQuranLegends(
            canvas = canvas,
            width = width,
            height = height,
            timeSec = timeSec,
            project = project,
            wordGroupsByEvent = wordGroupsByEvent
        )

        // 5. Textes libres (Partie 7 — jamais utilisés pour du texte coranique)
        for (textClip in project.textOverlays) {
            if (timeSec >= textClip.startTimeSec && timeSec <= textClip.startTimeSec + textClip.durationSec) {
                drawFreeTextOverlay(canvas, width, height, textClip, timeSec)
            }
        }

        // 6. Stickers (Partie 7)
        for (sticker in project.stickerOverlays) {
            if (timeSec >= sticker.startTimeSec && timeSec <= sticker.startTimeSec + sticker.durationSec) {
                drawStickerOverlay(canvas, width, height, sticker, frameProvider)
            }
        }

        // 7. Sous-titres automatiques hors Coran (Partie 9)
        drawAutoSubtitles(canvas, width, height, timeSec, project)
    }

    private fun drawEmptyAtmosphere(canvas: Canvas, width: Int, height: Int) {
        val grad = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF0E121A.toInt(), 0xFF171D29.toInt(), 0xFF0A0C10.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
        overlayPaint.shader = grad
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)
        overlayPaint.shader = null
    }

    private fun computeClipTransitionAlpha(
        clip: VideoClip,
        activeClips: List<VideoClip>,
        timeSec: Double
    ): Float {
        if (activeClips.size <= 1) return 1f
        val fade = clip.transitionFadeSec.toDouble().coerceIn(0.0, 1.0)
        if (fade <= 0.01) return 1f
        val elapsed = timeSec - clip.startTimeSec
        val remaining = (clip.startTimeSec + clip.durationSec) - timeSec
        val fadeInAlpha = if (elapsed < fade) (elapsed / fade).toFloat() else 1f
        val fadeOutAlpha = if (remaining < fade) (remaining / fade).toFloat() else 1f
        return min(fadeInAlpha, fadeOutAlpha).coerceIn(0f, 1f)
    }

    private fun drawVisualClip(
        canvas: Canvas,
        width: Int,
        height: Int,
        clip: VideoClip,
        timeSec: Double,
        alpha: Float,
        project: ProjectDocument,
        frameProvider: MediaFrameProvider,
        isExport: Boolean
    ) {
        val localTime = (timeSec - clip.startTimeSec).coerceAtLeast(0.0)
        val sourceTime = clip.trimStartSec + localTime * clip.speed
        val bmp = if (clip.isImage) {
            frameProvider.getImageBitmap(clip.uriString, width, height)
        } else {
            frameProvider.getVideoFrame(clip.uriString, sourceTime, width, height, exactFrame = isExport)
        } ?: return

        val effectiveFilter = if (clip.filterPreset != FilterPreset.AUCUN) clip.filterPreset else project.globalFilter
        val effectiveFilterIntensity = if (clip.filterPreset != FilterPreset.AUCUN) clip.filterIntensity else project.globalFilterIntensity
        val effectiveEffect = if (clip.effectPreset != EffectPreset.AUCUN) clip.effectPreset else project.globalEffect
        val effectiveEffectIntensity = if (clip.effectPreset != EffectPreset.AUCUN) clip.effectIntensity else project.globalEffectIntensity

        val drawBitmap = if (effectiveEffect == EffectPreset.FLOU && effectiveEffectIntensity > 0.05f) {
            createSoftBlurBitmap(bmp, effectiveEffectIntensity)
        } else {
            bmp
        }

        bitmapPaint.reset()
        bitmapPaint.isAntiAlias = true
        bitmapPaint.isFilterBitmap = true
        bitmapPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        bitmapPaint.colorFilter = buildColorFilter(effectiveFilter, effectiveFilterIntensity)

        // Effet Ken Burns (zoom lent progressif sur le clip)
        val clipProgress = (localTime / clip.durationSec.coerceAtLeast(0.1)).toFloat().coerceIn(0f, 1f)
        val kenBurnsScale = if (effectiveEffect == EffectPreset.KEN_BURNS) {
            1f + 0.14f * effectiveEffectIntensity * clipProgress
        } else {
            1f
        }

        val matrix = Matrix()
        val bw = drawBitmap.width.toFloat().coerceAtLeast(1f)
        val bh = drawBitmap.height.toFloat().coerceAtLeast(1f)
        val rotated90 = (clip.rotationDeg % 180) != 0
        val effW = if (rotated90) bh else bw
        val effH = if (rotated90) bw else bh

        // Recadrage "cover" sans déformation pour remplir tout l'écran
        val baseScale = max(width.toFloat() / effW, height.toFloat() / effH)
        val totalScale = baseScale * clip.zoom.coerceIn(0.5f, 4f) * kenBurnsScale

        matrix.postTranslate(-bw / 2f, -bh / 2f)
        if (clip.mirrorH) {
            matrix.postScale(-1f, 1f)
        }
        if (clip.rotationDeg != 0) {
            matrix.postRotate(clip.rotationDeg.toFloat())
        }
        matrix.postScale(totalScale, totalScale)
        matrix.postTranslate(
            width / 2f + clip.panX * width * 0.35f,
            height / 2f + clip.panY * height * 0.35f
        )

        canvas.save()
        canvas.drawBitmap(drawBitmap, matrix, bitmapPaint)
        canvas.restore()

        if (drawBitmap !== bmp) {
            drawBitmap.recycle()
        }

        if (clip.filterPreset != FilterPreset.AUCUN) {
            applyFilterOverlay(canvas, width, height, clip.filterPreset, clip.filterIntensity)
        }
        if (clip.effectPreset != EffectPreset.AUCUN && clip.effectPreset != project.globalEffect) {
            applyEffectOverlay(canvas, width, height, clip.effectPreset, clip.effectIntensity, localTime, clip.durationSec)
        }
    }

    private fun buildColorFilter(preset: FilterPreset, intensity: Float): ColorMatrixColorFilter? {
        val t = intensity.coerceIn(0f, 1f)
        if (preset == FilterPreset.AUCUN || preset == FilterPreset.VIGNETTE || t <= 0.01f) return null
        val cm = ColorMatrix()
        when (preset) {
            FilterPreset.NOIR_ET_BLANC -> cm.setSaturation(1f - t)
            FilterPreset.SEPIA -> {
                val sep = ColorMatrix()
                sep.setSaturation(1f - t * 0.85f)
                val warm = ColorMatrix(
                    floatArrayOf(
                        1f + 0.18f * t, 0f, 0f, 0f, 12f * t,
                        0f, 1f + 0.05f * t, 0f, 0f, 5f * t,
                        0f, 0f, 1f - 0.25f * t, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(sep)
                cm.postConcat(warm)
            }
            FilterPreset.FROID -> cm.set(
                floatArrayOf(
                    1f - 0.12f * t, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 4f * t,
                    0f, 0f, 1f + 0.2f * t, 0f, 14f * t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.CHAUD -> cm.set(
                floatArrayOf(
                    1f + 0.18f * t, 0f, 0f, 0f, 14f * t,
                    0f, 1f + 0.06f * t, 0f, 0f, 5f * t,
                    0f, 0f, 1f - 0.16f * t, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.CONTRASTE -> {
                val scale = 1f + 0.55f * t
                val translate = (-0.5f * scale + 0.5f) * 255f
                cm.set(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, translate,
                        0f, scale, 0f, 0f, translate,
                        0f, 0f, scale, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            FilterPreset.CINEMA -> {
                cm.setSaturation(1f - 0.2f * t)
                val tealGold = ColorMatrix(
                    floatArrayOf(
                        1f + 0.08f * t, 0f, 0f, 0f, -6f * t,
                        0f, 1f + 0.03f * t, 0f, 0f, -4f * t,
                        0f, 0f, 1f + 0.12f * t, 0f, 8f * t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(tealGold)
            }
            FilterPreset.RETRO -> {
                cm.setSaturation(1f - 0.35f * t)
                val fade = ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, 18f * t,
                        0f, 1f - 0.05f * t, 0f, 0f, 12f * t,
                        0f, 0f, 1f - 0.15f * t, 0f, 20f * t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(fade)
            }
            FilterPreset.LUMINEUX -> {
                val boost = 28f * t
                cm.set(
                    floatArrayOf(
                        1f + 0.1f * t, 0f, 0f, 0f, boost,
                        0f, 1f + 0.1f * t, 0f, 0f, boost,
                        0f, 0f, 1f + 0.1f * t, 0f, boost,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            else -> Unit
        }
        return ColorMatrixColorFilter(cm)
    }

    private fun applyFilterOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        preset: FilterPreset,
        intensity: Float
    ) {
        if (preset == FilterPreset.VIGNETTE || preset == FilterPreset.CINEMA) {
            val alpha = ((if (preset == FilterPreset.VIGNETTE) 0.78f else 0.42f) * intensity).coerceIn(0f, 0.9f)
            val rad = RadialGradient(
                width / 2f,
                height / 2f,
                max(width, height) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.argb((alpha * 255).toInt(), 0, 0, 0)),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            overlayPaint.shader = rad
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)
            overlayPaint.shader = null
        }
    }

    private fun applyEffectOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        effect: EffectPreset,
        intensity: Float,
        timeSec: Double,
        durationSec: Double
    ) {
        val t = intensity.coerceIn(0f, 1f)
        if (effect == EffectPreset.AUCUN || effect == EffectPreset.KEN_BURNS || t <= 0.01f) return

        when (effect) {
            EffectPreset.FLOU -> Unit // Géré directement sur le bitmap via createSoftBlurBitmap
            EffectPreset.LUEUR -> {
                val glow = RadialGradient(
                    width / 2f,
                    height * 0.39f,
                    width * 0.65f,
                    intArrayOf(
                        Color.argb((t * 70f).toInt(), 212, 175, 55),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                overlayPaint.shader = glow
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)
                overlayPaint.shader = null
            }
            EffectPreset.GRAIN_FILM -> {
                val seed = (timeSec * 24.0).toInt()
                val rnd = Random(seed)
                overlayPaint.color = Color.argb((t * 36f).toInt(), 255, 255, 255)
                val count = (120 * t).toInt().coerceAtLeast(20)
                for (i in 0 until count) {
                    val x = rnd.nextFloat() * width
                    val y = rnd.nextFloat() * height
                    canvas.drawCircle(x, y, 1.3f, overlayPaint)
                }
            }
            EffectPreset.FONDU_NOIR -> {
                val fadeWindow = 1.2 * t.coerceAtLeast(0.25f)
                val fadeIn = (timeSec / fadeWindow).toFloat().coerceIn(0f, 1f)
                val fadeOut = ((durationSec - timeSec) / fadeWindow).toFloat().coerceIn(0f, 1f)
                val darkness = 1f - min(fadeIn, fadeOut)
                if (darkness > 0.01f) {
                    overlayPaint.color = Color.argb((darkness * 255).toInt(), 0, 0, 0)
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)
                }
            }
            else -> Unit
        }
    }

    private fun drawQuranLegends(
        canvas: Canvas,
        width: Int,
        height: Int,
        timeSec: Double,
        project: ProjectDocument,
        wordGroupsByEvent: Map<String, List<WordGroup>>
    ) {
        val activeEvent: QuranEvent = project.quranEvents.firstOrNull {
            timeSec >= it.debut && timeSec <= it.fin
        } ?: return

        val groups = wordGroupsByEvent[activeEvent.id].orEmpty()
        if (groups.isEmpty()) return

        val activeGroup = groups.firstOrNull { timeSec >= it.debut && timeSec <= it.fin }
            ?: groups.minByOrNull { group ->
                when {
                    timeSec < group.debut -> group.debut - timeSec
                    timeSec > group.fin -> timeSec - group.fin
                    else -> 0.0
                }
            } ?: return

        val style = project.legendStyle
        val fadeSec = (style.fadeDurationMs / 1000.0).coerceAtLeast(0.01)
        val fadeIn = ((timeSec - activeGroup.debut) / fadeSec).toFloat().coerceIn(0f, 1f)
        val fadeOut = ((activeGroup.fin - timeSec) / fadeSec).toFloat().coerceIn(0f, 1f)
        val groupAlpha = min(fadeIn, fadeOut).coerceIn(0f, 1f)

        val (fullText, wordRanges) = activeGroup.buildDisplayData()
        if (fullText.isEmpty()) return

        val spannable = SpannableStringBuilder(fullText)
        val baseColor = style.textColorHex.toInt()
        spannable.setSpan(
            ForegroundColorSpan(baseColor),
            0,
            spannable.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        if (style.highlightWordByWord) {
            val activeWordIdx = activeGroup.words.indexOfFirst { w ->
                timeSec >= w.debut && timeSec <= w.fin
            }
            if (activeWordIdx in wordRanges.indices) {
                val range = wordRanges[activeWordIdx]
                spannable.setSpan(
                    ForegroundColorSpan(style.highlightColorHex.toInt()),
                    range.first,
                    range.last + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        quranTextPaint.reset()
        quranTextPaint.isAntiAlias = true
        quranTextPaint.typeface = amiriQuranTypeface
        quranTextPaint.textSize = (width * style.fontSizePercent.coerceIn(0.03f, 0.14f))
        quranTextPaint.color = baseColor
        quranTextPaint.alpha = (groupAlpha * 255f).toInt().coerceIn(0, 255)
        if (style.shadowEnabled) {
            quranTextPaint.setShadowLayer(
                width * 0.008f,
                0f,
                width * 0.003f,
                Color.argb((groupAlpha * 190).toInt(), 0, 0, 0)
            )
        } else {
            quranTextPaint.clearShadowLayer()
        }

        val maxTextWidth = (width * 0.86f).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder.obtain(
            spannable,
            0,
            spannable.length,
            quranTextPaint,
            maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, 1.35f)
            .setIncludePad(true)
            .build()

        val centerX = (width - maxTextWidth) / 2f
        val centerY = height * style.verticalPositionPercent.coerceIn(0.1f, 0.85f) - layout.height / 2f

        canvas.save()
        canvas.translate(centerX, centerY)
        layout.draw(canvas)
        canvas.restore()

        // Option : Titre (nom de la sourate + numéro du verset) en haut
        if (style.showTitle && activeEvent.titre.isNotBlank()) {
            drawBadgeText(
                canvas = canvas,
                width = width,
                text = activeEvent.titre,
                centerY = height * 0.085f,
                alpha = groupAlpha,
                isRtl = true,
                textSizePx = width * 0.032f,
                textColor = 0xFFF0D475.toInt(),
                bgColor = Color.argb((groupAlpha * 135).toInt(), 10, 12, 16)
            )
        }

        // Option : Traduction française en bas
        if (style.showTranslation && activeEvent.traduction.isNotBlank()) {
            drawBadgeText(
                canvas = canvas,
                width = width,
                text = activeEvent.traduction,
                centerY = height * 0.83f,
                alpha = groupAlpha,
                isRtl = false,
                textSizePx = width * 0.034f,
                textColor = Color.WHITE,
                bgColor = Color.argb((groupAlpha * 150).toInt(), 10, 12, 16)
            )
        }
    }

    private fun drawBadgeText(
        canvas: Canvas,
        width: Int,
        text: String,
        centerY: Float,
        alpha: Float,
        isRtl: Boolean,
        textSizePx: Float,
        textColor: Int,
        bgColor: Int,
        typeface: Typeface = interTypeface
    ) {
        uiTextPaint.reset()
        uiTextPaint.isAntiAlias = true
        uiTextPaint.typeface = typeface
        uiTextPaint.textSize = textSizePx
        uiTextPaint.color = textColor
        uiTextPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        uiTextPaint.setShadowLayer(4f, 0f, 2f, Color.argb((alpha * 180).toInt(), 0, 0, 0))

        val maxW = (width * 0.88f).toInt().coerceAtLeast(80)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, uiTextPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(0f, 1.15f)
            .build()

        var maxLineW = 0f
        for (i in 0 until layout.lineCount) {
            maxLineW = max(maxLineW, layout.getLineWidth(i))
        }
        val padX = width * 0.035f
        val padY = width * 0.018f
        val boxLeft = (width - maxLineW) / 2f - padX
        val boxRight = (width + maxLineW) / 2f + padX
        val boxTop = centerY - layout.height / 2f - padY
        val boxBottom = centerY + layout.height / 2f + padY

        overlayPaint.color = bgColor
        canvas.drawRoundRect(
            RectF(boxLeft, boxTop, boxRight, boxBottom),
            width * 0.025f,
            width * 0.025f,
            overlayPaint
        )

        canvas.save()
        canvas.translate((width - maxW) / 2f, centerY - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawFreeTextOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        clip: TextOverlayClip,
        timeSec: Double
    ) {
        val elapsed = (timeSec - clip.startTimeSec).toFloat().coerceAtLeast(0f)
        val remaining = ((clip.startTimeSec + clip.durationSec) - timeSec).toFloat().coerceAtLeast(0f)
        val animWindow = 0.4f.coerceAtMost((clip.durationSec / 2.0).toFloat())

        val inProg = if (animWindow > 0f) (elapsed / animWindow).coerceIn(0f, 1f) else 1f
        val outProg = if (animWindow > 0f) (remaining / animWindow).coerceIn(0f, 1f) else 1f
        val alphaFactor = if (clip.animation == TextAnimationType.FONDU) min(inProg, outProg) else 1f
        val scaleFactor = if (clip.animation == TextAnimationType.ZOOM) 0.65f + 0.35f * min(inProg, outProg) else 1f
        val slideOffset = if (clip.animation == TextAnimationType.GLISSEMENT) (1f - inProg) * height * 0.06f else 0f

        val displayedText = if (clip.animation == TextAnimationType.MACHINE_A_ECRIRE) {
            val typeDuration = (clip.durationSec * 0.65).coerceAtLeast(0.4)
            val charCount = ((elapsed / typeDuration) * clip.text.length).toInt().coerceIn(1, clip.text.length)
            clip.text.substring(0, charCount)
        } else {
            clip.text
        }
        if (displayedText.isEmpty()) return

        val tf = resolveNonQuranTypeface(clip.fontName, plusJakartaTypeface)

        val maxW = (width * 0.85f).toInt().coerceAtLeast(80)
        val textSize = width * clip.fontSizePercent.coerceIn(0.02f, 0.14f)

        uiTextPaint.reset()
        uiTextPaint.isAntiAlias = true
        uiTextPaint.typeface = tf
        uiTextPaint.textSize = textSize
        uiTextPaint.color = clip.colorHex.toInt()
        uiTextPaint.alpha = (alphaFactor * 255).toInt().coerceIn(0, 255)
        if (clip.shadowEnabled) {
            uiTextPaint.setShadowLayer(6f, 0f, 3f, Color.argb((alphaFactor * 180).toInt(), 0, 0, 0))
        }

        val fillLayout = StaticLayout.Builder.obtain(displayedText, 0, displayedText.length, uiTextPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()

        canvas.save()
        val cx = width * clip.xPercent
        val cy = height * clip.yPercent + slideOffset
        canvas.translate(cx, cy)
        canvas.scale(scaleFactor, scaleFactor)
        canvas.translate(-maxW / 2f, -fillLayout.height / 2f)

        if (clip.strokeWidthPx > 0.2f) {
            strokeTextPaint.reset()
            strokeTextPaint.isAntiAlias = true
            strokeTextPaint.typeface = tf
            strokeTextPaint.textSize = textSize
            strokeTextPaint.style = Paint.Style.STROKE
            strokeTextPaint.strokeWidth = clip.strokeWidthPx * (width / 720f)
            strokeTextPaint.color = clip.strokeColorHex.toInt()
            strokeTextPaint.alpha = (alphaFactor * 255).toInt().coerceIn(0, 255)
            val strokeLayout = StaticLayout.Builder.obtain(displayedText, 0, displayedText.length, strokeTextPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            strokeLayout.draw(canvas)
        }

        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawStickerOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        sticker: StickerOverlayClip,
        frameProvider: MediaFrameProvider
    ) {
        val targetPx = (width * sticker.scale.coerceIn(0.08f, 0.8f)).toInt()
        val bmp = frameProvider.getImageBitmap(sticker.uriString, targetPx, targetPx) ?: return

        val desiredW = width * sticker.scale.coerceIn(0.08f, 0.8f)
        val scale = desiredW / bmp.width.toFloat().coerceAtLeast(1f)

        canvas.save()
        canvas.translate(width * sticker.xPercent, height * sticker.yPercent)
        canvas.rotate(sticker.rotationDeg)
        canvas.scale(scale, scale)
        bitmapPaint.reset()
        bitmapPaint.isAntiAlias = true
        bitmapPaint.isFilterBitmap = true
        canvas.drawBitmap(bmp, -bmp.width / 2f, -bmp.height / 2f, bitmapPaint)
        canvas.restore()
    }

    private fun drawAutoSubtitles(
        canvas: Canvas,
        width: Int,
        height: Int,
        timeSec: Double,
        project: ProjectDocument
    ) {
        val activeSub = project.autoSubtitles.firstOrNull {
            timeSec >= it.startTimeSec && timeSec <= it.endTimeSec
        } ?: return

        val style = project.autoSubtitleStyle
        val display = if (style.showTranslation && activeSub.translatedText.isNotBlank()) {
            activeSub.translatedText
        } else {
            activeSub.text
        }
        if (display.isBlank()) return

        val elapsed = (timeSec - activeSub.startTimeSec).toFloat().coerceAtLeast(0f)
        val remaining = (activeSub.endTimeSec - timeSec).toFloat().coerceAtLeast(0f)
        val fade = min(elapsed / 0.25f, remaining / 0.25f).coerceIn(0f, 1f)
        val alpha = if (style.animation == TextAnimationType.FONDU) fade else 1f
        val slideOffset = if (style.animation == TextAnimationType.GLISSEMENT) {
            (1f - (elapsed / 0.3f).coerceIn(0f, 1f)) * height * 0.04f
        } else 0f

        val finalText = if (style.animation == TextAnimationType.MACHINE_A_ECRIRE) {
            val dur = (activeSub.endTimeSec - activeSub.startTimeSec).coerceAtLeast(0.4) * 0.7
            val chars = ((elapsed / dur) * display.length).toInt().coerceIn(1, display.length)
            display.substring(0, chars)
        } else display

        val tf = resolveNonQuranTypeface(style.fontName, interTypeface)
        drawBadgeText(
            canvas = canvas,
            width = width,
            text = finalText,
            centerY = height * style.yPercent.coerceIn(0.15f, 0.90f) + slideOffset,
            alpha = alpha,
            isRtl = false,
            textSizePx = width * style.fontSizePercent,
            textColor = style.textColorHex.toInt(),
            bgColor = style.backgroundColorHex.toInt(),
            typeface = tf
        )
    }

    private fun createSoftBlurBitmap(source: Bitmap, intensity: Float): Bitmap {
        val divisor = (4f + intensity * 14f).toInt().coerceIn(2, 20)
        val smallW = (source.width / divisor).coerceAtLeast(16)
        val smallH = (source.height / divisor).coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val blurred = Bitmap.createScaledBitmap(small, source.width, source.height, true)
        if (small !== blurred && small !== source) {
            small.recycle()
        }
        return blurred
    }
}
