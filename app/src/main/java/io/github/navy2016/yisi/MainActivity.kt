package io.github.navy2016.yisi

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import android.widget.LinearLayout.LayoutParams as Params
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("game", MODE_PRIVATE) }
    private val engine by lazy { KataGo(applicationContext) }
    private val worker = Executors.newSingleThreadExecutor()
    private val network = Executors.newSingleThreadExecutor()
    private lateinit var game: Game
    private lateinit var board: BoardView
    private lateinit var controls: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var actions: LinearLayout
    private lateinit var scroll: ScrollView
    private var guide: TrialPanel? = null
    private var hidingBars = false
    private var normalSystemUi = 0
    private var coach: Coach? = null
    private var online: String? = null
    private var failed = false
    private var thinking = false
    @Volatile private var revision = 0
    private var wide = false
    private val ink = 0xff192d2c.toInt()
    private val muted = 0xff596e68.toInt()
    private val jade = 0xff12685b.toInt()
    private val mint = 0xffdcece4.toInt()
    private val orange = 0xffa14320.toInt()
    private val paper = 0xfffffef9.toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        game = Game.restore(prefs)
        layout()
        update()
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        layout()
        render()
    }

    override fun onDestroy() {
        revision++
        worker.shutdownNow()
        network.shutdownNow()
        engine.close()
        super.onDestroy()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun choose(p: Int) {
        val g = game
        if (g.resigned && !g.reviewing) { toast("本局已认输，请开始新局"); return }
        if (g.branch != null && g.trial == null) { toast("先退出变化，再选择落点"); return }
        if (g.trial == null && g.position.over) {
            if (!g.counted) { g.toggleDead(p); g.save(prefs); render() }
            return
        }
        if (!g.reviewing && !g.humanTurn) { toast("等待对方落子"); return }
        g.select(p)?.let { toast(it); return }
        board.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        update()
    }

    private fun seek(index: Int) { game.seek(index); update() }

    private fun update() {
        val token = ++revision
        val g = game
        val line = g.line
        val over = g.position.over || (g.resigned && !g.reviewing)
        failed = false
        online = null
        if (guide == null) scroll.scrollTo(0, 0) else guide?.scrollToTop()
        g.save(prefs)
        val previous = line.dropLast(1)
        val needs = if (over) emptyList() else listOf(previous, line).distinct().filter { g.analyses.get(it) == null }
        thinking = needs.isNotEmpty()
        render()
        if (over) return
        worker.execute {
            try {
                for (moves in needs) {
                    if (revision != token) return@execute
                    g.analyses.put(moves, engine.analyze(g.n, moves, g.level))
                }
                runOnUiThread {
                    if (revision != token) return@runOnUiThread
                    thinking = false
                    if (!g.reviewing && !g.humanTurn && g.trial == null) {
                        val reply = checkNotNull(g.analyses.get(line)).reply(g.level)
                        if (Position(g.n, line + reply).error != null) {
                            g.analyses.remove(line)
                            failed = true
                            render()
                        } else {
                            g.play(reply)
                            update()
                        }
                    } else render()
                }
            } catch (e: Exception) {
                Log.e("YiSi", "Local analysis failed", e)
                runOnUiThread { if (revision == token) { failed = true; thinking = false; render() } }
            }
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun box(color: Int, radius: Int = 14) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun LinearLayout.row() = LinearLayout(this@MainActivity).also {
        it.gravity = Gravity.CENTER_VERTICAL
        addView(it, MATCH_PARENT, WRAP_CONTENT)
    }
    private fun LinearLayout.text(value: String, size: Int = 14, color: Int = ink,
                                  bold: Boolean = false, weight: Float = 0f) = TextView(this@MainActivity).also {
        it.text = value
        it.textSize = size.toFloat()
        it.setTextColor(color)
        if (bold) it.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        it.setLineSpacing(dp(1).toFloat(), 1.03f)
        it.setPadding(0, dp(3), 0, dp(3))
        addView(it, Params(if (weight > 0f) 0 else WRAP_CONTENT, WRAP_CONTENT, weight))
    }
    private fun LinearLayout.button(title: String, active: Boolean = true, primary: Boolean = false,
                                    weight: Float = 1f, click: () -> Unit) {
        val bg = if (primary) jade else paper
        val btn = Button(this@MainActivity).apply {
            text = title
            textSize = 14f
            isAllCaps = false
            isEnabled = active
            alpha = if (active) 1f else .45f
            minimumWidth = 0
            minWidth = 0
            minHeight = dp(46)
            minimumHeight = dp(46)
            setPadding(dp(4), dp(5), dp(4), dp(5))
            setTextColor(if (primary) Color.WHITE else jade)
            background = RippleDrawable(ColorStateList.valueOf(0x250c8b7c), box(bg, 12), null)
            stateListAnimator = null
            setOnClickListener { click() }
        }
        addView(btn, Params(if (weight == 0f) dp(58) else 0, WRAP_CONTENT, weight).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        })
    }
    private fun LinearLayout.card(color: Int = paper) = column().also {
        it.setPadding(dp(13), dp(10), dp(13), dp(11))
        it.background = box(color, 16)
        addView(it, Params(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
    }

    private val showGuide get() = wide && game.n == 9 && (game.trial != null || game.branch != null)

    @Suppress("DEPRECATION")
    private fun layout() {
        val config = resources.configuration
        wide = config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenWidthDp >= 570
        if (showGuide != hidingBars) {
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.let {
                    val bars = WindowInsets.Type.systemBars()
                    if (showGuide) {
                        it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        it.hide(bars)
                    } else it.show(bars)
                }
            } else {
                val decor = window.decorView
                if (showGuide) normalSystemUi = decor.systemUiVisibility
                decor.systemUiVisibility = if (showGuide) normalSystemUi or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION else normalSystemUi
            }
            hidingBars = showGuide
        }
        guide = if (showGuide) TrialPanel(this, ::choose) else null
        guide?.let {
            board = it.board
            setContentView(it)
            return
        }
        val root = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            val inset = dp(if (wide) 7 else 10)
            setPadding(inset, dp(4), inset, dp(4))
        }
        val shell = FrameLayout(this).apply { fitsSystemWindows = true }
        shell.addView(root)
        controls = column()
        board = BoardView(this, false, ::choose)
        actions = column()
        details = column()
        scroll = ScrollView(this).apply { addView(details); isVerticalScrollBarEnabled = false }
        if (wide) {
            val left = ScrollView(this).apply { addView(controls); isVerticalScrollBarEnabled = false }
            root.addView(left, Params(0, MATCH_PARENT, .9f))
            val width = minOf(config.screenHeightDp, (config.screenWidthDp * .49).toInt())
            root.addView(board, Params(dp(width), MATCH_PARENT).apply { setMargins(dp(5), 0, dp(5), 0) })
            val right = column()
            right.addView(actions)
            right.addView(scroll, Params(MATCH_PARENT, 0, 1f))
            root.addView(right, Params(0, MATCH_PARENT, 1.16f))
        } else {
            root.addView(controls)
            root.addView(board, Params(MATCH_PARENT, dp(minOf(config.screenWidthDp - 16, (config.screenHeightDp * .49).toInt()))))
            root.addView(actions)
            root.addView(scroll, Params(MATCH_PARENT, 0, 1f))
        }
        setContentView(shell)
    }

    private fun render() {
        val g = game
        if ((guide != null) != showGuide) layout()
        guide?.let { renderGuide(it); return }
        val pos = g.position
        val line = g.line
        val n = g.n
        val trial = g.trial
        val branch = g.branch
        val current = g.analyses.get(line)
        val last = line.lastOrNull() ?: PASS
        val sequence = branch?.pv?.take(g.depth).orEmpty()
        val shown = if (sequence.isEmpty()) pos else Position(n, line + sequence)
        if (shown.error != null) {
            g.branch = null
            toast("该变化已终局或不符合当前规则")
            render()
            return
        }
        board.display(shown, last, trial != null, sequence)
        controls.removeAllViews(); actions.removeAllViews(); details.removeAllViews()
        val status = when {
            branch != null -> "变化 ${g.depth} / ${branch.pv.size}"
            trial != null -> "试走 · ${label(n, trial)}"
            g.reviewing -> "复盘 · 第 ${g.cursor} 手"
            g.resigned -> "终局 · 你已认输"
            pos.over -> if (g.counted) "终局" else "核对死活"
            !g.humanTurn -> "对方思考中"
            else -> "你执${if (g.humanBlack) "黑" else "白"} · 第 ${g.cursor + 1} 手"
        }
        val brand = controls.row()
        brand.addView(ImageView(this).apply { setImageResource(R.drawable.mark) }, dp(32), dp(32))
        brand.text("  弈思围棋", 18, ink, true, 1f)
        val menu = if (wide) controls.row() else brand
        menu.button("新局", primary = true, weight = if (wide) 1f else 0f) { newGame() }
        menu.button("设置", weight = if (wide) 1f else 0f) { settings() }
        if (wide) {
            val summary = controls.card(ink)
            summary.text(status, 17, Color.WHITE, true)
            summary.text("$n 路   /   ${g.level.title}   /   贴 $KOMI", 12, 0xffbcddd0.toInt())
            summary.text("黑提 ${pos.blackTaken}     白提 ${pos.whiteTaken}", 13, Color.WHITE)
        } else {
            val title = controls.row()
            title.text(status, 15, if (trial != null) orange else jade, true, 1f)
            title.text("$n 路 · ${g.level.title}    黑提 ${pos.blackTaken}  白提 ${pos.whiteTaken}", 12, muted)
        }
        val nav = if (wide) controls else actions
        if (trial == null && branch == null) {
            val row = nav.row()
            row.button("上手", g.cursor > 0) { seek(g.cursor - 1) }
            row.button("下手", g.reviewing) { seek(g.cursor + 1) }
            val tools = if (wide) nav.row() else row
            if (g.reviewing) {
                tools.button("开局") { seek(0) }
                tools.button("回实战", primary = true) { seek(g.history.size) }
            } else {
                tools.button("悔棋", g.canUndo) { g.undo(); update() }
                if (!pos.over && !g.resigned) tools.button("停一手", g.humanTurn) { choose(PASS) }
                else if (!g.resigned) tools.button(if (g.counted) "重数" else "确认", primary = true) {
                    g.counted = !g.counted; g.save(prefs); render()
                }
            }
        }
        if (branch != null) {
            val row = actions.row()
            row.button("退一步", g.depth > 0) { g.depth--; render() }
            row.button("进一步", g.depth < branch.pv.size) { g.depth++; render() }
            row.button("退出", primary = true) { g.branch = null; render() }
        } else if (trial != null) {
            val row = actions.row()
            row.button("取消试走") { seek(g.cursor) }
            if (!g.reviewing) row.button(if (trial == PASS) "确认停着" else "确认落子",
                !thinking && !failed, primary = true) { g.play(trial); update() }
        }
        if (wide && trial == null && branch == null && !pos.over && !g.resigned) {
            controls.text("  双指缩放 · 长按复位", 12, muted)
        }
        if (failed) {
            details.card().text("本地引擎没有完成搜索。棋局已保留，请重试。", 14, orange)
            details.row().button("重试分析", primary = true) { update() }
            return
        }
        if (g.resigned && !g.reviewing) {
            details.card(ink).text(if (g.humanBlack) "黑方认输 · 白胜" else "白方认输 · 黑胜", 20, Color.WHITE, true)
            return
        }
        if (pos.over) {
            val result = details.card(ink)
            if (trial != null) result.text("双方停着将进入数子", 16, Color.WHITE, true)
            else {
                result.text(lead(pos.black - pos.white), 22, Color.WHITE, true)
                result.text("黑 ${pos.black}  ·  白 ${pos.white}（含贴目）", 14, Color.WHITE)
                if (!g.counted) details.card().text("红叉标出推测的死子。轻点棋串修正，公气不计，核对后确认结果。")
            }
            return
        }
        val score = details.card()
        if (current != null) {
            val heading = score.row()
            heading.text(lead(current.score), 18, jade, true, 1f)
            heading.text("${current.visits} 访问", 12, muted)
            val bar = score.row()
            bar.addView(View(this).apply { background = box(ink, 4) }, Params(0, dp(6), current.rate.toFloat()))
            bar.addView(View(this).apply { background = box(0xffe0dbcb.toInt(), 4) }, Params(0, dp(6), (1-current.rate).toFloat()))
            val rates = score.row()
            rates.text("黑 ${decimal(current.rate * 100)}%", 12, ink, true, 1f)
            rates.text("白 ${decimal((1 - current.rate) * 100)}%", 12, muted, true)
        } else {
            score.text(if (trial == null) "正在判断形势…" else "正在推演对方应手…", 16, jade, true)
            score.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true })
        }
        val note = details.card(if (trial == null) mint else 0xffffebd8.toInt())
        val before = g.analyses.get(line.dropLast(1))
        val message = when {
            line.isEmpty() -> "先在棋盘上选一个落点。看看对方怎么应，再决定要不要下。"
            before != null && current != null -> review(n, line, before, current)
            else -> "正在比较落子前后的胜率与目差。"
        }
        note.text(if (trial == null) "局面笔记" else "假设推演", 13, if (trial == null) jade else orange, true)
        note.text(message, 14)
        if (current != null) {
            if (trial != null || g.reviewing || branch != null) {
                details.text(if (line.size % 2 == 1) "  白方应手 · 轻点看变化" else "  黑方应手 · 轻点看变化", 13, muted, true)
                current.lines.take(3).forEachIndexed { i, option ->
                    val pv = option.pv.joinToString("  ") { label(n, it) }
                    val item = details.card(if (option == branch) mint else paper)
                    item.text("${'A' + i}    ${label(n, option.move)}    ·    ${lead(option.score)}", 15, jade, true)
                    item.text("黑胜率 ${decimal(100 * option.rate)}%   /   $pv", 13, muted)
                    item.contentDescription = "变化${'A' + i}，$pv"
                    item.isFocusable = true
                    item.setOnClickListener { g.branch = option; g.depth = option.pv.size; render() }
                }
            } else if (line.isNotEmpty()) {
                details.row().button("查看后续变化") {
                    g.branch = current.lines.first(); g.depth = g.branch!!.pv.size; render()
                }
            }
            if (line.isNotEmpty()) {
                if (online != null) details.card().text(online!!)
                else details.row().button("联网讲解") { explain(message, current) }
            }
        }
        details.text("  KataGo · ${g.level.model.substringBefore('.')}   /   中国数子法 · 贴 $KOMI 目", 12, muted)
    }

    private fun renderGuide(panel: TrialPanel) {
        val g = game
        val base = g.base
        val committedLast = base.lastOrNull() ?: PASS
        val trial = g.trial
        if (trial != null) {
            val line = g.line
            val before = g.analyses.get(base)
            val current = g.analyses.get(line)
            val options = current?.lines.orEmpty().filter { option ->
                option.pv.isNotEmpty() && Position(g.n, line + option.pv.take(4)).error == null
            }.take(3)
            val selected = g.branch?.takeIf { it in options } ?: options.firstOrNull()
            panel.board.display(g.position, trial, true, selected?.pv.orEmpty().take(4),
                line.size % 2 == 0, committedLast)
            panel.renderTrial(g, before, current, options, selected, thinking, failed, online,
                pass = { choose(PASS) },
                cancel = { seek(g.cursor) },
                resign = {
                    AlertDialog.Builder(this).setTitle("确认认输？").setMessage("认输将结束本局，棋谱会保留。")
                        .setNegativeButton("取消", null).setPositiveButton("认输") { _, _ -> g.resign(); update() }.show()
                },
                select = { option ->
                    g.branch = option
                    g.depth = minOf(option.pv.size, 4)
                    panel.board.display(g.position, trial, true, option.pv.take(4),
                        line.size % 2 == 0, committedLast)
                },
                confirm = { g.play(trial); update() },
                explain = { if (before != null && current != null) explain(review(g.n, line, before, current), current) },
                retry = ::update)
            return
        }
        val variation = checkNotNull(g.branch)
        val pv = variation.pv.ifEmpty { listOf(variation.move) }
        val depth = g.depth.coerceIn(0, pv.size)
        val visible = pv.take(depth)
        val shown = Position(g.n, base + visible)
        if (shown.error != null) {
            g.branch = null
            toast("该变化已终局或不符合当前规则")
            render()
            return
        }
        val current = g.analyses.get(base)
        val options = current?.lines.orEmpty().filter { option ->
            option.pv.isNotEmpty() && Position(g.n, base + option.pv.first()).error == null
        }.take(3)
        val selected = variation.takeIf { it in options } ?: variation
        panel.board.display(shown, committedLast, false, visible,
            base.size % 2 == 0, committedLast, branch = true)
        panel.renderBranch(g, current, options, selected, failed, online,
            back = { g.depth = (g.depth - 1).coerceAtLeast(0); render() },
            forward = { g.depth = (g.depth + 1).coerceAtMost(pv.size); render() },
            select = { option -> g.branch = option; g.depth = option.pv.size; render() },
            exit = { g.branch = null; g.depth = 0; render() })
    }

    private fun newGame() {
        val panel = column().apply { setPadding(dp(18), dp(8), dp(18), dp(8)) }
        fun choices(title: String, values: List<String>, selected: Int): RadioGroup {
            panel.text(title, 14, jade, true)
            val group = RadioGroup(this).apply { orientation = LinearLayout.HORIZONTAL }
            values.forEachIndexed { i, value ->
                val radio = RadioButton(this).apply { id = View.generateViewId(); text = value; textSize = 14f }
                group.addView(radio, Params(0, dp(48), 1f))
                if (i == selected) group.check(radio.id)
            }
            panel.addView(group)
            return group
        }
        fun RadioGroup.index() = indexOfChild(findViewById<RadioButton>(checkedRadioButtonId))
        val sizes = listOf(9, 13, 19)
        val size = choices("棋盘", sizes.map { "$it 路" }, sizes.indexOf(game.n))
        val color = choices("执子", listOf("黑棋先行", "白棋后行"), if (game.humanBlack) 0 else 1)
        val level = choices("对手", Level.entries.map { it.title }, game.level.ordinal)
        panel.text("挑战档使用更大的网络，耗时较长。开始后会替换当前棋局。", 13, muted)
        AlertDialog.Builder(this).setTitle("新建对局").setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("取消", null).setPositiveButton("开始") { _, _ ->
                game = Game(sizes[size.index()], color.index() == 0, Level.entries[level.index()])
                board.resetZoom(); update()
            }.show()
    }

    private fun settings() {
        val panel = column().apply { setPadding(dp(20), dp(8), dp(20), dp(8)) }
        panel.text("离线分析一直可用。联网讲解仅在你点击并确认后发送棋谱与分析。配置仅保留至本次会话结束。", 14, muted)
        fun field(hintText: String, value: String, secret: Boolean = false) = EditText(this).apply {
            hint = hintText; setText(value); isSingleLine = true; textSize = 14f
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            panel.addView(this)
        }
        val url = field("HTTPS 完整 Chat Completions 地址", coach?.url?.toString().orEmpty())
        val model = field("模型名称", coach?.model.orEmpty())
        val key = field("API 密钥（设置时填写）", "", true)
        panel.row().button("查看引擎和模型许可") {
            val notices = listOf("networks.txt", "generated/notices.txt").joinToString("\n") { assets.open(it).bufferedReader().use { r -> r.readText() } }
            AlertDialog.Builder(this).setTitle("第三方许可").setMessage(notices).setPositiveButton("关闭", null).show()
        }
        val dialog = AlertDialog.Builder(this).setTitle("讲解设置").setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("取消", null).setNeutralButton("关闭联网") { _, _ -> coach = null; update() }
            .setPositiveButton("启用", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                coach = Coach(URL(url.text.toString().trim()), model.text.toString().trim(), key.text.toString().trim())
                dialog.dismiss(); update()
            } catch (_: Exception) { toast("请填写有效的 HTTPS 地址、模型和密钥") }
        }
    }

    private fun explain(message: String, analysis: Analysis) {
        val service = coach ?: return settings()
        val token = revision
        val n = game.n
        val moves = game.line.joinToString(" ") { coord(n, it) }
        val pv = analysis.lines.first().pv.joinToString(" ") { coord(n, it) }
        val prompt = "$n 路，贴 $KOMI 目，黑先：$moves。$message\n参考变化：$pv"
        AlertDialog.Builder(this).setTitle("请求联网讲解？")
            .setMessage("将本局棋谱和引擎分析发送至 ${service.url.host}。服务商可能计费。")
            .setNegativeButton("取消", null).setPositiveButton("发送") { _, _ ->
                if (token != revision) return@setPositiveButton
                online = "正在请求讲解…"; render()
                network.execute {
                    val answer = try { service.explain(prompt) } catch (_: Exception) { null }
                    runOnUiThread {
                        if (token == revision) {
                            online = answer
                            if (answer == null) toast("请求失败，请检查网络和讲解设置")
                            render()
                        }
                    }
                }
            }.show()
    }
}
