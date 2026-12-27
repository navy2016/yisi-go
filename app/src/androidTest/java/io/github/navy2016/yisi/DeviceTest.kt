package io.github.navy2016.yisi

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL

class DeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun replayAndReview() {
        for (n in listOf(9, 13, 19)) {
            for (p in PASS until n*n) assertEquals(p, point(n, coord(n, p)))
        }
        val g = Game(9, false, Level.START)
        g.play(1)
        assertTrue(g.humanTurn)
        assertNotNull(g.select(1))
        assertNull(g.select(0))
        assertEquals(1, g.history.size)
        g.play(0); g.play(9)
        assertEquals(1, g.position.blackTaken)
        assertEquals(0, g.position.stone(0))
        g.seek(2)
        assertEquals(2, g.position.stone(0))
        g.undo()
        assertEquals(listOf(1), g.history)
        g.play(PASS); g.play(PASS)
        assertTrue(g.position.over)
        g.toggleDead(1)
        assertEquals(0, g.position.black)
        assertTrue(runCatching { Coach(URL("http://localhost"), "local", "test") }.isFailure)

        val live = Game(9, true, Level.START, listOf(40, 38))
        assertNull(live.select(33))
        live.resign()
        val prefs = context.getSharedPreferences("resign-test", Context.MODE_PRIVATE)
        live.save(prefs)
        val restored = Game.restore(prefs)
        assertTrue(restored.resigned)
        assertFalse(restored.canUndo)
        assertEquals(listOf(40, 38), restored.history)
        assertNull(live.trial)
        assertTrue(runCatching { restored.play(33) }.isFailure)
    }

    @Test fun networksAndSearchBudgets() {
        KataGo(context).use { engine ->
            val moves = listOf(20, 60, 24, 56)
            for (level in Level.entries) {
                val a = engine.analyze(9, moves, level)
                assertTrue(a.visits >= level.visits)
                assertEquals(81, a.ownership.size)
                assertTrue(a.lines.first().pv.isNotEmpty())
                assertNull(Position(9, moves + a.reply(level)).error)
                if (level == Level.MATCH) assertEquals(a.lines.first().move, a.reply(level))
            }
            for (n in listOf(13, 19)) {
                val a = engine.analyze(n, emptyList(), Level.STUDY)
                assertEquals(n * n, a.ownership.size)
                assertNotEquals(PASS, a.lines.first().move)
            }
        }
    }

    private fun tree(v: View): List<View> = buildList {
        add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) addAll(tree(v.getChildAt(i)))
    }

    private fun await(scenario: ActivityScenario<MainActivity>, condition: (List<View>) -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 120000
        while (SystemClock.elapsedRealtime() < end) {
            var done = false
            scenario.onActivity {
                val views = tree(it.window.decorView)
                check(views.none { v -> v is Button && v.text == "重试分析" }) { "Engine failed" }
                done = condition(views)
            }
            if (done) return
            SystemClock.sleep(150)
        }
        fail("UI state timed out")
    }

    private fun screenshot(name: String, landscape: Boolean, window: Window? = null, mismatch: (Bitmap) -> String? = { null }) {
        val end = SystemClock.elapsedRealtime() + 8000
        var problem = "no bitmap"
        do {
            instrumentation.waitForIdleSync()
            val automation = instrumentation.uiAutomation
            val image = if (window != null && Build.VERSION.SDK_INT >= 34) automation.takeScreenshot(window) else automation.takeScreenshot()
            if (image != null) try {
                val error = if (landscape == (image.width > image.height)) mismatch(image) else "unexpected orientation"
                if (error == null || problem == "no bitmap" || SystemClock.elapsedRealtime() + 100 >= end) {
                    val file = if (error == null) name else "$name-failure"
                    File(context.filesDir, "$file.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    if (error == null) return
                }
                problem = checkNotNull(error)
            } finally { image.recycle() }
            SystemClock.sleep(75)
        } while (SystemClock.elapsedRealtime() < end)
        fail("$name screenshot did not show the expected frame: $problem")
    }

    @Test fun normalBoardStonesAreOpaque() {
        lateinit var image: Bitmap
        instrumentation.runOnMainSync {
            val view = BoardView(context, false, {})
            view.layout(0, 0, 400, 400)
            image = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
            view.display(Position(9, listOf(40)), 40, false, emptyList())
            view.draw(Canvas(image))
        }
        val pixel = image.getPixel(200, 200)
        assertTrue(
            "stone center should be opaque black, got ${Integer.toHexString(pixel)}",
            Color.alpha(pixel) == 255 && Color.red(pixel) < 100 && Color.green(pixel) < 100 && Color.blue(pixel) < 100
        )
        image.recycle()
    }

    @Test fun landscapeBranchUsesGuideBoardForAllSizes() {
        for (n in listOf(9, 13, 19)) {
            val prefs = context.getSharedPreferences("game", Context.MODE_PRIVATE)
            val middle = n * n / 2
            val opening = listOf(middle, middle - 2)
            Game(n, true, Level.STUDY, opening).save(prefs)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                await(scenario) { it.first().width > it.first().height }
                await(scenario) { views ->
                    views.any { it is Button && it.text == "查看后续变化" && it.isEnabled }
                }
                scenario.onActivity { activity ->
                    val views = tree(activity.window.decorView)
                    assertTrue(views.filterIsInstance<Button>().single { it.text == "查看后续变化" }.performClick())
                }
                await(scenario) { views ->
                    views.any { it is Button && it.text == "退出" && it.isEnabled } &&
                        views.any { it.contentDescription?.startsWith("变化A") == true } &&
                        views.any { it.isSelected }
                }
                val screenshotName = "branch-guide-$n"
                val boardBounds = Rect()
                val decorBounds = Rect()
                lateinit var branchWindow: Window
                scenario.onActivity { activity ->
                    val views = tree(activity.window.decorView)
                    val board = views.filterIsInstance<BoardView>().single()
                    assertTrue(board.contentDescription.toString().contains("变化 "))
                    assertTrue(views.any { it is TextView && it.text == "变化推演" })
                    assertTrue(views.any { it is Button && it.text == "退一步" })
                    assertTrue(views.any { it is Button && it.text == "退出" && it.isEnabled })
                    branchWindow = activity.window
                    assertTrue(activity.window.decorView.getGlobalVisibleRect(decorBounds))
                    assertTrue(board.getGlobalVisibleRect(boardBounds))
                }
                screenshot(screenshotName, true, branchWindow) { bitmap ->
                    if (bitmap.width != decorBounds.width() || bitmap.height != decorBounds.height()) {
                        "bitmap ${bitmap.width}×${bitmap.height}, decor=$decorBounds"
                    } else {
                        var gold = 0
                        var purple = 0
                        val left = (boardBounds.left - decorBounds.left).coerceAtLeast(0)
                        val top = (boardBounds.top - decorBounds.top).coerceAtLeast(0)
                        val right = (boardBounds.right - decorBounds.left).coerceAtMost(bitmap.width)
                        val bottom = (boardBounds.bottom - decorBounds.top).coerceAtMost(bitmap.height)
                        var y = top
                        while (y < bottom) {
                            var x = left
                            while (x < right) {
                                val color = bitmap.getPixel(x, y)
                                if (kotlin.math.abs(Color.red(color) - 231) <= 12 &&
                                    kotlin.math.abs(Color.green(color) - 185) <= 12 &&
                                    kotlin.math.abs(Color.blue(color) - 107) <= 12) gold++
                                if (Color.blue(color) > Color.red(color) + 20 && Color.red(color) > Color.green(color) + 15) purple++
                                x += 3
                            }
                            y += 3
                        }
                        if (gold > 1000 && purple > 20) null
                        else "native guide colors missing: gold=$gold purple=$purple region=$boardBounds"
                    }
                }
                assertEquals(opening, Game.restore(prefs).history)
                scenario.onActivity { activity ->
                    assertTrue(tree(activity.window.decorView).filterIsInstance<Button>()
                        .single { it.text == "退出" }.performClick())
                }
                await(scenario) { views -> views.none { it is Button && it.text == "退出" } }
                assertEquals(opening, Game.restore(prefs).history)
            }
        }
    }

    @Test fun landscapeTrialScrollAndSwitch() {
        val prefs = context.getSharedPreferences("game", Context.MODE_PRIVATE)
        val opening = listOf(point(9, "E5"), point(9, "C5"))
        Game(9, true, Level.STUDY, opening).save(prefs)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            await(scenario) { it.first().width > it.first().height }
            scenario.onActivity { activity ->
                val board = tree(activity.window.decorView).filterIsInstance<BoardView>().single()
                val step = (minOf(board.width, board.height) - 4 * activity.resources.displayMetrics.density) / 10.25f
                val now = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(now, now + action * 30L, action,
                        board.width / 2f + 2 * step, board.height / 2f - step, 0)
                    board.dispatchTouchEvent(event)
                    event.recycle()
                }
            }
            await(scenario) { views ->
                views.any { it.contentDescription?.startsWith("变化B") == true } &&
                    views.any { it is Button && it.text == "确认落子" && it.isEnabled }
            }
            assertEquals(opening, Game.restore(prefs).history)
            fun bounds(view: View) = Rect().also { assertTrue(view.getGlobalVisibleRect(it)) }
            val fixedBoard = Rect()
            val fixedConfirm = Rect()
            var firstTrace = ""
            var responseScroll: ScrollView? = null
            fun trialScreenshot(name: String) {
                val card = Rect()
                val decor = Rect()
                lateinit var window: Window
                scenario.onActivity { activity ->
                    window = activity.window
                    decor.set(bounds(window.decorView))
                    card.set(bounds(tree(window.decorView).single { it.contentDescription?.startsWith("变化A") == true }))
                }
                screenshot(name, true, window) { bitmap ->
                    if (bitmap.width != decor.width() || bitmap.height != decor.height()) {
                        "bitmap ${bitmap.width}×${bitmap.height}, decor=$decor"
                    } else {
                        val backdrop = bitmap.getPixel(fixedBoard.left - decor.left + 8, fixedBoard.centerY() - decor.top)
                        val x = card.right - decor.left - card.width() / 25
                        val top = card.top - decor.top
                        val expected = 0xfff4eae1.toInt()
                        val start = top - card.width() / 18
                        val end = top + card.width() / 8
                        val firstFill = (start.coerceAtLeast(0) until end).firstOrNull { bitmap.getPixel(x, it) == expected }
                        if (backdrop == 0xfff6ece2.toInt() && firstFill != null && kotlin.math.abs(firstFill - top) <= card.width() / 25) null
                        else "board=${Integer.toHexString(backdrop)}, card=$card, fillStarts=$firstFill"
                    }
                }
            }
            scenario.onActivity { activity ->
                val views = tree(activity.window.decorView)
                val board = views.filterIsInstance<BoardView>().single()
                val confirm = views.filterIsInstance<Button>().single { it.text == "确认落子" }
                fixedBoard.set(bounds(board))
                fixedConfirm.set(bounds(confirm))
                val record = views.filterIsInstance<TextView>().single { it.text == "走法记录" }
                assertEquals(record.height, bounds(record).height())
                for (button in views.filterIsInstance<Button>()) {
                    val visible = bounds(button)
                    assertEquals(button.height, visible.height())
                    assertEquals(button.width, visible.width())
                }
                firstTrace = board.contentDescription.toString()
                assertTrue(firstTrace.contains("试走 G6，变化 "))
                val first = views.single { it.contentDescription?.startsWith("变化A") == true }
                assertTrue(first.isSelected)
                assertTrue(bounds(first).height() < first.height)
                responseScroll = views.filterIsInstance<ScrollView>().single { first in tree(it) }
                assertEquals(0, checkNotNull(responseScroll).scrollY)
            }
            trialScreenshot("trial-01")
            scenario.onActivity { activity ->
                val views = tree(activity.window.decorView)
                val second = views.single { it.contentDescription?.startsWith("变化B") == true }
                val scroll = checkNotNull(responseScroll)
                scroll.scrollTo(0, second.bottom - scroll.height)
                assertTrue(scroll.scrollY > 0)
                assertEquals(second.height, bounds(second).height())
                assertEquals(fixedBoard, bounds(views.filterIsInstance<BoardView>().single()))
                assertEquals(fixedConfirm, bounds(views.filterIsInstance<Button>().single { it.text == "确认落子" }))
            }
            trialScreenshot("trial-04")
            scenario.onActivity { activity ->
                val views = tree(activity.window.decorView)
                val second = views.single { it.contentDescription?.startsWith("变化B") == true }
                val scroll = checkNotNull(responseScroll)
                val offset = scroll.scrollY
                assertTrue(second.performClick())
                assertTrue(second.isSelected)
                assertEquals(offset, scroll.scrollY)
                assertNotEquals(firstTrace, views.filterIsInstance<BoardView>().single().contentDescription.toString())
                assertTrue(views.filterIsInstance<Button>().single { it.text == "换走法" }.performClick())
            }
            await(scenario) { views -> views.none { it is Button && it.text == "确认落子" } }
            assertEquals(opening, Game.restore(prefs).history)
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            await(scenario) { it.first().height > it.first().width }
        }
    }

    @Test fun tapTrialRotateBranchConfirmAndUndo() {
        val prefs = context.getSharedPreferences("game", Context.MODE_PRIVATE)
        val opening = "D16 Q4 Q16 D4 F3 C6 C4 C5 D5 E5 E4 F5 F4 J4 C14 F17 F15 D17 C17 E16"
            .split(' ').map { point(19, it) }
        Game(19, true, Level.STUDY, opening).save(prefs)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun click(title: String) = await(scenario) { views ->
                views.filterIsInstance<Button>().firstOrNull { it.text == title && it.isEnabled }?.performClick() == true
            }
            await(scenario) { views -> views.filterIsInstance<TextView>().any { it.text.endsWith("访问") } }
            screenshot("portrait", false)
            scenario.onActivity { activity ->
                val board = tree(activity.window.decorView).filterIsInstance<BoardView>().single()
                val now = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val e = MotionEvent.obtain(now, now + action * 30L, action, board.width / 2f, board.height / 2f, 0)
                    board.dispatchTouchEvent(e)
                    e.recycle()
                }
            }
            await(scenario) { views -> views.any { it is Button && it.text == "确认落子" && it.isEnabled } }
            assertEquals(opening, Game.restore(prefs).history)
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            await(scenario) { views -> views.first().width > views.first().height && views.any { it.contentDescription?.startsWith("变化A") == true } }
            await(scenario) { views -> views.firstOrNull { it.contentDescription?.startsWith("变化A") == true }?.performClick() == true }
            screenshot("landscape", true)
            click("确认落子")
            await(scenario) { views -> Game.restore(prefs).history.size == opening.size + 2 && views.any { it is TextView && it.text.endsWith("访问") } }
            val result = Game.restore(prefs)
            assertEquals(1, result.position.stone(180))
            assertNull(result.position.error)
            click("上手"); click("回实战"); click("悔棋")
            assertEquals(opening, Game.restore(prefs).history)
        }
    }
}
