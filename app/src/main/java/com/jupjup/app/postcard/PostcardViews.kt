package com.jupjup.app.postcard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import com.jupjup.app.R

/*
 * 엽서 디자인(view_postcard_*.xml)에서 쓰는 커스텀 뷰.
 * 시안: 캔버스 PostcardsA / PostcardsB.
 */

/** 엽서 카드. 가로를 기준으로 세로를 3:2 비율로 맞춘다. */
class PostcardCardLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialCardViewStyle,
) : MaterialCardView(context, attrs, defStyleAttr) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = width * 2 / 3
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
    }
}

/** 편지지처럼 줄마다 밑줄을 긋는 텍스트. 글이 없는 줄에도 칸 높이만큼 줄을 긋는다. */
open class LinedTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs) {

    protected val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.line)
        strokeWidth = resources.displayMetrics.density
    }

    override fun onDraw(canvas: Canvas) {
        val step = lineHeight
        if (step > 0) {
            // 첫 줄 글자 아래쪽(descent)에 맞춰 긋는다
            val offset = layout?.getLineBottom(0)?.toFloat() ?: step.toFloat()
            var y = paddingTop + offset - linePaint.strokeWidth
            val bottom = height - paddingBottom
            while (y <= bottom) {
                canvas.drawLine(paddingLeft.toFloat(), y, (width - paddingRight).toFloat(), y, linePaint)
                y += step
            }
        }
        super.onDraw(canvas)
    }
}

/** 톱니 모양 가장자리를 가진 우표. 안에 장소 사진(ImageView)을 넣는다. */
class PerforatedStampView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33_3C140A }
    private val path = Path()

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val radius = 2.2f * density
        val step = 6f * density
        val edge = Path().apply { addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW) }
        val holes = Path()
        var x = step / 2
        while (x < w) {
            holes.addCircle(x, 0f, radius, Path.Direction.CW)
            holes.addCircle(x, h.toFloat(), radius, Path.Direction.CW)
            x += step
        }
        var y = step / 2
        while (y < h) {
            holes.addCircle(0f, y, radius, Path.Direction.CW)
            holes.addCircle(w.toFloat(), y, radius, Path.Direction.CW)
            y += step
        }
        path.reset()
        path.op(edge, holes, Path.Op.DIFFERENCE)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(0f, density)
        canvas.drawPath(path, shadowPaint)
        canvas.restore()
        canvas.drawPath(path, paperPaint)
        super.onDraw(canvas)
    }
}

/** 크리스마스 편지칸: 올리브 점선 밑줄 */
class DottedLinedTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinedTextView(context, attrs) {
    init {
        val density = resources.displayMetrics.density
        linePaint.color = ContextCompat.getColor(context, R.color.postcard_xmas_olive)
        linePaint.style = Paint.Style.STROKE
        linePaint.pathEffect = DashPathEffect(floatArrayOf(2 * density, 3 * density), 0f)
    }
}

/**
 * 사선 줄무늬로 전체를 채운다. 안쪽은 종이 뷰가 덮어서 테두리만 보인다.
 * 기본은 항공우편(빨강·흰색·남색·흰색).
 */
open class AirmailStripeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    protected open val baseColor: Int = Color.WHITE
    protected open val stripeColors: IntArray = intArrayOf(
        ContextCompat.getColor(context, R.color.stamp_red),
        Color.WHITE,
        ContextCompat.getColor(context, R.color.postcard_airmail_navy),
        Color.WHITE,
    )
    protected open val stripeWidths: FloatArray = floatArrayOf(14f, 8f, 14f, 8f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stripe = Path()

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(baseColor)
        val h = height.toFloat()
        var x = -h
        var i = 0
        while (x < width + h) {
            val w = stripeWidths[i % stripeWidths.size] * density
            paint.color = stripeColors[i % stripeColors.size]
            // 135도 사선: 위쪽 x에서 시작해 아래로 갈수록 왼쪽으로
            stripe.reset()
            stripe.moveTo(x + h, 0f)
            stripe.lineTo(x + h + w, 0f)
            stripe.lineTo(x + w, h)
            stripe.lineTo(x, h)
            stripe.close()
            canvas.drawPath(stripe, paint)
            x += w
            i++
        }
    }
}

/** 크리스마스 테두리: 빨강·올리브 짧은 사선(레퍼런스 2번) */
class ChristmasStripeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AirmailStripeView(context, attrs) {
    private val cream = ContextCompat.getColor(context, R.color.postcard_xmas_outer)
    override val baseColor: Int get() = cream
    override val stripeColors: IntArray = intArrayOf(
        ContextCompat.getColor(context, R.color.postcard_xmas_red),
        cream,
        ContextCompat.getColor(context, R.color.postcard_xmas_olive),
        cream,
    )
    override val stripeWidths: FloatArray = floatArrayOf(9f, 7f, 9f, 7f)
}

/** 소인 옆 물결 줄(우편 소인 소거선) */
class WavyLinesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.postcard_xmas_olive)
        strokeWidth = 1.2f * density
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val lines = 4
        val gap = height.toFloat() / lines
        val half = 6 * density
        val amp = 2.5f * density
        for (line in 0 until lines) {
            val y = gap * (line + 0.5f)
            path.reset()
            path.moveTo(0f, y)
            var x = 0f
            var up = true
            while (x < width) {
                path.rQuadTo(half / 2, if (up) -amp * 2 else amp * 2, half, 0f)
                x += half
                up = !up
            }
            canvas.drawPath(path, paint)
        }
    }
}

/** 필드 노트 배경: 모눈 + 등고선 + 지나온 길(점선) + 장소 핀. */
class FieldMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paper = ContextCompat.getColor(context, R.color.postcard_field_paper)
    private val gridPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.postcard_field_grid)
        strokeWidth = density
    }
    private val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.postcard_field_contour)
        strokeWidth = density
    }
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.postcard_field_route)
        strokeWidth = 2 * density
        pathEffect = DashPathEffect(floatArrayOf(5 * density, 4 * density), 0f)
    }
    private val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.postcard_field_route)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.postcard_field_route)
        strokeWidth = 1.5f * density
    }
    private val route = Path()
    private val oval = RectF()

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(paper)
        val w = width.toFloat()
        val h = height.toFloat()

        val cell = 30 * density
        var x = cell
        while (x < w) { canvas.drawLine(x, 0f, x, h, gridPaint); x += cell }
        var y = cell
        while (y < h) { canvas.drawLine(0f, y, w, y, gridPaint); y += cell }

        // 핀 위치: 시안 (270, 120) / (360, 240)
        val cx = w * 0.75f
        val cy = h * 0.5f
        for (i in 0 until 8) {
            val rx = (30 + i * 22) * density
            val ry = (20 + i * 15) * density
            canvas.save()
            canvas.rotate(-10f + i * 3f, cx, cy)
            oval.set(cx - rx, cy - ry, cx + rx, cy + ry)
            canvas.drawOval(oval, contourPaint)
            canvas.restore()
        }

        route.reset()
        route.moveTo(w * 0.42f, h * 0.92f)
        route.cubicTo(w * 0.53f, h * 0.79f, w * 0.58f, h * 0.67f, cx - 8 * density, cy + 4 * density)
        canvas.drawPath(route, routePaint)

        canvas.drawCircle(cx, cy, 6 * density, pinPaint)
        canvas.drawCircle(cx, cy, 12 * density, ringPaint)
    }
}
