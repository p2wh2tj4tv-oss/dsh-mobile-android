package com.dshmobile.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class DshScreen { CONNECT, SESSIONS, CHAT, WEB }

data class LoginTarget(
    val original: String,
    val baseUrl: String,
    val token: String?,
)

class DshViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cookies = MemoryCookieJar()
    private val http = buildDshHttpClient(cookies)
    private var api: DshApi? = null
    private var connectJob: Job? = null
    private var pollJob: Job? = null
    /** Bumped whenever the open chat changes; stale HTTP results must never land. */
    private var chatEpoch = 0

    var screen by mutableStateOf(DshScreen.CONNECT)
        private set
    var loginUrl by mutableStateOf(prefs.getString(KEY_LOGIN_URL, null))
        private set
    var connecting by mutableStateOf(false)
        private set
    var connectError by mutableStateOf<String?>(null)
        private set

    var sessions by mutableStateOf<List<SessionInfo>>(emptyList())
        private set
    var sessionsLoading by mutableStateOf(false)
        private set
    var sessionsError by mutableStateOf<String?>(null)
        private set
    var creating by mutableStateOf(false)
        private set
    var createError by mutableStateOf<String?>(null)
        private set

    var currentSessionId by mutableStateOf<String?>(null)
        private set
    var currentSessionTitle by mutableStateOf("")
        private set
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var messagesLoading by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var chatHasMore by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    var sending by mutableStateOf(false)
        private set
    var draft by mutableStateOf("")
        private set

    val hasConnection: Boolean get() = api != null
    val webBaseUrl: String get() = loginUrl?.let { parseLoginUrl(it)?.baseUrl }.orEmpty()

    fun webCookies(): List<String> = api?.cookieStrings().orEmpty()

    fun openWeb() {
        if (api != null) screen = DshScreen.WEB
    }

    fun closeWeb() {
        screen = DshScreen.SESSIONS
        refreshSessions(silent = true)
    }

    init {
        loginUrl?.let { connect(it) }
    }

    /** Save a login link and connect asynchronously. Returns a validation message, if any. */
    fun connect(raw: String): String? {
        val target = parseLoginUrl(raw)
            ?: return "请输入有效的 DSH 登录链接，例如 https://…/?token=…"
        loginUrl = target.original
        prefs.edit().putString(KEY_LOGIN_URL, target.original).apply()
        connectJob?.cancel()
        pollJob?.cancel()
        connecting = true
        connectError = null
        screen = DshScreen.CONNECT
        connectJob = viewModelScope.launch {
            try {
                val candidate = DshApi(target.baseUrl, http)
                candidate.login(target.original)
                val list = candidate.listSessions()
                api = candidate
                sessions = list
                sessionsError = null
                connecting = false
                // DSH's own responsive UI renders every plugin-owned page and slot,
                // so this is the default after login. The native list is the lite mode.
                screen = DshScreen.WEB
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                connecting = false
                connectError = friendly(e)
                screen = DshScreen.CONNECT
            }
        }
        return null
    }

    fun openConnect() {
        connectError = null
        screen = DshScreen.CONNECT
    }

    fun backToSessions() {
        chatEpoch += 1
        pollJob?.cancel()
        pollJob = null
        currentSessionId = null
        screen = DshScreen.SESSIONS
        refreshSessions(silent = true)
    }

    fun refreshSessions(silent: Boolean = false) {
        val a = api ?: return
        if (sessionsLoading) return
        sessionsLoading = true
        if (!silent) sessionsError = null
        viewModelScope.launch {
            try {
                sessions = a.listSessions()
                sessionsError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sessionsError = friendly(e)
            } finally {
                sessionsLoading = false
            }
        }
    }

    fun createSession(cwd: String) {
        val a = api ?: return
        if (creating) return
        creating = true
        createError = null
        viewModelScope.launch {
            try {
                val id = a.createSession(cwd)
                val list = a.listSessions()
                sessions = list
                sessionsError = null
                creating = false
                val info = list.firstOrNull { it.id == id }
                    ?: SessionInfo(id, "新会话", System.currentTimeMillis(), false, cwd)
                openSession(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                creating = false
                createError = friendly(e)
            }
        }
    }

    fun openSession(session: SessionInfo) {
        chatEpoch += 1
        val epoch = chatEpoch
        pollJob?.cancel()
        currentSessionId = session.id
        currentSessionTitle = session.title
        messages = emptyList()
        chatError = null
        chatHasMore = false
        messagesLoading = true
        running = session.running
        sending = false
        draft = ""
        screen = DshScreen.CHAT
        viewModelScope.launch {
            try {
                val page = api?.loadPage(session.id, 60) ?: return@launch
                if (epoch != chatEpoch || currentSessionId != session.id) return@launch
                messages = page.messages
                chatHasMore = page.hasMore
                chatError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch == chatEpoch && currentSessionId == session.id) chatError = friendly(e)
            } finally {
                if (epoch == chatEpoch && currentSessionId == session.id) messagesLoading = false
            }
        }
        startPolling(session.id, epoch)
    }

    fun refreshChat() {
        val id = currentSessionId ?: return
        val a = api ?: return
        val epoch = chatEpoch
        if (messagesLoading) return
        messagesLoading = true
        chatError = null
        viewModelScope.launch {
            try {
                val page = a.loadPage(id, 60)
                if (epoch != chatEpoch || currentSessionId != id) return@launch
                messages = page.messages
                chatHasMore = page.hasMore
                chatError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch == chatEpoch && currentSessionId == id) chatError = friendly(e)
            } finally {
                if (epoch == chatEpoch && currentSessionId == id) messagesLoading = false
            }
        }
    }

    private fun startPolling(id: String, epoch: Int) {
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(2500)
                if (currentSessionId != id || epoch != chatEpoch) break
                val a = api ?: break
                try {
                    val list = a.listSessions()
                    val page = a.loadPage(id, 60)
                    if (currentSessionId != id || epoch != chatEpoch) break
                    running = list.firstOrNull { it.id == id }?.running ?: false
                    if (page.messages != messages) messages = page.messages
                    chatHasMore = page.hasMore
                    chatError = null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the last loaded messages; the explicit refresh button surfaces errors.
                }
            }
        }
    }

    fun updateDraft(value: String) {
        draft = value
    }

    fun sendMessage() {
        val id = currentSessionId ?: return
        val epoch = chatEpoch
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        sending = true
        chatError = null
        viewModelScope.launch {
            try {
                val a = api ?: throw Exception("尚未连接")
                a.prompt(id, text)
                if (epoch != chatEpoch || currentSessionId != id) return@launch
                draft = ""
                val page = a.loadPage(id, 60)
                if (epoch != chatEpoch || currentSessionId != id) return@launch
                messages = page.messages
                chatHasMore = page.hasMore
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch == chatEpoch && currentSessionId == id) chatError = friendly(e)
            } finally {
                sending = false
            }
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is ApiException -> e.message ?: "请求失败"
        is java.net.UnknownHostException -> "找不到服务器。请确认手机已连接 Tailscale。"
        is java.net.ConnectException -> "连不上电脑上的 DSH。请确认电脑开着、DSH 在运行。"
        is java.net.SocketTimeoutException -> "连接超时，请稍后重试。"
        is javax.net.ssl.SSLException -> "安全连接失败：${e.message ?: "TLS 错误"}"
        else -> e.message ?: "连接失败"
    }

    companion object {
        private const val PREFS_NAME = "dsh_mobile_settings"
        private const val KEY_LOGIN_URL = "login_url"

        /** Accepts a complete DSH login link, or a bare host with https implied. */
        fun parseLoginUrl(raw: String): LoginTarget? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val uri = try {
                Uri.parse(withScheme)
            } catch (_: Exception) {
                return null
            }
            val scheme = uri.scheme?.lowercase()
            val host = uri.host
            if ((scheme != "https" && scheme != "http") || host.isNullOrBlank()) return null
            if (scheme == "http" && host !in setOf("127.0.0.1", "localhost", "10.0.2.2")) {
                return null
            }
            val base = uri.buildUpon().clearQuery().fragment(null).build().toString()
                .let { if (it.endsWith("/")) it else "$it/" }
            val token = uri.getQueryParameter("token")?.takeIf { it.isNotBlank() }
            return LoginTarget(
                original = withScheme,
                baseUrl = base,
                token = token,
            )
        }
    }
}
