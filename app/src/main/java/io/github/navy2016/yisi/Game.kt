package io.github.navy2016.yisi

import android.content.SharedPreferences

class Game(val n: Int, val humanBlack: Boolean, val level: Level, moves: List<Int> = emptyList(),
           private var dead: Set<Int> = emptySet(), var counted: Boolean = false, resigned: Boolean = false) {
    var resigned = resigned
        private set
    var history = moves
        private set
    var cursor = history.size
        private set
    var trial: Int? = null
        private set
    val reviewing get() = cursor != history.size
    val humanTurn get() = (cursor % 2 == 0) == humanBlack
    val base get() = history.take(cursor)
    val line get() = trial?.let { base + it } ?: base
    val position get() = Position(n, line, if (reviewing || trial != null) emptySet() else dead)
    val canUndo get() = !resigned && history.size > (if (humanBlack) 0 else 1)
    val analyses = android.util.LruCache<List<Int>, Analysis>(100)
    var branch: Variation? = null
    var depth = 0

    fun seek(index: Int) {
        cursor = index.coerceIn(0, history.size)
        trial = null
        branch = null
        depth = 0
    }

    fun select(p: Int): String? {
        val error = Position(n, base + p).error
        if (error == null) {
            seek(cursor)
            trial = p
        }
        return error
    }

    fun play(p: Int) {
        check(!reviewing && !resigned)
        val next = history + p
        val pos = Position(n, next)
        check(pos.error == null) { pos.error.orEmpty() }
        if (pos.over) {
            analyses.get(history)?.let { dead = pos.estimateDead(it.ownership) }
        }
        history = next
        seek(history.size)
    }

    fun undo() {
        if (!canUndo) return
        history = history.dropLast(if ((history.size % 2 == 0) == humanBlack) 2 else 1)
        dead = emptySet()
        counted = false
        seek(history.size)
    }

    fun resign() {
        seek(history.size)
        resigned = true
    }

    fun toggleDead(p: Int) {
        val chain = position.chain(p)
        if (chain >= 0) dead = if (chain in dead) dead - chain else dead + chain
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit().putInt("size", n).putBoolean("black", humanBlack).putInt("level", level.ordinal)
            .putString("moves", history.joinToString(",")).putString("dead", dead.joinToString(","))
            .putBoolean("counted", counted).putBoolean("resigned", resigned).apply()
    }

    companion object {
        fun restore(prefs: SharedPreferences): Game {
            fun numbers(key: String) = prefs.getString(key, "").orEmpty().split(',').filter { it.isNotEmpty() }.map(String::toInt)
            return Game(prefs.getInt("size", 19), prefs.getBoolean("black", true),
                Level.entries[prefs.getInt("level", 1)], numbers("moves"), numbers("dead").toSet(),
                prefs.getBoolean("counted", false), prefs.getBoolean("resigned", false))
        }
    }
}
