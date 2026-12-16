package com.flowmessage.ui.avatar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.flowmessage.data.model.ContactAvatarStyle

/**
 * Fully offline, deterministic Kotlin avatar illustration engine inspired by DiceBear styles.
 * All geometry, palettes, and rendering are self-contained with zero network or WebView dependencies.
 */
object OfflineAvatarEngine {

    const val ENGINE_VERSION = 1

    internal class DeterministicPrng(seed: Long) {
        private var state: Long = seed xor -7046029254386353131L

        fun nextLong(): Long {
            state += -7046029254386353131L
            var z = state
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }

        fun nextInt(bound: Int): Int {
            if (bound <= 1) return 0
            val r = nextLong() ushr 1
            return (r % bound).toInt()
        }

        fun nextBoolean(probabilityPercent: Int = 50): Boolean =
            nextInt(100) < probabilityPercent

        fun <T> pick(items: List<T>): T = items[nextInt(items.size)]
    }

    internal data class AvatarTraits(
        val bgIndex: Int,
        val primaryIndex: Int,
        val secondaryIndex: Int,
        val hairIndex: Int,
        val eyeIndex: Int,
        val mouthIndex: Int,
        val accessoryIndex: Int
    )

    internal fun resolveTraits(seed: Long, style: ContactAvatarStyle): AvatarTraits {
        val styleSalt = style.id.hashCode().toLong() * 0x517CC1B727220A95L
        val prng = DeterministicPrng(seed xor styleSalt)
        return AvatarTraits(
            bgIndex = prng.nextInt(8),
            primaryIndex = prng.nextInt(8),
            secondaryIndex = prng.nextInt(8),
            hairIndex = prng.nextInt(6),
            eyeIndex = prng.nextInt(5),
            mouthIndex = prng.nextInt(5),
            accessoryIndex = prng.nextInt(6)
        )
    }

    private val PASTEL_BGS = listOf(
        0xFFDCEEFB.toInt(), 0xFFE8E2F8.toInt(), 0xFFFDE2E4.toInt(), 0xFFD8F3DC.toInt(),
        0xFFFFF1D0.toInt(), 0xFFE0F2FE.toInt(), 0xFFFCE7F3.toInt(), 0xFFEDE9FE.toInt()
    )

    private val VIVID_BGS = listOf(
        0xFF3B82F6.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFF10B981.toInt(),
        0xFFF59E0B.toInt(), 0xFF06B6D4.toInt(), 0xFF6366F1.toInt(), 0xFFEF4444.toInt()
    )

    private val NOTION_BGS = listOf(
        0xFFFAF8F5.toInt(), 0xFFF5F3FF.toInt(), 0xFFF0FDF4.toInt(), 0xFFFFFBEB.toInt(),
        0xFFFDF2F8.toInt(), 0xFFF0F9FF.toInt(), 0xFFF5F5F4.toInt(), 0xFFFEF2F2.toInt()
    )

    private val SKIN_TONES = listOf(
        0xFFF8D9C6.toInt(), 0xFFF0C4A0.toInt(), 0xFFE0A981.toInt(), 0xFFC6865C.toInt(),
        0xFF9C6140.toInt(), 0xFF70422A.toInt(), 0xFFFFE0CE.toInt(), 0xFFD49A73.toInt()
    )

    private val HAIR_COLORS = listOf(
        0xFF1E293B.toInt(), 0xFF3B2820.toInt(), 0xFF6B3E26.toInt(), 0xFFB87333.toInt(),
        0xFFE2B15B.toInt(), 0xFF7C3AED.toInt(), 0xFFBE123C.toInt(), 0xFF475569.toInt()
    )

    private val OUTFIT_COLORS = listOf(
        0xFF2563EB.toInt(), 0xFF059669.toInt(), 0xFFDB2777.toInt(), 0xFFD97706.toInt(),
        0xFF7C3AED.toInt(), 0xFF0891B2.toInt(), 0xFFDC2626.toInt(), 0xFF334155.toInt()
    )

