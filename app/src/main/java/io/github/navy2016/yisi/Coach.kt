package io.github.navy2016.yisi

import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.math.max

fun review(n: Int, moves: List<Int>, before: Analysis, after: Analysis): String {
    val sign = if (moves.size % 2 == 1) 1 else -1
    val lost = (before.score - after.score) * sign
    val swing = (after.rate - before.rate) * sign * 100
    val grade = when {
        lost < 0.5 -> "妙手"
        lost < 1.5 -> "好手"
        lost < 3 -> "可下"
        lost < 6 -> "缓手"
        else -> "失误"
    }
    val old = Position(n, moves.dropLast(1))
    val pos = Position(n, moves)
    val captured = pos.blackTaken + pos.whiteTaken - old.blackTaken - old.whiteTaken
    val played = moves.last()
    val best = before.lines.first().move
    val answer = after.lines.first().move
    return buildString {
        append(if (sign > 0) "黑 " else "白 ")
        append("${label(n, played)} · $grade  /  损 ${decimal(max(0.0, lost))} 目\n")
        append("本方胜率${if (swing >= 0) "+" else ""}${decimal(swing)} 个百分点。")
        if (captured > 0) append("提掉了 $captured 子。")
        if (pos.atari > 0) append("对方有 ${pos.atari} 子被打吃。")
        when {
            played == PASS -> append("把先手交给了对方，检查还有没有值得争的官子。")
            pos.liberties == 1 -> append("这串棋只剩一口气，算算被提后是否有回提。")
            pos.liberties == 2 -> append("这串棋只剩两口气，留意对方连续打吃。")
            captured == 0 && pos.atari == 0 -> append("落子后这串棋有 ${pos.liberties} 口气。")
        }
        if (best != played) append("对比 ${label(n, best)}，看哪一手能抢到先手。")
        append("对方首选：${label(n, answer)}。")
    }
}

class Coach(val url: URL, val model: String, private val key: String) {
    init {
        require(url.protocol == "https" && url.host.isNotEmpty() && url.userInfo == null && url.ref == null)
        require(model.isNotBlank() && key.isNotBlank() && key.none { it.isISOControl() })
    }

    fun explain(context: String): String {
        val message = JSONObject().put("role", "user").put("content",
            "你是围棋老师。根据以下实测数据，用简体中文讲清当前一手得失和后续应手，120字内，给一个思考问题。不要编造死活或胜率。\n$context")
        val body = JSONObject().put("model", model).put("messages", JSONArray().put(message))
            .put("stream", false).toString().toByteArray()
        val http = url.openConnection() as HttpsURLConnection
        try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 10000
            http.readTimeout = 30000
            http.requestMethod = "POST"
            http.setRequestProperty("Authorization", "Bearer $key")
            http.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            http.doOutput = true
            http.outputStream.use { it.write(body) }
            check(http.responseCode in 200..299)
            val text = http.inputStream.bufferedReader().use { reader ->
                val chunk = CharArray(4096)
                buildString {
                    while (true) {
                        val count = reader.read(chunk)
                        if (count < 0) break
                        require(length + count <= 256 * 1024)
                        append(chunk, 0, count)
                    }
                }
            }
            return JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                .getString("content").trim().also { require(it.isNotEmpty()) }
        } finally { http.disconnect() }
    }
}
