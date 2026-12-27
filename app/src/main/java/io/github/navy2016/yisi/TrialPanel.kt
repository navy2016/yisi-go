package io.github.navy2016.yisi

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Params
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

internal class TrialPanel(activity: Activity, choose: (Int) -> Unit) : LinearLayout(activity) {
    private val paper = 0xfffffdf6.toInt()
    private val ink = 0xff2d251d.toInt()
    private val muted = 0xff70665a.toInt()
    private val border = 0xff8e7a64.toInt()
    private val brown = 0xff8c603e.toInt()
    @Suppress("DEPRECATION")
    private val scale = if (Build.VERSION.SDK_INT >= 30) {
        activity.windowManager.currentWindowMetrics.bounds.let { minOf(it.width() / 1080f, it.height() / 490f) }
    } else Point().apply { activity.windowManager.defaultDisplay.getRealSize(this) }.let { minOf(it.x / 1080f, it.y / 490f) }
    private val info = column()
    private val leftButtons = column()
    private val responses = column()
    private val scroll = scrolling(responses)
    private val rightButtons = column()
    private val banner = caption("假设推演 · 尚未正式落子", 14, paper).apply {
        gravity = Gravity.CENTER
        letterSpacing = .08f
        background = shape(0xff7b40e8.toInt(), 20)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    val board = BoardView(context, true, choose)

    init {
        orientation = LinearLayout.HORIZONTAL
        val left = column().apply {
            setPadding(px(11), px(10), px(11), px(5))
            addView(scrolling(info), Params(MATCH_PARENT, 0, 1f))
            addView(leftButtons, Params(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(10) })
        }
        val center = FrameLayout(context).apply {
            setBackgroundColor(0xfff6ece2.toInt())
            addView(board, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(banner, FrameLayout.LayoutParams(px(176), px(38), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = px(6)
            })
        }
        val right = column().apply {
            setPadding(px(14), 0, px(14), px(14))
            addView(scroll, Params(MATCH_PARENT, 0, 1f))
            addView(rightButtons, Params(MATCH_PARENT, WRAP_CONTENT))
        }
        setBackgroundColor(paper)
        addView(left, Params(0, MATCH_PARENT, 15f))
        addView(center, Params(0, MATCH_PARENT, 55f))
        addView(right, Params(0, MATCH_PARENT, 30f))
    }

    private fun px(value: Int) = (value * scale).roundToInt()
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun scrolling(content: View) = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(content)
    }
    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = px(radius).toFloat()
        if (stroke != null) setStroke(px(2).coerceAtLeast(1), stroke)
    }
    private fun caption(value: String, size: Int, color: Int = ink, bold: Boolean = false) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale * resources.configuration.fontScale)
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
    }
    private fun LinearLayout.row(top: Int = 0) = LinearLayout(context).also {
        it.gravity = Gravity.CENTER_VERTICAL
        addView(it, Params(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(top) })
    }
    private fun LinearLayout.text(value: String, size: Int, height: Int, color: Int = ink,
                                  bold: Boolean = false, weight: Float = 0f) {
        addView(caption(value, size, color, bold).apply { minHeight = px(height) },
            Params(if (weight > 0f) 0 else WRAP_CONTENT, WRAP_CONTENT, weight))
    }
    private fun LinearLayout.rule(top: Int = 0) {
        addView(View(context).apply { setBackgroundColor(0xffdfd6ce.toInt()) },
            Params(MATCH_PARENT, px(1).coerceAtLeast(1)).apply { topMargin = px(top) })
    }
    private fun LinearLayout.pill(title: String, height: Int, top: Int = 0, weighted: Boolean = false,
                                  solid: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
        val button = Button(context).apply {
            text = title
            isAllCaps = false
            isEnabled = enabled
            alpha = if (enabled) 1f else .48f
            includeFontPadding = false
            letterSpacing = 0f
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 16 * scale * resources.configuration.fontScale)
            setTextColor(if (solid) paper else 0xff594332.toInt())
            minimumWidth = 0
            minWidth = 0
            minimumHeight = maxOf(px(height), (48 * resources.displayMetrics.density).roundToInt())
            minHeight = 0
            setPadding(px(3), 0, px(3), 0)
            val inset = minimumHeight - px(height)
            background = InsetDrawable(RippleDrawable(ColorStateList.valueOf(0x228c603e),
                shape(if (solid) brown else paper, 28, if (solid) null else border), null), 0, inset / 2, 0, inset - inset / 2)
            stateListAnimator = null
            setOnClickListener { click() }
        }
        addView(button, Params(if (weighted) 0 else MATCH_PARENT, WRAP_CONTENT, if (weighted) 1f else 0f).apply {
            topMargin = px(top)
            if (weighted && childCount > 0) marginStart = px(8)
        })
    }

    fun scrollToTop() { scroll.scrollTo(0, 0) }

    fun renderTrial(game: Game, before: Analysis?, current: Analysis?, options: List<Variation>, selected: Variation?,
                    thinking: Boolean, failed: Boolean, online: String?, pass: () -> Unit, cancel: () -> Unit,
                    resign: () -> Unit, select: (Variation) -> Unit, confirm: () -> Unit, explain: () -> Unit,
                    retry: () -> Unit) {
        val base = game.base
        val played = checkNotNull(game.trial)
        val basePosition = Position(game.n, base)
        val moverBlack = base.size % 2 == 0
        banner.text = "假设推演 · 尚未正式落子"
        fillInfo(game, base, basePosition, when { game.reviewing -> "复盘"; else -> "引导" })

        leftButtons.removeAllViews()
        leftButtons.pill("虚手（跳过本手）", 54, enabled = played != PASS, click = pass)
        leftButtons.row().apply {
            pill("返回", 43, weighted = true, click = cancel)
            pill("认输", 43, weighted = true, enabled = !game.reviewing, click = resign)
        }

        responses.removeAllViews()
        responses.setPadding(0, px(10), 0, 0)
        responses.text("假设推演", 20, 36, bold = true)
        val best = before?.lines?.firstOrNull()?.move
        responses.row().apply {
            text("走法：${label(game.n, played)}", 18, 41, bold = true, weight = 1f)
            if (best == played && current != null) addView(caption("最佳", 14, ink).apply {
                gravity = Gravity.CENTER
                background = shape(0xfff6c545.toInt(), 19)
            }, px(47), px(36))
        }
        if (before != null && current != null) {
            val oldRate = (if (moverBlack) before.rate else 1 - before.rate) * 100
            val newRate = (if (moverBlack) current.rate else 1 - current.rate) * 100
            val rateLost = (oldRate - newRate).coerceAtLeast(0.0)
            val scoreLost = ((before.score - current.score) * if (moverBlack) 1 else -1).coerceAtLeast(0.0)
            responses.row().apply {
                text("胜率 ${decimal(oldRate)}% → ${decimal(newRate)}%", 14, 34, muted, weight = 1f)
                text("损失 ${decimal(rateLost)}% / ${decimal(scoreLost)}目", 14, 34, muted)
            }
            responses.text(if (best == played) "这是当前局面上最有力的选择" else "引擎首选：${label(game.n, best ?: PASS)}",
                17, 36, bold = true)
            val sentence = if (scoreLost < .5 && rateLost < 1) "这步与引擎最优判断接近，" else "与落子前相比，"
            responses.text("${sentence}评估损失为胜率 ${decimal(rateLost)} 个百分点、目数 ${decimal(scoreLost)} 目。", 15, 47, muted)
            responses.rule(top = 4)
            responses.row().apply {
                text("对方应对", 18, 40, weight = 1f)
                text("点击切换棋盘轨迹", 12, 40, muted)
            }
            val opponentFirst = true
            val optionBlack = (base.size + 1) % 2 == 0
            options.forEachIndexed { i, option ->
                response(game.n, optionBlack, i, option, option == selected, opponentFirst, true, select)
            }
        } else when {
            failed -> {
                responses.text("本地引擎没有完成搜索。棋局已保留，请重试。", 15, 52, muted)
                responses.pill("重试分析", 54, click = retry)
            }
            game.position.over -> responses.text("双方停着将进入数子。", 16, 55, muted)
            else -> responses.text("正在推演对方应手…", 16, 55, muted)
        }
        if (online != null) responses.text(online, 15, 46, muted)

        rightButtons.removeAllViews()
        rightButtons.rule()
        rightButtons.pill("✦ AI 讲解这步", 54, 9, enabled = before != null && current != null, click = explain)
        rightButtons.row(top = 14).apply {
            pill("换走法", 54, weighted = true, click = cancel)
            pill(if (played == PASS) "确认停着" else "确认落子", 54, weighted = true, solid = true,
                enabled = !game.reviewing && !thinking && !failed, click = confirm)
        }
    }

    fun renderBranch(game: Game, current: Analysis?, options: List<Variation>, selected: Variation?,
                     failed: Boolean, online: String?, back: () -> Unit, forward: () -> Unit,
                     select: (Variation) -> Unit, exit: () -> Unit) {
        val base = game.base
        val variation = checkNotNull(game.branch)
        val pvSize = variation.pv.ifEmpty { listOf(variation.move) }.size
        val depth = game.depth.coerceIn(0, pvSize)
        val basePosition = Position(game.n, base)
        banner.text = "变化推演 · 尚未正式落子"
        fillInfo(game, base, basePosition, "变化")

        leftButtons.removeAllViews()
        leftButtons.row().apply {
            pill("退一步", 43, weighted = true, enabled = depth > 0, click = back)
            pill("进一步", 43, weighted = true, enabled = depth < pvSize, click = forward)
        }

        responses.removeAllViews()
        responses.setPadding(0, px(10), 0, 0)
        responses.text("变化推演", 20, 36, bold = true)
        responses.row().apply {
            text("走法：${label(game.n, variation.move)}", 18, 41, bold = true, weight = 1f)
            text("$depth / $pvSize", 14, 41, muted)
        }
        if (current != null) {
            responses.text("局面评估：${lead(current.score)}", 17, 36, bold = true)
            responses.row().apply {
                text("黑胜率 ${decimal(current.rate * 100)}%", 14, 34, muted, weight = 1f)
                text("${current.visits} 访问", 13, 34, muted)
            }
            responses.rule(top = 4)
            val optionBlack = base.size % 2 == 0
            val firstOpponent = optionBlack != game.humanBlack
            responses.row().apply {
                text("候选变化", 18, 40, weight = 1f)
                text("点击切换棋盘轨迹", 12, 40, muted)
            }
            options.forEachIndexed { i, option ->
                response(game.n, optionBlack, i, option, option == selected, firstOpponent, false, select)
            }
        } else when {
            failed -> responses.text("本地引擎没有完成搜索。棋局已保留，请重试。", 15, 52, muted)
            else -> responses.text("正在分析局面…", 16, 55, muted)
        }
        if (online != null) responses.text(online, 15, 46, muted)

        rightButtons.removeAllViews()
        rightButtons.rule()
        rightButtons.pill("退出", 54, top = 14, solid = true, click = exit)
    }

    private fun fillInfo(game: Game, base: List<Int>, basePosition: Position, mode: String) {
        val player = if (game.humanBlack) "黑方" else "白方"
        info.removeAllViews()
        info.text("对局信息", 19, 39, bold = true)
        val rows = mutableListOf(
            "执棋方" to player, "棋盘" to "${game.n}路", "贴目" to "$KOMI",
            "AI难度" to game.level.title, "回合" to "${base.size / 2 + 1}", "模式" to mode,
        )
        rows.add("黑提" to "${basePosition.blackTaken}")
        rows.add("白提" to "${basePosition.whiteTaken}")
        for ((key, value) in rows) {
            info.row().apply {
                text(key, 15, 33, muted, weight = 1f)
                text(value, 15, 33, bold = true)
            }
        }
        info.rule(top = 7)
        info.text("走法记录", 15, 38, muted)
        if (base.isNotEmpty()) info.text(base.mapIndexed { i, p ->
            "${i + 1}. ${if (i % 2 == 0) "黑" else "白"} ${label(game.n, p)}"
        }.joinToString("\n"), 14, 0, muted)
    }

    private fun response(n: Int, optionBlack: Boolean, i: Int, option: Variation, active: Boolean,
                         firstOpponent: Boolean, opponentMetrics: Boolean, select: (Variation) -> Unit) {
        val title = if (i == 0) {
            if (opponentMetrics) "最强应对" else "首选变化"
        } else {
            if (opponentMetrics) "次选应对" else "备选变化"
        }
        val rate = if (optionBlack) option.rate else 1 - option.rate
        val lead = if (optionBlack) option.score else -option.score
        val who = if (opponentMetrics) "对方" else if (optionBlack) "黑" else "白"
        val metrics = "${who}胜率 ${decimal(rate * 100)}% · 目差 ${if (lead < 0) "−" else ""}${decimal(abs(lead))}"
        val pv = option.pv.take(4)
        val card = column().apply {
            setPadding(px(9), px(7), px(9), px(7))
            minimumHeight = px(118)
            background = RippleDrawable(ColorStateList.valueOf(0x228c603e), StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_selected), shape(0xfff4eae1.toInt(), 12, border))
                addState(intArrayOf(), shape(0xfffaf1ea.toInt(), 12))
            }, null)
            isFocusable = true
            isSelected = active
            contentDescription = "变化${'A' + i}，$title，$metrics，${pv.joinToString("、") { label(n, it) }}"
            setOnClickListener { chosen ->
                for (index in 0 until responses.childCount) {
                    val other = responses.getChildAt(index)
                    if (other.isClickable) other.isSelected = other === chosen
                }
                select(option)
            }
        }
        responses.addView(card, Params(MATCH_PARENT, WRAP_CONTENT).apply { if (i > 0) topMargin = px(7) })
        card.row().apply {
            text("${i + 1}. $title", 14, 31, bold = true, weight = 1f)
            text(metrics, 12, 31, muted)
        }
        pv.withIndex().chunked(2).forEach { steps ->
            val row = card.row()
            for ((index, move) in steps) {
                val opponent = if (index % 2 == 0) firstOpponent else !firstOpponent
                val black = if (index % 2 == 0) optionBlack else !optionBlack
                val item = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(caption("${index + 1}", 14, if (black) paper else ink, true).apply {
                        gravity = Gravity.CENTER
                        background = shape(if (black) 0xff171717.toInt() else paper, 13, if (black) null else border)
                    }, px(24), px(24))
                    text(" ${if (opponent) "对" else "我"} ${label(n, move)}", 14, 35, muted)
                }
                row.addView(item, Params(0, WRAP_CONTENT, 1f))
            }
        }
    }
}
