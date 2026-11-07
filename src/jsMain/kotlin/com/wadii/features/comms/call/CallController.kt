package com.wadii.features.comms.call

import com.wadii.core.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.core.session.Session
import com.wadii.data.comms.rtc.LiveKitCall
import com.wadii.domain.comms.Call
import com.wadii.domain.comms.CallSession
import com.wadii.domain.comms.CallSignal
import com.wadii.domain.comms.CallSignalKind
import com.wadii.domain.comms.CallStatus
import com.wadii.domain.comms.CallType
import com.wadii.domain.comms.CallsRepository
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.RtcToken
import com.wadii.domain.comms.RtcVendor
import com.wadii.features.comms.Comms
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import kotlin.js.Date

enum class CallPhase { IDLE, INCOMING, OUTGOING, CONNECTING, ACTIVE }

data class CallUi(
    val phase: CallPhase = CallPhase.IDLE,
    val call: Call? = null,
    val video: Boolean = false,
    val muted: Boolean = false,
    val cameraOn: Boolean = false,
    val remoteJoined: Boolean = false,
    val remoteVideo: Boolean = false,
    /** Local clock when both sides were in; display-only duration. */
    val connectedAt: Double? = null,
    val busy: Boolean = false,
    val minimized: Boolean = false,
    /** `Order #12` once known (looked up from the conversation list). */
    val orderLabel: String? = null
) {
    val isOutgoing: Boolean get() = call != null && call.callerId == Session.user?.id
}

/**
 * The one call of this tab (§17 calls + §18 `/user/queue/calls`). Uses LiveKit on the web; tokens always come from
 * the server (`start` / `accept` / `token`). Signalling: the callee gets CALL_INVITE, the caller CALL_ACCEPT /
 * CALL_REJECT, the other side CALL_END.
 */
object CallController {
    private const val RING_TIMEOUT_MS = 45_000L
    private val vendor = RtcVendor.LIVEKIT

    var ui by mutableStateOf(CallUi())
        private set

    private val scope = MainScope()
    private var rtc: LiveKitCall? = null
    private var ringJob: Job? = null

    private val calls: CallsRepository get() = KoinPlatform.getKoin().get()
    private val chat: ChatRepository get() = KoinPlatform.getKoin().get()

    val inCall: Boolean get() = ui.phase != CallPhase.IDLE

    // ── user actions ───────────────────────────────────────────────────────────────────────────────

    fun startCall(conversationId: Long, type: CallType) {
        if (inCall) { AppState.toast(tr("Finish the current call first."), isError = true); return }
        ui = CallUi(phase = CallPhase.OUTGOING, video = type == CallType.VIDEO, cameraOn = type == CallType.VIDEO, busy = true,
            orderLabel = orderLabelOf(conversationId))
        scope.launch {
            when (val r = calls.start(conversationId, type, vendor)) {
                is RequestState.Success -> {
                    ui = ui.copy(call = r.data.call, busy = false)
                    ringJob = scope.launch {
                        delay(RING_TIMEOUT_MS)
                        if (ui.phase == CallPhase.OUTGOING && ui.call?.id == r.data.call.id) hangUp(tr("No answer"))
                    }
                    join(r.data)
                }
                is RequestState.Error -> { teardown(); AppState.toast(r.message, isError = true) }
                else -> {}
            }
        }
    }

    fun accept() {
        val call = ui.call ?: return
        if (ui.phase != CallPhase.INCOMING || ui.busy) return
        ui = ui.copy(phase = CallPhase.CONNECTING, busy = true, cameraOn = call.isVideo)
        scope.launch {
            when (val r = calls.accept(call.id, vendor)) {
                is RequestState.Success -> {
                    ui = ui.copy(call = r.data.call, busy = false)
                    if (join(r.data)) ui = ui.copy(phase = CallPhase.ACTIVE, connectedAt = Date.now())
                }
                is RequestState.Error -> { teardown(); AppState.toast(r.message, isError = true) }
                else -> {}
            }
        }
    }

    fun reject() {
        val call = ui.call ?: return
        teardown()
        scope.launch { calls.reject(call.id) }
    }

    fun hangUp(reason: String? = null) {
        val call = ui.call
        teardown()
        if (call != null) scope.launch { calls.end(call.id) }
        reason?.let { AppState.toast(it) }
    }

    fun toggleMute() {
        val muted = !ui.muted
        ui = ui.copy(muted = muted)
        scope.launch { runCatching { rtc?.setMic(!muted) } }
    }

    fun toggleCamera() {
        val on = !ui.cameraOn
        ui = ui.copy(cameraOn = on)
        scope.launch {
            runCatching { rtc?.setCamera(on) }.onFailure {
                ui = ui.copy(cameraOn = false)
                AppState.toast(tr("Can't use the camera. Check the browser permission."), isError = true)
            }
        }
    }

    fun setMinimized(min: Boolean) { ui = ui.copy(minimized = min) }

