package io.github.navy2016.yisi

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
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

    private fun screenshot(name: String, landscape: Boolean) {
        instrumentation.waitForIdleSync()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        assertEquals(landscape, image.width > image.height)
        File(context.filesDir, "$name.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        image.recycle()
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
            click("退出")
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
