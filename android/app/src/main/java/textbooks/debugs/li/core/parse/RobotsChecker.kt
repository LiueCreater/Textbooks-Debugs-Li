package textbooks.debugs.li.core.parse

import textbooks.debugs.li.core.model.RobotsResult
import okhttp3.OkHttpClient
import okhttp3.Request

/** robots.txt 检查器：仅君子协议提示，不阻断抓取。 */
object RobotsChecker {

    private const val UA_MARKER = "woduspider"

    /**
     * 拉取 scheme://host/robots.txt 并解析 User-agent/Disallow。
     * 网络异常或非 200：fetched=false、allowed=null，返回中文说明，不抛异常。
     */
    suspend fun check(client: OkHttpClient, siteUrl: String): RobotsResult {
        val host = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://([^/?#]+)""")
            .find(siteUrl)?.groupValues?.get(1)
            ?: return RobotsResult(false, null, "", "无法解析站点地址：$siteUrl")
        val scheme = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*)://""")
            .find(siteUrl)?.groupValues?.get(1) ?: "https"
        val robotsUrl = "$scheme://$host/robots.txt"

        val body = try {
            val request = Request.Builder().url(robotsUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return RobotsResult(
                        false, null, "",
                        "robots.txt 返回 HTTP ${response.code}，无法判定是否允许"
                    )
                }
                response.body?.string().orEmpty()
            }
        } catch (e: Exception) {
            return RobotsResult(false, null, "", "无法获取 robots.txt：${e.message ?: "网络异常"}")
        }

        val (allowed, message) = interpret(body)
        return RobotsResult(true, allowed, body.trim(), message)
    }

    private fun interpret(raw: String): Pair<Boolean, String> {
        var active = false
        var disallowNonEmpty = false
        var explicitAllow = false

        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val lower = trimmed.lowercase()
            when {
                lower.startsWith("user-agent:") -> {
                    val token = trimmed.substringAfter(':', "").trim().lowercase()
                    active = token == "*" || token == UA_MARKER || UA_MARKER in token
                }
                lower.startsWith("disallow:") -> {
                    if (!active) return@forEach
                    val path = trimmed.substringAfter(':', "").trim()
                    if (path.isEmpty()) explicitAllow = true else disallowNonEmpty = true
                }
            }
        }

        return when {
            disallowNonEmpty -> false to "robots.txt 声明部分路径禁止抓取（仅提示，请遵守）"
            explicitAllow -> true to "robots.txt 允许访问"
            else -> true to "robots.txt 未声明禁止路径"
        }
    }
}
