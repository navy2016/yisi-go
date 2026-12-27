package io.github.navy2016.yisi

import android.content.Context
import android.graphics.*
import android.view.*
import kotlin.math.*

class BoardView(context: Context, private val guide: Boolean, private val choose: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val density = resources.displayMetrics.density
    private var pos = Position(19, emptyList())
    private var last = PASS
    private var pending = false
    private var marks = emptyMap<Int, Int>()
    private var trace = emptyList<Int>()
    private var blackToMove = false
    private var committed = PASS
    private val purple = 0xff7b40e8.toInt()
    private var zoom = 1f
    private var dx = 0f
    private var dy = 0f
    private var cursor = -1
    private val side get() = min(width, height).toFloat().let { if (guide) it * (472f / 490) else it - 4 * density }
    private val step get() = if (guide) side * (433f / 472) / (pos.n - 1) else side / (pos.n + 1.25f)
    private val center get() = (pos.n - 1) / 2f
    private fun axis(i: Int) = (i - center) * step

    init {
        isClickable = true
        isFocusable = true
        setOnLongClickListener { resetZoom(); true }
    }

    fun display(position: Position, lastPoint: Int, trial: Boolean, sequence: List<Int>,
                nextBlack: Boolean = false, committedLast: Int = lastPoint, branch: Boolean = false) {
        if (position.n != pos.n) { resetZoom(); cursor = -1 }
        pos = position
        last = lastPoint
        pending = trial
        marks = if (guide) emptyMap() else sequence.mapIndexed { i, p -> p to i + 1 }.toMap()
        trace = sequence
        blackToMove = nextBlack
        committed = committedLast
        contentDescription = buildString {
            append("${pos.n}路棋盘，双指缩放，长按复位，方向键选择交叉点")
            if (branch) {
                if (trace.isNotEmpty()) append("，变化 ${trace.joinToString("、") { label(pos.n, it) }}")
            } else {
                if (trial || last != PASS) append("，${if (trial) "试走" else "末手"} ${label(pos.n, last)}")
                if (guide && trace.isNotEmpty()) append("，变化 ${trace.joinToString("、") { label(pos.n, it) }}")
            }
        }
        invalidate()
    }

    fun resetZoom() { zoom = 1f; dx = 0f; dy = 0f; invalidate() }
    private fun clamp() {
        val reach = max(0f, side * (zoom - 1) / 2f)
        dx = dx.coerceIn(-reach, reach)
        dy = dy.coerceIn(-reach, reach)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = resetZoom()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (side <= 0) return
        val half = side / 2
        val s = step
        val end = axis(pos.n - 1)
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        val rect = RectF(-half, -half, half, half)
        val radius = if (guide) side * (14f / 472) else density * 12
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        canvas.translate(dx, dy)
        canvas.scale(zoom, zoom)
        paint.style = Paint.Style.FILL
        if (guide) paint.color = 0xffe7b96b.toInt()
        else paint.shader = LinearGradient(-half, -half, half, half, intArrayOf(0xffedbe80.toInt(), 0xffffd99a.toInt(), 0xffe3aa69.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(rect, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        if (!guide) for (i in 0..150) {
            val x = side * (i / 150f - 0.5f)
            paint.color = if (i % 4 == 0) 0x0c814414 else 0x12ffffff
            paint.strokeWidth = side * (0.0009f + (i % 5) * 0.0003f)
            canvas.drawPath(Path().apply {
                moveTo(x, -half)
                cubicTo(x + side * 0.026f * sin(i * 0.08f), -half / 2,
                    x - side * 0.018f * cos(i * 0.14f), half / 3, x, half)
            }, paint)
        }
        paint.color = if (guide) 0xff624315.toInt() else 0xff67421e.toInt()
        paint.strokeWidth = max(1f, if (guide) side * (1.15f / 472) else s * 0.026f)
        for (i in 0 until pos.n) {
            val a = axis(i)
            canvas.drawLine(-end, a, end, a, paint)
            canvas.drawLine(a, -end, a, end, paint)
        }
        paint.strokeWidth *= 1.8f
        canvas.drawRect(-end, -end, end, end, paint)
        paint.style = Paint.Style.FILL
        if (guide) paint.color = 0xff795622.toInt()
        paint.textSize = min(s * 0.52f, if (guide) side * (15f / 472) else density * 12.5f)
        for (i in 0 until pos.n) {
            val a = axis(i)
            for (dir in listOf(-1, 1)) {
                val b = dir * (end + if (guide) side * (10f / 472) else s * 0.65f)
                canvas.drawText(LETTERS[i].toString(), a, b + paint.textSize * .34f, paint)
                canvas.drawText((pos.n - i).toString(), b, a + paint.textSize * .34f, paint)
            }
        }
        if (guide) paint.color = 0xff50320f.toInt()
        val star = if (pos.n == 9) 2 else 3
        val stars = intArrayOf(star, pos.n / 2, pos.n - 1 - star)
        for (i in stars) for (j in stars) {
            if (pos.n == 19 || (i == pos.n / 2) == (j == pos.n / 2))
                canvas.drawCircle(axis(i), axis(j), s * .094f, paint)
        }
        val r = s * (if (guide) .46f else .475f)
        for (p in 0 until pos.n * pos.n) {
            val x = axis(p % pos.n)
            val y = axis(p / pos.n)
            val stone = pos.stone(p)
            if (stone != 0) {
                val black = stone == 1
                paint.alpha = 255
                if (!guide) {
                    paint.color = 0x450f0802
                    canvas.drawCircle(x + .05f * r, y + .11f * r, r, paint)
                    paint.alpha = 255
                }
                val colors = when {
                    guide && black -> intArrayOf(0xff29282a.toInt(), 0xff18181a.toInt(), 0xff141416.toInt())
                    guide -> intArrayOf(Color.WHITE, 0xfff9f7ef.toInt(), 0xffe5dfd4.toInt())
                    black -> intArrayOf(0xff555963.toInt(), 0xff23262b.toInt(), 0xff08090b.toInt())
                    else -> intArrayOf(Color.WHITE, 0xfff7f6ed.toInt(), 0xffbdbab0.toInt())
                }
                paint.shader = RadialGradient(x - r * .34f, y - r * .4f, r * 1.46f, colors, null, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, r, paint)
                paint.shader = null
                paint.color = if (black) Color.WHITE else Color.BLACK
                val order = marks[p]
                if (pos.chain(p) in pos.dead) {
                    paint.color = 0xffed593c.toInt()
                    paint.strokeWidth = r * .25f
                    canvas.drawLine(x-r/2, y-r/2, x+r/2, y+r/2, paint)
                    canvas.drawLine(x-r/2, y+r/2, x+r/2, y-r/2, paint)
                } else if (order != null) {
                    paint.textSize = r * 1.26f
                    canvas.drawText("$order", x, y + r * .42f, paint)
                } else if (guide && p == last && pending) {
                    paint.color = purple
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = s * .075f
                    canvas.drawCircle(x, y, r + s * .038f, paint)
                    paint.style = Paint.Style.FILL
                } else if (guide && p == committed) {
                    canvas.drawCircle(x, y, s * .11f, paint)
                } else if (!guide && p == last) {
                    if (pending) paint.color = 0xffee6637.toInt()
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = r * .17f
                    canvas.drawCircle(x, y, r * (if (pending) .68f else .32f), paint)
                    paint.style = Paint.Style.FILL
                }
            } else if (pos.over && pos.owner(p) != 0) {
                paint.color = if (pos.owner(p) == 1) Color.BLACK else Color.WHITE
                canvas.drawRect(x-r/3, y-r/3, x+r/3, y+r/3, paint)
            }
            if (cursor == p && isFocused) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = density * 1.5f
                paint.color = 0xff028377.toInt()
                canvas.drawRect(x-r, y-r, x+r, y+r, paint)
                paint.style = Paint.Style.FILL
            }
        }
        if (guide) drawTrajectory(canvas)
        canvas.restore()
    }

    private fun drawTrajectory(canvas: Canvas) {
        val s = step
        val n = pos.n
        paint.color = 0xb07b40e8.toInt()
        paint.strokeWidth = s * .06f
        var from = last
        for (to in trace) {
            if (from != PASS && to != PASS && from != to) {
                val x = axis(from % n)
                val y = axis(from / n)
                val dx = axis(to % n) - x
                val dy = axis(to / n) - y
                val distance = hypot(dx, dy)
                val ux = dx / distance
                val uy = dy / distance
                val tx = x + dx - ux * s * .29f
                val ty = y + dy - uy * s * .29f
                canvas.drawLine(x + ux * s * .25f, y + uy * s * .25f, tx, ty, paint)
                canvas.drawPath(Path().apply {
                    moveTo(tx, ty)
                    lineTo(tx - (ux - uy * .5f) * s * .19f, ty - (uy + ux * .5f) * s * .19f)
                    lineTo(tx - (ux + uy * .5f) * s * .19f, ty - (uy - ux * .5f) * s * .19f)
                    close()
                }, paint)
            }
            from = to
        }
        trace.forEachIndexed { i, p ->
            if (p == PASS) return@forEachIndexed
            val x = axis(p % n)
            val y = axis(p / n)
            val black = blackToMove == (i % 2 == 0)
            paint.color = purple
            canvas.drawCircle(x, y, s * .3f, paint)
            paint.color = if (black) 0xff171717.toInt() else 0xfffffdf6.toInt()
            canvas.drawCircle(x, y, s * .265f, paint)
            paint.color = if (black) Color.WHITE else Color.BLACK
            paint.textSize = s * .31f
            canvas.drawText("${i + 1}", x, y + s * .105f, paint)
        }
    }

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val next = (zoom * detector.scaleFactor).coerceIn(1f, 3.5f)
            dx += (detector.focusX - width / 2f - dx) * (1 - next / zoom)
            dy += (detector.focusY - height / 2f - dy) * (1 - next / zoom)
            zoom = next
            clamp()
            return true
        }
    })
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onLongPress(e: MotionEvent) { performLongClick() }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (!pinch.isInProgress) { dx -= distanceX; dy -= distanceY; clamp() }
            return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val i = ((e.x - width / 2f - dx) / zoom / step + center).roundToInt()
            val j = ((e.y - height / 2f - dy) / zoom / step + center).roundToInt()
            if (i in 0 until pos.n && j in 0 until pos.n) {
                cursor = j * pos.n + i
                performClick()
                cursor = -1
            }
            return true
        }
    })
    override fun onTouchEvent(event: MotionEvent): Boolean {
        pinch.onTouchEvent(event)
        gestures.onTouchEvent(event)
        return true
    }
    override fun performClick(): Boolean {
        super.performClick()
        if (cursor >= 0) choose(cursor)
        return true
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val n = pos.n
        val p = if (cursor < 0) n * n / 2 else cursor
        cursor = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (p >= n) p - n else p
            KeyEvent.KEYCODE_DPAD_DOWN -> if (p < n * (n - 1)) p + n else p
            KeyEvent.KEYCODE_DPAD_LEFT -> if (p % n > 0) p - 1 else p
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (p % n < n - 1) p + 1 else p
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { cursor = p; return performClick() }
            else -> return super.onKeyDown(keyCode, event)
        }
        announceForAccessibility(coord(n, cursor) + listOf("空", "黑", "白")[pos.stone(cursor)])
        invalidate()
        return true
    }
}
