package com.wadii.data.comms

import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.w3c.dom.MessageEvent
import org.w3c.dom.WebSocket
import kotlin.js.Date
import kotlin.math.min
import kotlin.random.Random

/** Connection state of the realtime channel, for a status dot and for deciding REST vs STOMP. */
enum class StompState { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING }

/**
 * A minimal STOMP 1.2 client over a plain browser WebSocket (backend `/ws-native`, API_REFERENCE §18).
 *
 * - Authenticates with `?token=` on the handshake (via [urlProvider]) and the `Authorization` CONNECT header.
 * - Subscriptions are registered once by destination and (re)sent after every CONNECTED, so a reconnect never
 *   duplicates them.
 * - Reconnects with exponential backoff (1 s .. 30 s, jittered) until [disconnect] is called.
 * - Heart-beats: offers 10 s / 10 s; sends EOLs at the negotiated rate (or every 25 s as a keep-alive when the
 *   broker declines, which the Spring simple broker does) and drops the socket if the server goes silent for
 *   three negotiated periods.
 */
class StompClient(
    private val urlProvider: () -> String?,
    private val tokenProvider: () -> String?
) {
    private class Sub(val id: String, val destination: String, var handler: (String) -> Unit)

    private val _state = MutableStateFlow(StompState.DISCONNECTED)
    val state: StateFlow<StompState> = _state.asStateFlow()

    /** Called with the `message` header of an ERROR frame. */
    var onError: ((String) -> Unit)? = null

    private val subs = LinkedHashMap<String, Sub>()
    private var subCounter = 0
    private var socket: WebSocket? = null
    private var buffer = StringBuilder()
    private var wanted = false
    private var attempt = 0
    private var reconnectTimer: Int? = null
    private var heartbeatTimer: Int? = null
    private var watchdogTimer: Int? = null
    private var lastReceived = 0.0

    val isConnected: Boolean get() = _state.value == StompState.CONNECTED

    fun connect() {
        wanted = true
        if (socket != null) return
        open()
    }

    /** Stops for good (sign-out): no reconnect until [connect] is called again. Subscriptions are kept registered. */
    fun disconnect() {
        wanted = false
        clearTimers()
        reconnectTimer?.let { window.clearTimeout(it) }
        reconnectTimer = null
        socket?.let { ws ->
            if (isConnected) runCatching { ws.send(frame("DISCONNECT", emptyList(), "")) }
            detach(ws)
            runCatching { ws.close(1000, "bye") }
        }
        socket = null
        attempt = 0
        _state.value = StompState.DISCONNECTED
    }

    /** Registers [handler] for [destination]. Calling again for the same destination only replaces the handler. */
    fun subscribe(destination: String, handler: (String) -> Unit) {
        subs[destination]?.let { it.handler = handler; return }
        val sub = Sub("sub-${subCounter++}", destination, handler)
        subs[destination] = sub
        if (isConnected) sendSubscribe(sub)
    }

    /** SEND [body] (JSON) to an `/app/...` destination. Returns false when not connected (caller falls back to REST). */
    fun send(destination: String, body: String): Boolean {
        val ws = socket ?: return false
        if (!isConnected) return false
        return runCatching {
            ws.send(frame("SEND", listOf("destination" to destination, "content-type" to "application/json"), body))
        }.isSuccess
    }

    // ── internals ──────────────────────────────────────────────────────────────────────────────────

    private fun open() {
        val url = urlProvider()
        if (url == null) { _state.value = StompState.DISCONNECTED; return }
        _state.value = if (attempt == 0) StompState.CONNECTING else StompState.RECONNECTING
        buffer = StringBuilder()
        val ws = try { WebSocket(url) } catch (e: Throwable) { scheduleReconnect(); return }
        socket = ws
        ws.onopen = {
            val headers = mutableListOf("accept-version" to "1.2", "host" to window.location.hostname, "heart-beat" to "10000,10000")
            tokenProvider()?.let { headers += "Authorization" to "Bearer $it" }
            ws.send(frame("CONNECT", headers, "", escape = false))
            Unit
        }
        ws.onmessage = { e: MessageEvent -> if (socket === ws) onData(ws, e.data); Unit }
        ws.onerror = { Unit }
        ws.onclose = { onClosed(ws); Unit }
    }

    private fun onClosed(ws: WebSocket) {
        if (socket !== ws) return
        socket = null
        clearTimers()
        if (wanted) scheduleReconnect() else _state.value = StompState.DISCONNECTED
    }

    private fun scheduleReconnect() {
        socket = null
        if (!wanted) { _state.value = StompState.DISCONNECTED; return }
        _state.value = StompState.RECONNECTING
        val base = min(30_000.0, 1000.0 * (1 shl min(attempt, 5)))
        val delay = (base * (0.75 + Random.nextDouble() * 0.5)).toInt()
        attempt++
        reconnectTimer?.let { window.clearTimeout(it) }
        reconnectTimer = window.setTimeout({ reconnectTimer = null; if (wanted && socket == null) open() }, delay)
    }

    private fun detach(ws: WebSocket) {
        ws.onopen = null; ws.onmessage = null; ws.onerror = null; ws.onclose = null
    }

    private fun onData(ws: WebSocket, data: Any?) {
        lastReceived = Date.now()
        val text = when (data) {
            is String -> data
            null -> return
            else -> runCatching { js("new TextDecoder('utf-8')").decode(data) as String }.getOrNull() ?: return
        }
        buffer.append(text)
        while (true) {
            val s = buffer.toString()
            val end = s.indexOf('\u0000')
            if (end < 0) {
                // Only heart-beat EOLs pending: drop them.
                if (s.isBlank()) buffer = StringBuilder()
                break
            }
            val raw = s.substring(0, end).trimStart('\r', '\n')
            buffer = StringBuilder(s.substring(end + 1))
            if (raw.isNotEmpty()) handleFrame(ws, raw)
        }
    }

    private fun handleFrame(ws: WebSocket, raw: String) {
        val headerEnd = raw.indexOf("\n\n").let { if (it < 0) raw.indexOf("\r\n\r\n") else it }
        val head = if (headerEnd < 0) raw else raw.substring(0, headerEnd)
        val body = if (headerEnd < 0) "" else raw.substring(headerEnd).trimStart('\r', '\n')
        val lines = head.split('\n').map { it.trimEnd('\r') }
        val command = lines.firstOrNull().orEmpty()
        val headers = HashMap<String, String>()
        lines.drop(1).forEach { line ->
            val i = line.indexOf(':')
            // STOMP 1.2: the first occurrence of a repeated header wins.
            if (i > 0) { val k = unescape(line.substring(0, i)); if (k !in headers) headers[k] = unescape(line.substring(i + 1)) }
        }
        when (command) {
            "CONNECTED" -> {
                attempt = 0
                _state.value = StompState.CONNECTED
                startHeartbeat(ws, headers["heart-beat"])
                subs.values.forEach { sendSubscribe(it) }
            }
            "MESSAGE" -> {
                val subId = headers["subscription"]
                val sub = subs.values.firstOrNull { it.id == subId } ?: subs[headers["destination"].orEmpty()]
                sub?.let { s -> runCatching { s.handler(body) }.onFailure { console.error("WaDii STOMP handler failed", it) } }
            }
            "ERROR" -> {
                val message = headers["message"] ?: body.ifBlank { "Realtime connection error" }
                console.warn("WaDii STOMP error: $message")
                onError?.invoke(message)
                // The server closes after ERROR; reconnect follows from onclose (if still wanted and signed in).
                if (tokenProvider() == null) wanted = false
            }
            else -> {}
        }
    }

    private fun startHeartbeat(ws: WebSocket, serverHeartbeat: String?) {
        clearTimers()
        val parts = serverHeartbeat?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
        val sx = parts.getOrNull(0) ?: 0 // server can send every sx ms
        val sy = parts.getOrNull(1) ?: 0 // server wants to receive every sy ms
        val outgoing = if (sy > 0) maxOf(10_000, sy) else 25_000
        heartbeatTimer = window.setInterval({ if (socket === ws) runCatching { ws.send("\n") } }, outgoing)
        if (sx > 0) {
            val incoming = maxOf(10_000, sx)
            lastReceived = Date.now()
            watchdogTimer = window.setInterval({
                if (socket === ws && Date.now() - lastReceived > incoming * 3) runCatching { ws.close(4000, "heartbeat timeout") }
            }, incoming)
        }
    }

    private fun clearTimers() {
        heartbeatTimer?.let { window.clearInterval(it) }
        watchdogTimer?.let { window.clearInterval(it) }
        heartbeatTimer = null; watchdogTimer = null
    }

    private fun sendSubscribe(sub: Sub) {
        socket?.let { ws ->
            runCatching { ws.send(frame("SUBSCRIBE", listOf("id" to sub.id, "destination" to sub.destination, "ack" to "auto"), "")) }
        }
    }

    private fun frame(command: String, headers: List<Pair<String, String>>, body: String, escape: Boolean = true): String = buildString {
        append(command).append('\n')
        headers.forEach { (k, v) ->
            append(if (escape) escapeHeader(k) else k).append(':').append(if (escape) escapeHeader(v) else v).append('\n')
        }
        append('\n').append(body).append('\u0000')
    }

    private fun escapeHeader(s: String) = s.replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n").replace(":", "\\c")

    private fun unescape(s: String): String {
        if (!s.contains('\\')) return s
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 'n' -> out.append('\n'); 'r' -> out.append('\r'); 'c' -> out.append(':'); '\\' -> out.append('\\'); else -> out.append(s[i + 1]) }
                i += 2
            } else { out.append(c); i++ }
        }
        return out.toString()
    }
}
