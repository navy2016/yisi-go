package io.github.navy2016.yisi

import java.util.Locale
import kotlin.math.abs

const val PASS = -1
const val LETTERS = "ABCDEFGHJKLMNOPQRST"
const val KOMI = 7.5
fun coord(n: Int, p: Int) = if (p == PASS) "pass" else "${LETTERS[p % n]}${n - p / n}"
fun label(n: Int, p: Int) = if (p == PASS) "停一手" else coord(n, p)
fun point(n: Int, s: String): Int {
    if (s.equals("pass", true)) return PASS
    val x = LETTERS.indexOf(s.first())
    val y = n - s.substring(1).toInt()
    require(x in 0 until n && y in 0 until n)
    return y * n + x
}
fun decimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)
fun lead(value: Double) = when {
    abs(value) < 0.05 -> "均势"
    else -> (if (value > 0) "黑" else "白") + " +${decimal(abs(value))} 目"
}

enum class Level(val title: String, val model: String, val visits: Int) {
    START("入门", "b10.txt.gz", 12),
    STUDY("进阶", "b10.txt.gz", 36),
    MATCH("挑战", "b18.bin.gz", 96)
}

object Rules {
    init { System.loadLibrary("yisi") }
    external fun position(n: Int, moves: IntArray, dead: IntArray): IntArray
}

class Position(val n: Int, moves: List<Int>, val dead: Set<Int> = emptySet()) {
    private val data = Rules.position(n, moves.toIntArray(), dead.toIntArray())
    val error = when (data[0]) {
        -2 -> "这里已有棋子"
        -3 -> "禁入点：落子后无气，也没有提子"
        -4 -> "全局同形，请先在别处找劫材"
        -5 -> "双方已停着，棋局结束"
        -1 -> "落点不在棋盘内"
        else -> null
    }
    val blackTaken get() = data[0]
    val whiteTaken get() = data[1]
    val liberties get() = data[2]
    val atari get() = data[3]
    val over get() = data[4] == 2
    val black get() = data[5]
    val white get() = data[6] + KOMI
    fun stone(p: Int) = data[7 + p]
    fun owner(p: Int) = data[7 + n * n + p]
    fun chain(p: Int) = data[7 + 2 * n * n + p]

    fun estimateDead(ownership: DoubleArray): Set<Int> {
        val chains = ownership.indices.filter { stone(it) != 0 }.groupBy { chain(it) }
        return chains.filterValues { group ->
            group.all { if (stone(it) == 1) ownership[it] < -0.8 else ownership[it] > 0.8 }
        }.keys
    }
}
