package io.github.navy2016.yisi

import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class Variation(val move: Int, val pv: List<Int>, val rate: Double, val score: Double)
data class Analysis(val rate: Double, val score: Double, val visits: Int,
                    val lines: List<Variation>, val ownership: DoubleArray) {
    fun reply(level: Level): Int {
        val best = lines.first().move
        if (best == PASS) return PASS
        val count = when (level) {
            Level.START -> 5
            Level.STUDY -> if (Random.nextInt(5) == 0) 2 else 1
            Level.MATCH -> 1
        }
        return lines.take(count).filter { it.move != PASS }.random().move
    }
}

class KataGo(private val context: Context) : AutoCloseable {
    private val watchdog = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var process: Process? = null
    @Volatile private var closed = false
    private var loaded = ""
    private lateinit var input: BufferedWriter
    private lateinit var output: BufferedReader
    private var serial = 0

    private fun install(asset: String, name: String): File {
        val file = File(context.noBackupFilesDir, name)
        if (!file.isFile) {
            val temp = File.createTempFile("install", ".part", file.parentFile)
            try {
                context.assets.open(asset).use { src -> temp.outputStream().use { src.copyTo(it) } }
                check(temp.renameTo(file))
            } finally { temp.delete() }
        }
        return file
    }

    @Synchronized private fun start(model: String): Process {
        check(!closed)
        process?.let { if (loaded == model && it.isAlive) return it else it.destroyForcibly() }
        val binary = File(context.applicationInfo.nativeLibraryDir, "libkatago.so")
        val config = install("analysis.cfg", "analysis-1.cfg")
        val net = install("generated/$model", "1-$model")
        val builder = ProcessBuilder(binary.path, "analysis", "-config", config.path, "-model", net.path)
            .directory(context.cacheDir).redirectError(File(context.cacheDir, "engine.log"))
        builder.environment()["HOME"] = context.filesDir.path
        val child = builder.start()
        process = child
        loaded = model
        input = child.outputStream.bufferedWriter()
        output = child.inputStream.bufferedReader()
        return child
    }

    // All queries run on one worker so that only one reader owns the JSON stream.
    fun analyze(n: Int, moves: List<Int>, level: Level): Analysis {
        val child = start(level.model)
        val id = (++serial).toString()
        val history = JSONArray()
        moves.forEachIndexed { i, p ->
            history.put(JSONArray().put(if (i % 2 == 0) "B" else "W").put(coord(n, p)))
        }
        val request = JSONObject().put("id", id).put("moves", history).put("rules", "chinese-ogs")
            .put("komi", KOMI).put("boardXSize", n).put("boardYSize", n)
            .put("maxVisits", level.visits).put("includeOwnership", true)
        val started = SystemClock.elapsedRealtime()
        val timeout = watchdog.schedule({ child.destroyForcibly(); Unit }, 100, TimeUnit.SECONDS)
        try {
            input.write(request.toString())
            input.newLine()
            input.flush()
            while (true) {
                val json = JSONObject(output.readLine() ?: error("KataGo 已退出"))
                check(!json.has("error")) { json.getString("error") }
                if (json.has("warning") || json.optString("id") != id) continue
                val root = json.getJSONObject("rootInfo")
                val info = json.getJSONArray("moveInfos")
                val lines = List(info.length()) { info.getJSONObject(it) }.sortedBy { it.getInt("order") }
                    .take(5).map { move ->
                        val pv = move.getJSONArray("pv")
                        Variation(point(n, move.getString("move")), List(pv.length()) { point(n, pv.getString(it)) },
                            move.getDouble("winrate"), move.getDouble("scoreLead"))
                    }
                val territory = json.getJSONArray("ownership")
                val result = Analysis(root.getDouble("winrate"), root.getDouble("scoreLead"), root.getInt("visits"),
                    lines, DoubleArray(n * n) { territory.getDouble(it) })
                check(result.rate in 0.0..1.0 && result.visits > 0 && result.lines.isNotEmpty())
                Log.i("YiSi", "${level.name} ${n}x$n ${result.visits} visits ${SystemClock.elapsedRealtime() - started} ms")
                return result
            }
        } catch (e: Exception) {
            child.destroyForcibly()
            throw e
        } finally { timeout.cancel(false) }
    }

    @Synchronized override fun close() {
        closed = true
        process?.destroyForcibly()
        watchdog.shutdownNow()
    }
}
