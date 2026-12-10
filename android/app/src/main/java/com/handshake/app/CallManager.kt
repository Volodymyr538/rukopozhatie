package com.handshake.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

sealed class CallState {
    data object Idle : CallState()
    data class Outgoing(val callId: String, val peerName: String) : CallState()
    data class Incoming(val callId: String, val peerName: String, val friendshipId: String) : CallState()
    data class Active(val callId: String, val peerName: String, val startedAt: Long) : CallState()
}

/**
 * Voice calls: WebSocket signalling + raw 8 kHz mono PCM relayed by the server.
 * If the microphone is unavailable the call still connects (silent mode).
 */
object CallManager {
    var state by mutableStateOf<CallState>(CallState.Idle)
        private set

    var muted by mutableStateOf(false)
        private set

    private var ws: WsClient? = null
    private var audio: CallAudio? = null
    private var appContext: Context? = null
    private var pendingPeer = "Друг"

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun connect() {
        if (ws != null) return
        val client = WsClient(::onEvent)
        client.onAudio = { bytes -> audio?.play(bytes) }
        ws = client
        client.connect()
    }

    fun disconnect() {
        ws?.close()
        ws = null
        stopAudio()
        state = CallState.Idle
    }

    fun startCall(friendshipId: String, peerName: String) {
        connect()
        pendingPeer = peerName
        ws?.send(JSONObject().put("op", "call_invite").put("friendshipId", friendshipId))
    }

    fun accept(callId: String) {
        connect()
        ws?.send(JSONObject().put("op", "call_accept").put("callId", callId))
    }

    fun decline(callId: String) {
        ws?.send(JSONObject().put("op", "call_decline").put("callId", callId))
        state = CallState.Idle
    }

    fun hangup() {
        val callId = when (val s = state) {
            is CallState.Active -> s.callId
            is CallState.Outgoing -> s.callId
            is CallState.Incoming -> s.callId
            else -> null
        }
        callId?.let { ws?.send(JSONObject().put("op", "call_end").put("callId", it)) }
        stopAudio()
        state = CallState.Idle
    }

    fun toggleMute() {
        muted = !muted
        audio?.muted = muted
    }

    private fun startAudio() {
        if (audio != null) return
        val context = appContext ?: return
        audio = CallAudio(context) { frame -> ws?.sendBinary(frame) }.also {
            it.muted = muted
            it.start()
        }
    }

    private fun stopAudio() {
        audio?.stop()
        audio = null
    }

    private fun onEvent(event: JSONObject) {
        when (event.optString("op")) {
            "call_ringing" -> {
                val callId = event.optString("callId")
                if (callId.isNotEmpty()) state = CallState.Outgoing(callId, pendingPeer)
            }

            "call_invite" -> {
                val from = event.optJSONObject("from")
                state = CallState.Incoming(
                    event.optString("callId"),
                    from?.optString("displayName") ?: "Друг",
                    event.optString("friendshipId"),
                )
            }

            "call_accepted" -> {
                val callId = event.optString("callId")
                val peer = when (val s = state) {
                    is CallState.Outgoing -> s.peerName
                    is CallState.Incoming -> s.peerName
                    else -> pendingPeer
                }
                state = CallState.Active(callId, peer, System.currentTimeMillis())
                startAudio()
            }

            "call_declined", "call_ended" -> {
                stopAudio()
                state = CallState.Idle
            }
        }
    }
}

/** Raw PCM capture + playback. Wrapped in try/catch: a broken mic must not kill the call. */
@SuppressLint("MissingPermission")
class CallAudio(private val context: Context, private val onFrame: (ByteArray) -> Unit) {
    @Volatile
    var muted: Boolean = false

    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    fun start() {
        if (running) return
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                8000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer <= 0) return

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                8000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 4,
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return
            }

            val player = AudioTrack(
                AudioManager.STREAM_VOICE_CALL,
                8000,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 4,
                AudioTrack.MODE_STREAM,
            )

            recorder.startRecording()
            player.play()
            record = recorder
            track = player
            running = true

            thread = Thread {
                val buffer = ByteArray(640)
                while (running) {
                    val read = try {
                        recorder.read(buffer, 0, buffer.size)
                    } catch (e: Exception) {
                        -1
                    }
                    if (read < 0) break
                    if (read > 0 && !muted) onFrame(buffer.copyOf(read))
                }
            }.also {
                it.isDaemon = true
                it.start()
            }
        } catch (e: Exception) {
            stop()
        }
    }

    fun play(bytes: ByteArray) {
        try {
            track?.write(bytes, 0, bytes.size)
        } catch (e: Exception) {
            /* ignore a bad audio chunk */
        }
    }

    fun stop() {
        running = false
        runCatching { record?.stop() }
        runCatching { record?.release() }
        runCatching { track?.stop() }
        runCatching { track?.release() }
        record = null
        track = null
        thread = null
    }
}
