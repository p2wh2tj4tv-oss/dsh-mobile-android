package com.dshmobile.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.TimeZone
import java.util.UUID

data class SessionInfo(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val running: Boolean,
    val cwd: String?,
)

data class ChatMessage(
    val seq: Long,
    val role: String,
    val text: String,
)

data class ChatPage(
    val messages: List<ChatMessage>,
    val hasMore: Boolean,
)

class ApiException(message: String) : Exception(message)

/** Cookies live only for this process; the saved login link re-authenticates on launch. */
class MemoryCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (incoming in cookies) {
            this.cookies.removeAll {
                it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path
            }
            this.cookies.add(incoming)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        cookies.filter { it.matches(url) }
}

class DshApi(private val baseUrl: String, private val client: OkHttpClient) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    /** Set-Cookie style values for handing the native login cookie to a WebView. */
    fun cookieStrings(): List<String> = client.cookieJar
        .loadForRequest(baseUrl.toHttpUrl())
        .map { cookie ->
            buildString {
                append(cookie.name).append('=').append(cookie.value)
                append("; Path=").append(cookie.path)
                if (cookie.secure) append("; Secure")
                if (cookie.httpOnly) append("; HttpOnly")
            }
        }

    /** Exchange the one-time login token for the DSH browser cookie. */
    suspend fun login(loginUrl: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(loginUrl).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException(
                    if (response.code == 401) "登录链接无效或已过期，请重新获取登录链接。"
                    else "登录失败（HTTP ${response.code}）"
                )
            }
            response.body?.string()
        }
    }

    suspend fun listSessions(): List<SessionInfo> = withContext(Dispatchers.IO) {
        val value = rpc("session/list", JSONObject().put("_request", JSONObject()))
        val array = value.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SessionInfo>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val projections = item.optJSONObject("projections")
            val values = projections?.optJSONObject("values")
            val rawTitle = values?.opt("title")
            val title = (rawTitle as? String)?.takeIf { it.isNotBlank() } ?: "未命名会话"
            out.add(
                SessionInfo(
                    id = item.optString("sessionId"),
                    title = title,
                    updatedAt = item.optLong("updatedAt"),
                    running = item.optBoolean("running"),
                    cwd = item.optString("cwd").takeIf { it.isNotBlank() },
                )
            )
        }
        out
    }

    /** Start a fresh conversation in an existing workspace directory. */
    suspend fun createSession(cwd: String): String = withContext(Dispatchers.IO) {
        val value = rpc(
            "session/create",
            JSONObject().put("request", JSONObject().put("cwd", cwd)),
        )
        value.optString("sessionId").takeIf { it.isNotBlank() }
            ?: throw ApiException("未返回新会话的 sessionId")
    }

    /** Latest chat-visible text from a session history page. */
    suspend fun loadPage(sessionId: String, maxMessages: Int = 60): ChatPage =
        withContext(Dispatchers.IO) {
            val request = JSONObject()
                .put("address", JSONObject().put("kind", "session").put("sessionId", sessionId))
                .put("maxMessages", maxMessages)
            val value = rpc("session/page", JSONObject().put("request", request))
            val records = value.optJSONArray("records") ?: JSONArray()
            val messages = ArrayList<ChatMessage>()

            for (i in 0 until records.length()) {
                val event = records.optJSONObject(i)?.optJSONObject("event") ?: continue
                val seq = event.optLong("seq")
                val data = event.optJSONObject("data") ?: continue
                when (event.optString("type")) {
                    "user/message" -> {
                        val text = cleanUserText(textBlocks(data.optJSONArray("content")))
                        if (text.isNotBlank()) {
                            messages.add(ChatMessage(seq, "user", text))
                        }
                    }
                    "assistant/message" -> {
                        val message = data.optJSONObject("message") ?: continue
                        val text = textBlocks(message.optJSONArray("content"))
                        if (text.isNotBlank()) messages.add(ChatMessage(seq, "assistant", text))
                    }
                }
            }
            messages.sortBy { it.seq }
            ChatPage(messages = messages, hasMore = value.optBoolean("hasMore"))
        }

    /** Send a normal queue prompt exactly like the web composer does. */
    suspend fun prompt(sessionId: String, text: String) = withContext(Dispatchers.IO) {
        val request = JSONObject()
            .put("requestId", UUID.randomUUID().toString())
            .put("sessionId", sessionId)
            .put("mode", "queue")
            .put(
                "content",
                JSONArray().put(JSONObject().put("type", "text").put("text", text)),
            )
            .put("clientTimeZone", TimeZone.getDefault().id)
        val value = rpc("session/prompt", JSONObject().put("request", request))
        if (!value.optBoolean("accepted")) throw ApiException("发送未被接受")
    }

    private fun rpc(endpoint: String, args: JSONObject): JSONObject {
        val envelope = JSONObject()
            .put("type", "client-request")
            .put("rpcId", UUID.randomUUID().toString())
            .put("method", endpoint)
            .put("payload", JSONObject().put("args", args))
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/" + endpoint)
            .post(envelope.toString().toRequestBody(jsonType))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw ApiException("HTTP ${response.code}")
                val root = JSONObject(body)
                val result = root.optJSONObject("result")
                    ?: throw ApiException("响应格式异常")
                if (!result.optBoolean("ok")) {
                    val error = result.optJSONObject("error")
                    throw ApiException(error?.optString("message").orEmpty().ifBlank { "请求失败" })
                }
                return result.optJSONObject("value") ?: JSONObject()
            }
        } catch (e: IOException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException(e.message ?: "响应解析失败")
        }
    }

    private fun textBlocks(content: JSONArray?): String {
        if (content == null) return ""
        val parts = ArrayList<String>()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            if (block.optString("type") == "text") {
                val text = block.optString("text")
                if (text.isNotEmpty()) parts.add(text)
            }
        }
        return parts.joinToString("\n\n")
    }

    /**
     * DSH 的 IM 连接器会把 [im-chat … /] 和 [im-message …]正文[/im-message]
     * 这样的模型上下文原文放进 user message。手机上不能原样显示：既难看，也会露出
     * QQ/用户 ID 等元数据。这里只保留消息正文和发件人/时间这层可读信息。
     */
    private fun cleanUserText(raw: String): String {
        if (raw.trimStart().startsWith("<system-reminder>")) return ""
        val matches = imMessage.findAll(raw).toList()
        if (matches.isNotEmpty()) {
            val shown = matches.mapNotNull { match ->
                val attrs = imAttr.findAll(match.groupValues[1])
                    .associate { it.groupValues[1] to unescapeXml(it.groupValues[2]) }
                val body = unescapeXml(match.groupValues[2]).trim()
                if (body.isEmpty()) {
                    null
                } else {
                    val from = attrs["from"].orEmpty()
                    val time = attrs["time"].orEmpty()
                    if (from.isNotBlank()) "$from · $time\n$body" else body
                }
            }.joinToString("\n\n")
            if (shown.isNotBlank()) return shown
        }
        val withoutChat = imChat.replace(raw, "").trim()
        if (withoutChat.startsWith("<im-")) return ""
        return withoutChat
    }

    private fun unescapeXml(value: String): String = value
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

    private companion object {
        val imMessage = Regex("""<im-message\b([^>]*)>(.*?)</im-message>""", RegexOption.DOT_MATCHES_ALL)
        val imAttr = Regex("""(\w+)\s*=\s*"([^"]*)"""")
        val imChat = Regex("""<im-chat\b[^>]*/>""")
    }
}

/** Last path component that works for macOS/Linux `/` and Windows `\` paths. */
fun pathLeaf(path: String?): String? {
    if (path.isNullOrBlank()) return null
    val trimmed = path.trimEnd('/', '\\')
    if (trimmed.isEmpty()) return null
    return trimmed.substringAfterLast('/').substringAfterLast('\\').ifBlank { null }
}

fun buildDshHttpClient(cookies: CookieJar): OkHttpClient =
    OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()
