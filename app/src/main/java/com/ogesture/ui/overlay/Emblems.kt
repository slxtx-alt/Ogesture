package com.ogesture.ui.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View
import com.ogesture.data.IndicatorMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sign
import kotlin.math.sin

// The shapes behind the novelty indicator modes. Each is one path around (0, 0), so that a
// see-through indicator doesn't get darker where its lines cross.

private const val DEGREES = PI.toFloat() / 180f

/** Joins every [step]th of [points] points spread around a circle, starting at [start] degrees. */
private fun Path.addStar(radius: Float, points: Int, step: Int, start: Float) {
    for (i in 0 until points / gcd(points, step)) {
        val angle = (start + 360f * i * step / points) * DEGREES
        val x = radius * cos(angle)
        val y = radius * sin(angle)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

/** Two triangles, to be stroked. */
internal fun starOfDavid(radius: Float) = Path().apply {
    addStar(radius, points = 6, step = 2, start = -90f)
    addStar(radius, points = 6, step = 2, start = 90f)
}

/** A five-pointed star standing on its tip, in a circle, to be stroked. */
internal fun pentagram(radius: Float) = Path().apply {
    addStar(radius, points = 5, step = 2, start = 90f)
    addCircle(0f, 0f, radius, Path.Direction.CW)
}

/** A Latin cross with flared arms, trefoil ends and a ring round the centre, to be filled. */
internal fun ornateCross(radius: Float) = Path().apply {
    val lobe = radius * 0.09f
    val centreY = -radius * 0.3f

    // One arm reaching [length] out from the centre towards (dx, dy).
    fun arm(length: Float, dx: Float, dy: Float) {
        val inner = radius * 0.05f
        val outer = radius * 0.11f
        val endX = dx * length
        val endY = centreY + dy * length
        val part = Path().apply {
            moveTo(-dy * inner, centreY + dx * inner)
            lineTo(endX - dy * outer, endY + dx * outer)
            lineTo(endX + dy * outer, endY - dx * outer)
            lineTo(dy * inner, centreY - dx * inner)
            close()
        }
        op(part, Path.Op.UNION)
        // Added one by one: within a single path, overlaps could cancel out into holes.
        fun lobeAt(x: Float, y: Float) =
            op(Path().apply { addCircle(x, y, lobe, Path.Direction.CW) }, Path.Op.UNION)
        lobeAt(endX + dx * lobe, endY + dy * lobe)
        lobeAt(endX - dy * lobe * 1.3f, endY + dx * lobe * 1.3f)
        lobeAt(endX + dy * lobe * 1.3f, endY - dx * lobe * 1.3f)
    }

    val short = radius * 0.7f - 2 * lobe
    arm(short, 0f, -1f)
    arm(short, 1f, 0f)
    arm(short, -1f, 0f)
    arm(radius * 1.3f - 2 * lobe, 0f, 1f)
    val ring = Path().apply {
        addCircle(0f, centreY, radius * 0.31f, Path.Direction.CW)
        op(Path().apply { addCircle(0f, centreY, radius * 0.23f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        addCircle(0f, centreY, radius * 0.11f, Path.Direction.CW)
    }
    op(ring, Path.Op.UNION)
}

/** What takes the place of the back arrow. Turned and swung by [BackIndicator]. */
internal class EmblemView(context: Context, style: IndicatorStyle) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.color
        this.style = if (style.mode == IndicatorMode.HOLY) Paint.Style.FILL else Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val mode = style.mode
    private var shape = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        paint.strokeWidth = w * 0.075f
        val radius = w / 2f
        val inner = radius - paint.strokeWidth / 2f
        shape = when (mode) {
            IndicatorMode.HOLY -> ornateCross(radius)
            IndicatorMode.EVIL -> pentagram(inner)
            else -> starOfDavid(inner)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.translate(width / 2f, height / 2f)
        canvas.drawPath(shape, paint)
    }
}

/** What takes the place of the bar at the bottom edge. */
internal class BottomEmblem(private val mode: IndicatorMode, private val unit: Float, color: Int) {
    /** Half the space it takes up, before it grows. */
    val radius = (if (mode == IndicatorMode.HOLY) 50f else 22f) * unit

    /** Whether it turns, and so has to be redrawn for as long as the finger is down. */
    val turns get() = mode == IndicatorMode.ISRAEL

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = 3f * unit
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        if (mode == IndicatorMode.EVIL) {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 42f * unit
            textAlign = Paint.Align.CENTER
        } else {
            style = Paint.Style.STROKE
        }
    }
    private val star = starOfDavid(22f * unit - paint.strokeWidth / 2f)
    private val halo = Path()

    /** Where its centre belongs, with [bottom] being where the bar's lower side would be. */
    fun centreY(height: Int, bottom: Float, lift: Float, growth: Float): Float =
        if (mode == IndicatorMode.HOLY) {
            // Never comes all the way out: it shines up from below the edge.
            height + 8f * unit - lift * 0.3f
        } else {
            bottom - radius * growth
        }

    /**
     * Draws around (0, 0). [raised] is how far up it has been dragged, from 0 to 1, and
     * [turned] how many degrees it has turned.
     */
    fun draw(canvas: Canvas, alpha: Int, raised: Float, turned: Float) {
        paint.alpha = alpha
        when (mode) {
            IndicatorMode.HOLY -> drawHalo(canvas, raised)
            IndicatorMode.EVIL -> drawSixes(canvas, raised)
            else -> {
                canvas.rotate(turned)
                canvas.drawPath(star, paint)
            }
        }
    }

    /** A wide ring with rays above it only, which grow as it rises. */
    private fun drawHalo(canvas: Canvas, raised: Float) {
        val rx = 72f * unit
        val ry = 26f * unit
        halo.rewind()
        // The ends of the ring reach far enough down to stay below the edge.
        halo.addArc(-rx, -ry, rx, ry, 130f, 280f)
        for (i in 0 until RAYS) {
            val angle = (-90f + (i - (RAYS - 1) / 2f) * RAY_SPREAD_DEGREES / (RAYS - 1)) * DEGREES
            val x = cos(angle)
            val y = sin(angle)
            val length = (if (i % 2 == 0) 26f else 15f) * unit * (0.3f + 0.7f * raised)
            val startX = x * (rx + 8f * unit)
            val startY = y * (ry + 8f * unit)
            halo.moveTo(startX, startY)
            halo.lineTo(startX + x * length, startY + y * length)
        }
        canvas.drawPath(halo, paint)
    }

    /** The outer two lean outwards and drop back a little as they rise, like a fan. */
    private fun drawSixes(canvas: Canvas, raised: Float) {
        val baseline = -(paint.ascent() + paint.descent()) / 2f
        for (side in -1..1) {
            canvas.save()
            canvas.translate(
                side * (23f + 6f * raised) * unit,
                if (side == 0) 0f else 5f * raised * unit,
            )
            canvas.rotate(side * LEAN_DEGREES * raised)
            canvas.drawText("6", 0f, baseline, paint)
            canvas.restore()
        }
    }

    private companion object {
        const val RAYS = 13
        const val RAY_SPREAD_DEGREES = 150f
        const val LEAN_DEGREES = 18f
    }
}

/** How far a drag of [dp] turns an emblem: ever slower the further it goes, but never stopping. */
internal fun turnFor(dp: Float): Float = sign(dp) * (30f * ln(1f + abs(dp) / 60f) + 0.17f * abs(dp))

/** Emblems also keep turning this slowly while the finger rests. */
internal const val DRIFT_DEGREES_PER_SECOND = 20f
