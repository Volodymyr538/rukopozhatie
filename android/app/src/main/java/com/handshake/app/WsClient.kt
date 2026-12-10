package com.handshake.app

import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject

/** Thin OkHttp WebSocket wrapper with JSON events and optional binary audio. */
class WsClient(private val onEvent: (JSONObject) -> Unit) {
    private var socket: WebSocket? = null
    var onAudio: ((ByteArray) -> Unit)? = null

    private val listener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { JSONObject(text) }.onSuccess { onEvent(it) }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            onAudio?.invoke(bytes.toByteArray())
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            /* Callers rely on REST fallbacks, so a dropped socket is not fatal. */
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            socket = null
        }
    }

    fun connect() {
        if (socket != null) return
        val request = Request.Builder().url(Api.wsUrl()).build()
        socket = Api.client.newWebSocket(request, listener)
    }

    fun send(event: JSONObject) {
        socket?.send(event.toString())
    }

    fun sendBinary(data: ByteArray) {
        socket?.send(ByteString.of(*data))
    }

    fun close() {
        runCatching { socket?.close(1000, "bye") }
        socket = null
    }
}