    private val MONO_BGS = listOf(
        0xFFE4E4E7.toInt(), 0xFFD4D4D8.toInt(), 0xFF27272A.toInt(), 0xFF3F3F46.toInt(),
        0xFFE5E5E5.toInt(), 0xFFD1D5DB.toInt(), 0xFF1F2937.toInt(), 0xFFF4F4F5.toInt()
    )

    fun renderToBitmap(
        seed: Long,
        style: ContactAvatarStyle,
        sizePx: Int = 128,
        isMonochrome: Boolean = false
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val traits = resolveTraits(seed, style)
        val prng = DeterministicPrng(seed xor (style.id.hashCode().toLong() shl 16))

        when (style) {
            ContactAvatarStyle.AVATAAARS -> drawAvataaars(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.LORELEI -> drawLorelei(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.PERSONAS -> drawPersonas(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.NOTIONISTS -> drawNotionists(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.ADVENTURER -> drawAdventurer(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.BOTTTS -> drawBottts(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            ContactAvatarStyle.PIXEL_ART -> drawPixelArt(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
            else -> drawPersonas(canvas, sizePx.toFloat(), traits, prng, isMonochrome)
        }
        return bitmap
    }

    private fun resolveColor(palette: List<Int>, idx: Int, isMonochrome: Boolean): Int {
        val c = palette[idx % palette.size]
        if (!isMonochrome) return c
        val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).toInt().coerceIn(0, 255)
        return Color.rgb(lum, lum, lum)
    }

    private fun paint(color: Int, strokeWidth: Float = 0f, isStroke: Boolean = false): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            if (isStroke) {
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            } else {
                style = Paint.Style.FILL
            }
        }
    }

    // 1. AVATAAARS: Friendly cartoon human portraits
    private fun drawAvataaars(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else PASTEL_BGS[t.bgIndex]
        val skin = resolveColor(SKIN_TONES, t.primaryIndex, mono)
        val hair = resolveColor(HAIR_COLORS, t.hairIndex, mono)
        val shirt = resolveColor(OUTFIT_COLORS, t.secondaryIndex, mono)

        canvas.drawColor(bg)

        // Shoulders & shirt
        canvas.drawCircle(s * 0.50f, s * 0.98f, s * 0.36f, paint(shirt))
        // Collar V-neck
        val collar = Path().apply {
            moveTo(s * 0.38f, s * 0.72f)
            lineTo(s * 0.50f, s * 0.84f)
            lineTo(s * 0.62f, s * 0.72f)
            close()
        }
        canvas.drawPath(collar, paint(Color.WHITE))

        // Neck
        canvas.drawRoundRect(RectF(s * 0.43f, s * 0.62f, s * 0.57f, s * 0.78f), s * 0.06f, s * 0.06f, paint(skin))

        // Back hair for long styles
        if (t.hairIndex % 3 == 1) {
            canvas.drawRoundRect(RectF(s * 0.24f, s * 0.24f, s * 0.76f, s * 0.70f), s * 0.22f, s * 0.22f, paint(hair))
        }

        // Ears
        canvas.drawCircle(s * 0.29f, s * 0.48f, s * 0.055f, paint(skin))
        canvas.drawCircle(s * 0.71f, s * 0.48f, s * 0.055f, paint(skin))

        // Head
        canvas.drawOval(RectF(s * 0.30f, s * 0.25f, s * 0.70f, s * 0.68f), paint(skin))

        // Hair crown variants
        when (t.hairIndex % 4) {
            0 -> { // Side-swept bangs
                val p = Path().apply {
                    addArc(RectF(s * 0.28f, s * 0.19f, s * 0.72f, s * 0.52f), 180f, 180f)
                    lineTo(s * 0.56f, s * 0.36f)
                    close()
                }
                canvas.drawPath(p, paint(hair))
            }
            1 -> { // Rounded parted bob
                canvas.drawArc(RectF(s * 0.27f, s * 0.19f, s * 0.73f, s * 0.48f), 180f, 180f, true, paint(hair))
            }
            2 -> { // Curly top
                for (i in 0..3) {
                    canvas.drawCircle(s * (0.34f + i * 0.105f), s * 0.25f, s * 0.08f, paint(hair))
                }
            }
            else -> { // Spiky / short crop
                val p = Path().apply {
                    moveTo(s * 0.30f, s * 0.34f)
                    lineTo(s * 0.36f, s * 0.18f)
                    lineTo(s * 0.45f, s * 0.25f)
                    lineTo(s * 0.53f, s * 0.16f)
                    lineTo(s * 0.62f, s * 0.25f)
                    lineTo(s * 0.70f, s * 0.34f)
                    close()
                }
                canvas.drawPath(p, paint(hair))
            }
        }

        // Eyes & brows
        val ink = 0xFF1E293B.toInt()
        if (t.eyeIndex == 2) {
            // Happy closed-arc eyes
            canvas.drawArc(RectF(s * 0.37f, s * 0.43f, s * 0.45f, s * 0.49f), 190f, 160f, false, paint(ink, s * 0.025f, true))
            canvas.drawArc(RectF(s * 0.55f, s * 0.43f, s * 0.63f, s * 0.49f), 190f, 160f, false, paint(ink, s * 0.025f, true))
        } else {
            canvas.drawCircle(s * 0.41f, s * 0.46f, s * 0.028f, paint(ink))
            canvas.drawCircle(s * 0.59f, s * 0.46f, s * 0.028f, paint(ink))
        }
        canvas.drawLine(s * 0.36f, s * 0.40f, s * 0.45f, s * 0.39f, paint(hair, s * 0.022f, true))
        canvas.drawLine(s * 0.55f, s * 0.39f, s * 0.64f, s * 0.40f, paint(hair, s * 0.022f, true))

        // Glasses accessory
        if (t.accessoryIndex == 0 || prng.nextBoolean(25)) {
            val gPaint = paint(0xFF1E293B.toInt(), s * 0.022f, true)
            canvas.drawCircle(s * 0.41f, s * 0.46f, s * 0.062f, gPaint)
            canvas.drawCircle(s * 0.59f, s * 0.46f, s * 0.062f, gPaint)
            canvas.drawLine(s * 0.472f, s * 0.46f, s * 0.528f, s * 0.46f, gPaint)
        }

        // Smile
        canvas.drawArc(RectF(s * 0.42f, s * 0.51f, s * 0.58f, s * 0.60f), 15f, 150f, false, paint(ink, s * 0.026f, true))
    }

    // 2. LORELEI: Illustrated editorial portrait avatars
    private fun drawLorelei(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else PASTEL_BGS[(t.bgIndex + 2) % PASTEL_BGS.size]
        val skin = resolveColor(SKIN_TONES, t.primaryIndex, mono)
        val hair = resolveColor(HAIR_COLORS, (t.hairIndex + 1) % HAIR_COLORS.size, mono)
        val accent = resolveColor(OUTFIT_COLORS, t.secondaryIndex, mono)
        val ink = 0xFF1F2937.toInt()

        canvas.drawColor(bg)

        // Subtle backdrop halo
        canvas.drawCircle(s * 0.50f, s * 0.50f, s * 0.38f, paint(Color.argb(60, 255, 255, 255)))

        // Layered hair back
        canvas.drawOval(RectF(s * 0.22f, s * 0.20f, s * 0.78f, s * 0.76f), paint(hair))

        // Stylized neck & top
        canvas.drawRoundRect(RectF(s * 0.43f, s * 0.62f, s * 0.57f, s * 0.82f), s * 0.05f, s * 0.05f, paint(skin))
        canvas.drawCircle(s * 0.50f, s * 1.02f, s * 0.34f, paint(accent))

        // Oval editorial face
        canvas.drawOval(RectF(s * 0.31f, s * 0.27f, s * 0.69f, s * 0.69f), paint(skin))

        // Bangs / side sweep
        val bangs = Path().apply {
            moveTo(s * 0.29f, s * 0.42f)
            quadTo(s * 0.46f, s * 0.24f, s * 0.71f, s * 0.39f)
            quadTo(s * 0.68f, s * 0.21f, s * 0.50f, s * 0.20f)
            quadTo(s * 0.31f, s * 0.21f, s * 0.29f, s * 0.42f)
            close()
        }
        canvas.drawPath(bangs, paint(hair))

        // Almond eyes with subtle lashes
        val eyePaint = paint(ink)
        canvas.drawOval(RectF(s * 0.37f, s * 0.44f, s * 0.44f, s * 0.485f), eyePaint)
        canvas.drawOval(RectF(s * 0.56f, s * 0.44f, s * 0.63f, s * 0.485f), eyePaint)
        // Nose line
        canvas.drawLine(s * 0.50f, s * 0.46f, s * 0.49f, s * 0.53f, paint(ink, s * 0.016f, true))
        // Tinted lips
        val lipColor = if (mono) 0xFF52525B.toInt() else 0xFFE11D48.toInt()
        canvas.drawOval(RectF(s * 0.44f, s * 0.57f, s * 0.56f, s * 0.61f), paint(lipColor))

        // Earrings
        if (t.accessoryIndex % 2 == 0 || prng.nextBoolean(40)) {
            canvas.drawCircle(s * 0.30f, s * 0.53f, s * 0.025f, paint(accent))
            canvas.drawCircle(s * 0.70f, s * 0.53f, s * 0.025f, paint(accent))
        }
    }

    // 3. PERSONAS: Clean, modern geometric character portraits
    private fun drawPersonas(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else VIVID_BGS[t.bgIndex]
        val skin = resolveColor(SKIN_TONES, t.primaryIndex, mono)
        val hair = resolveColor(HAIR_COLORS, t.hairIndex, mono)
        val shirt = resolveColor(OUTFIT_COLORS, (t.secondaryIndex + 3) % OUTFIT_COLORS.size, mono)
        val ink = 0xFF0F172A.toInt()

        canvas.drawColor(bg)

        // Clean rounded shoulders
        canvas.drawRoundRect(RectF(s * 0.20f, s * 0.72f, s * 0.80f, s * 1.08f), s * 0.24f, s * 0.24f, paint(shirt))
        // Neck
        canvas.drawRoundRect(RectF(s * 0.44f, s * 0.60f, s * 0.56f, s * 0.76f), s * 0.04f, s * 0.04f, paint(skin))

        // Modern hair silhouette
        if (t.hairIndex % 2 == 0) {
            canvas.drawCircle(s * 0.50f, s * 0.40f, s * 0.25f, paint(hair))
        } else {
            canvas.drawRoundRect(RectF(s * 0.26f, s * 0.20f, s * 0.74f, s * 0.56f), s * 0.18f, s * 0.18f, paint(hair))
        }

        // Smooth pill-shaped head
        canvas.drawRoundRect(RectF(s * 0.32f, s * 0.28f, s * 0.68f, s * 0.67f), s * 0.17f, s * 0.17f, paint(skin))

        // Hair cap
        canvas.drawArc(RectF(s * 0.31f, s * 0.22f, s * 0.69f, s * 0.45f), 180f, 180f, true, paint(hair))

        // Minimalist eyes + subtle nose
        canvas.drawCircle(s * 0.42f, s * 0.47f, s * 0.025f, paint(ink))
        canvas.drawCircle(s * 0.58f, s * 0.47f, s * 0.025f, paint(ink))
        canvas.drawCircle(s * 0.50f, s * 0.52f, s * 0.018f, paint(Color.argb(45, 0, 0, 0)))

        // Friendly smile
        canvas.drawArc(RectF(s * 0.43f, s * 0.53f, s * 0.57f, s * 0.60f), 15f, 150f, false, paint(ink, s * 0.024f, true))

        // Optional glasses
        if (prng.nextBoolean(30)) {
            val gPaint = paint(ink, s * 0.02f, true)
            canvas.drawRoundRect(RectF(s * 0.35f, s * 0.42f, s * 0.48f, s * 0.51f), s * 0.03f, s * 0.03f, gPaint)
            canvas.drawRoundRect(RectF(s * 0.52f, s * 0.42f, s * 0.65f, s * 0.51f), s * 0.03f, s * 0.03f, gPaint)
            canvas.drawLine(s * 0.48f, s * 0.46f, s * 0.52f, s * 0.46f, gPaint)
        }
    }

    // 4. NOTIONISTS: Hand-drawn ink-on-paper illustration style
    private fun drawNotionists(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) 0xFFF4F4F5.toInt() else NOTION_BGS[t.bgIndex]
        val ink = 0xFF18181B.toInt()
        val fillPaper = 0xFFFFFFFF.toInt()
        val tint = if (mono) 0xFFD4D4D8.toInt() else PASTEL_BGS[t.secondaryIndex]
        val strokeW = s * 0.032f

        canvas.drawColor(bg)

        // Ink-outlined shoulders
        canvas.drawCircle(s * 0.50f, s * 1.00f, s * 0.35f, paint(tint))
        canvas.drawCircle(s * 0.50f, s * 1.00f, s * 0.35f, paint(ink, strokeW, true))

        // Neck
        canvas.drawRect(RectF(s * 0.44f, s * 0.62f, s * 0.56f, s * 0.76f), paint(fillPaper))
        canvas.drawLine(s * 0.44f, s * 0.64f, s * 0.44f, s * 0.75f, paint(ink, strokeW, true))
        canvas.drawLine(s * 0.56f, s * 0.64f, s * 0.56f, s * 0.75f, paint(ink, strokeW, true))

        // Head
        canvas.drawOval(RectF(s * 0.30f, s * 0.27f, s * 0.70f, s * 0.68f), paint(fillPaper))
        canvas.drawOval(RectF(s * 0.30f, s * 0.27f, s * 0.70f, s * 0.68f), paint(ink, strokeW, true))

        // Expressive ink hair tuft / mop
        val hairPath = Path().apply {
            moveTo(s * 0.29f, s * 0.38f)
            quadTo(s * 0.32f, s * 0.16f, s * 0.52f, s * 0.20f)
            quadTo(s * 0.70f, s * 0.18f, s * 0.71f, s * 0.38f)
            quadTo(s * 0.54f, s * 0.30f, s * 0.29f, s * 0.38f)
            close()
        }
        canvas.drawPath(hairPath, paint(ink))

        // Bold ink eyes, brows, nose, grin
        canvas.drawCircle(s * 0.42f, s * 0.46f, s * 0.026f, paint(ink))
        canvas.drawCircle(s * 0.58f, s * 0.46f, s * 0.026f, paint(ink))
        val nosePath = Path().apply {
            moveTo(s * 0.50f, s * 0.45f)
            lineTo(s * 0.47f, s * 0.53f)
            lineTo(s * 0.52f, s * 0.53f)
        }
        canvas.drawPath(nosePath, paint(ink, strokeW * 0.8f, true))
        canvas.drawArc(RectF(s * 0.42f, s * 0.54f, s * 0.58f, s * 0.61f), 10f, 160f, false, paint(ink, strokeW * 0.85f, true))

        // Round ink glasses on half of seeds
        if (t.accessoryIndex % 2 == 0 || prng.nextBoolean(45)) {
            canvas.drawCircle(s * 0.42f, s * 0.46f, s * 0.065f, paint(ink, strokeW * 0.75f, true))
            canvas.drawCircle(s * 0.58f, s * 0.46f, s * 0.065f, paint(ink, strokeW * 0.75f, true))
            canvas.drawLine(s * 0.485f, s * 0.46f, s * 0.515f, s * 0.46f, paint(ink, strokeW * 0.75f, true))
        }
    }

    // 5. ADVENTURER: Playful illustrated RPG/adventure characters
    private fun drawAdventurer(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else PASTEL_BGS[(t.bgIndex + 4) % PASTEL_BGS.size]
        val skin = resolveColor(SKIN_TONES, t.primaryIndex, mono)
        val hair = resolveColor(HAIR_COLORS, (t.hairIndex + 2) % HAIR_COLORS.size, mono)
        val tunic = resolveColor(OUTFIT_COLORS, (t.secondaryIndex + 1) % OUTFIT_COLORS.size, mono)
        val scarf = resolveColor(VIVID_BGS, (t.accessoryIndex + 3) % VIVID_BGS.size, mono)
        val ink = 0xFF1E293B.toInt()

        canvas.drawColor(bg)

        // Tunic & adventurer scarf
        canvas.drawCircle(s * 0.50f, s * 1.00f, s * 0.36f, paint(tunic))
        canvas.drawRoundRect(RectF(s * 0.34f, s * 0.65f, s * 0.66f, s * 0.78f), s * 0.07f, s * 0.07f, paint(scarf))

        // Head
        canvas.drawOval(RectF(s * 0.30f, s * 0.27f, s * 0.70f, s * 0.68f), paint(skin))

        // Playful spiky / swept hair
        val hairPath = Path().apply {
            moveTo(s * 0.27f, s * 0.40f)
            lineTo(s * 0.25f, s * 0.24f)
            lineTo(s * 0.38f, s * 0.27f)
            lineTo(s * 0.48f, s * 0.16f)
            lineTo(s * 0.58f, s * 0.25f)
            lineTo(s * 0.73f, s * 0.22f)
            lineTo(s * 0.72f, s * 0.40f)
            quadTo(s * 0.50f, s * 0.31f, s * 0.27f, s * 0.40f)
            close()
        }
        canvas.drawPath(hairPath, paint(hair))

        // Headband option
        if (t.accessoryIndex % 2 == 1) {
            canvas.drawRoundRect(RectF(s * 0.29f, s * 0.30f, s * 0.71f, s * 0.355f), s * 0.02f, s * 0.02f, paint(scarf))
        }

        // Expressive eyes with white shine
        canvas.drawCircle(s * 0.41f, s * 0.47f, s * 0.036f, paint(ink))
        canvas.drawCircle(s * 0.59f, s * 0.47f, s * 0.036f, paint(ink))
        canvas.drawCircle(s * 0.422f, s * 0.458f, s * 0.012f, paint(Color.WHITE))
        canvas.drawCircle(s * 0.602f, s * 0.458f, s * 0.012f, paint(Color.WHITE))

        // Rosy cheeks
        if (!mono) {
            val blush = paint(Color.argb(70, 244, 63, 94))
            canvas.drawCircle(s * 0.35f, s * 0.53f, s * 0.035f, blush)
            canvas.drawCircle(s * 0.65f, s * 0.53f, s * 0.035f, blush)
        }

        // Cheerful grin
        canvas.drawArc(RectF(s * 0.42f, s * 0.52f, s * 0.58f, s * 0.61f), 10f, 160f, true, paint(Color.WHITE))
        canvas.drawArc(RectF(s * 0.42f, s * 0.52f, s * 0.58f, s * 0.61f), 10f, 160f, false, paint(ink, s * 0.022f, true))
    }

    // 6. BOTTTS: Friendly robot avatars
    private fun drawBottts(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else PASTEL_BGS[(t.bgIndex + 5) % PASTEL_BGS.size]
        val body = resolveColor(VIVID_BGS, t.primaryIndex, mono)
        val accent = resolveColor(OUTFIT_COLORS, (t.secondaryIndex + 2) % OUTFIT_COLORS.size, mono)
        val visorBg = 0xFF0F172A.toInt()
        val glow = if (mono) 0xFFFFFFFF.toInt() else 0xFF38BDF8.toInt()

        canvas.drawColor(bg)

        // Antenna
        canvas.drawLine(s * 0.50f, s * 0.14f, s * 0.50f, s * 0.28f, paint(0xFF475569.toInt(), s * 0.03f, true))
        canvas.drawCircle(s * 0.50f, s * 0.13f, s * 0.045f, paint(accent))

        // Ear bolts
        canvas.drawRoundRect(RectF(s * 0.17f, s * 0.42f, s * 0.25f, s * 0.56f), s * 0.03f, s * 0.03f, paint(accent))
        canvas.drawRoundRect(RectF(s * 0.75f, s * 0.42f, s * 0.83f, s * 0.56f), s * 0.03f, s * 0.03f, paint(accent))

        // Robot neck & torso
        canvas.drawRect(RectF(s * 0.43f, s * 0.70f, s * 0.57f, s * 0.80f), paint(0xFF475569.toInt()))
        canvas.drawRoundRect(RectF(s * 0.26f, s * 0.76f, s * 0.74f, s * 1.05f), s * 0.12f, s * 0.12f, paint(body))

        // Robot head
        canvas.drawRoundRect(RectF(s * 0.24f, s * 0.26f, s * 0.76f, s * 0.72f), s * 0.14f, s * 0.14f, paint(body))

        // Dark visor plate
        canvas.drawRoundRect(RectF(s * 0.30f, s * 0.35f, s * 0.70f, s * 0.53f), s * 0.07f, s * 0.07f, paint(visorBg))

        // Glowing LED eyes
        if (t.eyeIndex % 2 == 0) {
            canvas.drawCircle(s * 0.40f, s * 0.44f, s * 0.045f, paint(glow))
            canvas.drawCircle(s * 0.60f, s * 0.44f, s * 0.045f, paint(glow))
        } else {
            canvas.drawRoundRect(RectF(s * 0.35f, s * 0.41f, s * 0.65f, s * 0.47f), s * 0.03f, s * 0.03f, paint(glow))
        }

        // Mouth speaker grille
        canvas.drawRoundRect(RectF(s * 0.36f, s * 0.58f, s * 0.64f, s * 0.65f), s * 0.03f, s * 0.03f, paint(visorBg))
        val barPaint = paint(0xFF94A3B8.toInt())
        for (i in 0..3) {
            val x = s * (0.40f + i * 0.06f)
            canvas.drawRect(RectF(x, s * 0.595f, x + s * 0.025f, s * 0.635f), barPaint)
        }
    }

    // 7. PIXEL_ART: Retro 16x16 pixel-style characters
    private fun drawPixelArt(
        canvas: Canvas,
        s: Float,
        t: AvatarTraits,
        prng: DeterministicPrng,
        mono: Boolean
    ) {
        val bg = if (mono) MONO_BGS[t.bgIndex] else PASTEL_BGS[(t.bgIndex + 1) % PASTEL_BGS.size]
        val skin = resolveColor(SKIN_TONES, t.primaryIndex, mono)
        val hair = resolveColor(HAIR_COLORS, t.hairIndex, mono)
        val shirt = resolveColor(OUTFIT_COLORS, t.secondaryIndex, mono)
        val eye = 0xFF0F172A.toInt()
        val cell = s / 16f

        canvas.drawColor(bg)

        val p = Paint().apply {
            isAntiAlias = false
            style = Paint.Style.FILL
        }

        fun px(x: Int, y: Int, w: Int, h: Int, color: Int) {
            p.color = color
            canvas.drawRect(x * cell, y * cell, (x + w) * cell, (y + h) * cell, p)
        }

        // Hair top & sides
        px(4, 2, 8, 2, hair)
        px(3, 3, 10, 3, hair)

        // Face block
        px(4, 5, 8, 6, skin)
        // Pixel bangs
        if (t.hairIndex % 2 == 0) {
            px(4, 5, 3, 1, hair)
            px(9, 5, 3, 1, hair)
        } else {
            px(4, 5, 8, 1, hair)
        }

        // Eyes
        px(5, 7, 2, 2, Color.WHITE)
        px(9, 7, 2, 2, Color.WHITE)
        px(6, 7, 1, 2, eye)
        px(10, 7, 1, 2, eye)

        // Mouth
        px(6, 10, 4, 1, if (mono) 0xFF3F3F46.toInt() else 0xFFB91C1C.toInt())

        // Neck & pixel shirt
        px(6, 11, 4, 1, skin)
        px(3, 12, 10, 4, shirt)
        px(6, 12, 4, 1, Color.WHITE)
    }
}
