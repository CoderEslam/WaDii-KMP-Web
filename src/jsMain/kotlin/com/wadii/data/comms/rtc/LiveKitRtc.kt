package com.wadii.data.comms.rtc

import kotlinx.browser.document
import kotlinx.coroutines.await
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLMediaElement
import kotlin.js.Promise

/** The parts of the `livekit-client` npm package (2.x) this app uses. */
@JsModule("livekit-client")
@JsNonModule
external object LiveKit {
    class Room(options: dynamic = definedExternally) {
        fun connect(url: String, token: String, options: dynamic = definedExternally): Promise<Unit>
        fun disconnect(stopTracks: Boolean = definedExternally): Promise<Unit>
        val localParticipant: dynamic
        fun on(event: String, callback: (dynamic, dynamic, dynamic) -> Unit): Room
    }
}

/**
 * One LiveKit room for one call. Remote audio plays from hidden elements; remote / local video is attached to the
 * containers the UI hands over with [mountRemote] / [mountLocal] (re-attached when the UI re-mounts).
 */
class LiveKitCall(
    private val onRemoteJoined: () -> Unit,
    private val onRemoteLeft: () -> Unit,
    private val onDisconnected: () -> Unit,
    private val onRemoteVideo: (Boolean) -> Unit
) {
    private var room: LiveKit.Room? = null
    private var localVideoTrack: dynamic = null
    private val remoteVideo = mutableListOf<HTMLMediaElement>()
    private val remoteAudio = mutableListOf<HTMLMediaElement>()
    private var remoteBox: HTMLElement? = null
    private var localBox: HTMLElement? = null
    private var leaving = false

    suspend fun join(url: String, token: String, audio: Boolean = true, video: Boolean) {
        if (room != null) return
        val options: dynamic = js("({})")
        options.adaptiveStream = true
        options.dynacast = true
        val r = LiveKit.Room(options)
        room = r
        r.on("trackSubscribed") { track, _, _ -> attachRemote(track) }
        r.on("trackUnsubscribed") { track, _, _ -> detachRemote(track) }
        r.on("participantConnected") { _, _, _ -> onRemoteJoined() }
        r.on("participantDisconnected") { _, _, _ -> onRemoteLeft() }
        r.on("disconnected") { _, _, _ -> if (!leaving) onDisconnected() }
        r.connect(url, token).await()
        if (audio) (r.localParticipant.setMicrophoneEnabled(true) as Promise<dynamic>).await()
        if (video) setCamera(true)
        // A participant already in the room (the callee joining after the caller) counts as joined.
        val remotes = r.asDynamic().remoteParticipants
        if (remotes != null && (remotes.size as? Int ?: 0) > 0) onRemoteJoined()
    }

    suspend fun setMic(enabled: Boolean) {
        val r = room ?: return
        (r.localParticipant.setMicrophoneEnabled(enabled) as Promise<dynamic>).await()
    }

    suspend fun setCamera(enabled: Boolean) {
        val r = room ?: return
        val publication = (r.localParticipant.setCameraEnabled(enabled) as Promise<dynamic>).await()
        if (enabled) {
            localVideoTrack = publication?.track
            localBox?.let { attachLocal(it) }
        } else {
            localVideoTrack?.detach()
            localVideoTrack = null
            localBox?.innerHTML = ""
        }
    }

    fun mountRemote(el: HTMLElement?) {
        remoteBox = el
        if (el != null) remoteVideo.forEach { el.appendChild(it) }
    }

    fun mountLocal(el: HTMLElement?) {
        localBox = el
        if (el != null) attachLocal(el)
    }

    fun releaseRemote(el: HTMLElement) { if (remoteBox === el) remoteBox = null }
    fun releaseLocal(el: HTMLElement) { if (localBox === el) localBox = null }

    suspend fun leave() {
        leaving = true
        val r = room
        room = null
        runCatching { r?.disconnect(true)?.await() }
        (remoteVideo + remoteAudio).forEach { it.remove() }
        remoteVideo.clear(); remoteAudio.clear()
        runCatching { localVideoTrack?.detach() }
        localVideoTrack = null
        localBox?.innerHTML = ""
    }

    private fun attachLocal(el: HTMLElement) {
        el.innerHTML = ""
        val t = localVideoTrack ?: return
        val media = t.attach().unsafeCast<HTMLMediaElement>()
        media.muted = true
        styleVideo(media, mirror = true)
        el.appendChild(media)
    }

    private fun attachRemote(track: dynamic) {
        val media = track.attach().unsafeCast<HTMLMediaElement>()
        if (track.kind == "video") {
            styleVideo(media, mirror = false)
            remoteVideo += media
            remoteBox?.appendChild(media)
            onRemoteVideo(true)
        } else {
            media.style.display = "none"
            remoteAudio += media
            document.body?.appendChild(media)
        }
    }

    private fun detachRemote(track: dynamic) {
        val elements = track.detach().unsafeCast<Array<HTMLMediaElement>>()
        elements.forEach { el -> el.remove(); remoteVideo.remove(el); remoteAudio.remove(el) }
        if (track.kind == "video") onRemoteVideo(remoteVideo.isNotEmpty())
    }

    private fun styleVideo(media: HTMLMediaElement, mirror: Boolean) {
        media.setAttribute("playsinline", "true")
        media.style.width = "100%"
        media.style.height = "100%"
        media.style.setProperty("object-fit", "cover")
        if (mirror) media.style.transform = "scaleX(-1)"
    }
}