    private var remoteEl: org.w3c.dom.HTMLElement? = null
    private var localEl: org.w3c.dom.HTMLElement? = null
    fun mountRemote(el: org.w3c.dom.HTMLElement?) { remoteEl = el; rtc?.mountRemote(el) }
    fun mountLocal(el: org.w3c.dom.HTMLElement?) { localEl = el; rtc?.mountLocal(el) }
    fun releaseRemote(el: org.w3c.dom.HTMLElement) { if (remoteEl === el) remoteEl = null; rtc?.releaseRemote(el) }
    fun releaseLocal(el: org.w3c.dom.HTMLElement) { if (localEl === el) localEl = null; rtc?.releaseLocal(el) }

    // ── signalling ─────────────────────────────────────────────────────────────────────────────────

    fun onSignal(signal: CallSignal) {
        val me = Session.user?.id ?: return
        val call = signal.call
        when (signal.kind) {
            CallSignalKind.CALL_INVITE -> {
                if (call.calleeId != me || call.status != CallStatus.RINGING) return
                // Busy: leave it ringing on the caller's side; they hang up or it times out.
                if (inCall) return
                ui = CallUi(phase = CallPhase.INCOMING, call = call, video = call.isVideo, orderLabel = orderLabelOf(call.conversationId))
                if (ui.orderLabel == null) lookUpOrder(call.conversationId)
            }
            CallSignalKind.CALL_ACCEPT -> if (ui.call?.id == call.id) {
                ringJob?.cancel()
                ui = ui.copy(call = call, phase = CallPhase.ACTIVE, connectedAt = ui.connectedAt ?: Date.now())
            }
            CallSignalKind.CALL_REJECT -> if (ui.call?.id == call.id) { teardown(); AppState.toast(tr("Call declined")) }
            CallSignalKind.CALL_END -> if (ui.call?.id == call.id) {
                val wasIncoming = ui.phase == CallPhase.INCOMING
                teardown()
                AppState.toast(if (wasIncoming || call.status == CallStatus.MISSED) tr("Missed call") else tr("Call ended"))
            }
            CallSignalKind.UNKNOWN -> {}
        }
    }

    /** Sign-out / stop: leave the room and (optionally) tell the server. */
    fun reset(hangUp: Boolean) {
        val call = ui.call
        val phase = ui.phase
        teardown()
        if (hangUp && call != null) scope.launch {
            if (phase == CallPhase.INCOMING) calls.reject(call.id) else calls.end(call.id)
        }
    }

    // ── internals ──────────────────────────────────────────────────────────────────────────────────

    /** Joins the LiveKit room. Retries once with a fresh token. Returns false (and ends the call) on failure. */
    private suspend fun join(session: CallSession): Boolean {
        val callId = session.call.id
        var token: RtcToken? = session.token
        repeat(2) { attempt ->
            if (ui.call?.id != callId) return false
            val t = token
            val url = t?.url
            if (t != null && !url.isNullOrBlank()) {
                // A join that fails also fires "disconnected". Only a call that had connected may end that way, so a
                // failed join reaches the retry below instead of hanging up early.
                var joined = false
                val client = LiveKitCall(
                    onRemoteJoined = { if (ui.call?.id == callId) ui = ui.copy(remoteJoined = true) },
                    onRemoteLeft = { if (ui.call?.id == callId && ui.phase == CallPhase.ACTIVE) hangUp(tr("Call ended")) },
                    onDisconnected = { if (joined && ui.call?.id == callId) hangUp(tr("Call disconnected")) },
                    onRemoteVideo = { has -> if (ui.call?.id == callId) ui = ui.copy(remoteVideo = has) }
                )
                rtc = client
                client.mountRemote(remoteEl)
                client.mountLocal(localEl)
                val ok = runCatching { client.join(url, t.token, audio = true, video = session.call.isVideo) }
                if (ok.isSuccess) {
                    joined = true
                    if (ui.call?.id != callId) { client.leave(); return false }
                    return true
                }
                console.warn("WaDii call: join failed", ok.exceptionOrNull())
                runCatching { client.leave() }
                if (rtc === client) rtc = null
            }
            if (attempt == 0) token = (calls.token(callId, vendor) as? RequestState.Success)?.data
        }
        if (ui.call?.id == callId) {
            hangUp()
            AppState.toast(tr("Couldn't connect the call. Check your microphone permission and try again."), isError = true)
        }
        return false
    }

    private fun teardown() {
        ringJob?.cancel()
        ringJob = null
        val client = rtc
        rtc = null
        if (client != null) scope.launch { runCatching { client.leave() } }
        ui = CallUi()
    }

    private fun orderLabelOf(conversationId: Long): String? = Comms.conversationCache[conversationId]?.let { tr("Order #{0}", it.orderId) }

    private fun lookUpOrder(conversationId: Long) {
        scope.launch {
            val page = (chat.conversations(0, 50) as? RequestState.Success)?.data ?: return@launch
            page.items.forEach { Comms.remember(it) }
            val label = orderLabelOf(conversationId) ?: return@launch
            if (ui.call?.conversationId == conversationId) ui = ui.copy(orderLabel = label)
        }
    }
}
