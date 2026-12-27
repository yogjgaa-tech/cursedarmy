package com.cursedarmy.vnc

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import fi.iki.elonen.NanoWSD.WebSocket
import fi.iki.elonen.NanoWSD.WebSocketFrame
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.NoSuchAlgorithmException

/**
 * One loopback listener serves noVNC HTTP assets and the /websockify WebSocket endpoint.
 * The WebSocket carries binary RFB frames to the selected TigerVNC TCP port.
 */
class NoVncServer(
    private val context: Context,
    private val vncTcpPort: Int,
    port: Int = 6080
) : NanoWSD("127.0.0.1", port) {

    private val mime = mapOf(
        "html" to "text/html; charset=utf-8",
        "js" to "application/javascript",
        "mjs" to "application/javascript",
        "css" to "text/css",
        "png" to "image/png",
        "svg" to "image/svg+xml",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "json" to "application/json",
        "ico" to "image/x-icon",
        "wasm" to "application/wasm"
    )

    override fun openWebSocket(handshake: NanoHTTPD.IHTTPSession): WebSocket =
        RfbWebSocket(handshake)

    /**
     * NanoWSD 2.3.1 delegates ordinary HTTP requests to the subclass. We also
     * perform the standard RFC6455 handshake here so both protocols share port 6080.
     */
    override fun serve(session: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        val headers = session.headers
        if (isWebsocketRequested(session)) {
            if (!NanoWSD.HEADER_WEBSOCKET_VERSION_VALUE.equals(
                    headers[NanoWSD.HEADER_WEBSOCKET_VERSION], ignoreCase = true
                )
            ) {
                return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.BAD_REQUEST, NanoHTTPD.MIME_PLAINTEXT,
                    "Invalid WebSocket version"
                )
            }
            val key = headers[NanoWSD.HEADER_WEBSOCKET_KEY]
                ?: return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.BAD_REQUEST, NanoHTTPD.MIME_PLAINTEXT,
                    "Missing WebSocket key"
                )
            val ws = openWebSocket(session)
            try {
                ws.handshakeResponse.addHeader(
                    NanoWSD.HEADER_WEBSOCKET_ACCEPT, NanoWSD.makeAcceptKey(key)
                )
            } catch (_: NoSuchAlgorithmException) {
                return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.INTERNAL_ERROR, NanoHTTPD.MIME_PLAINTEXT,
                    "SHA-1 unavailable"
                )
            }
            headers[NanoWSD.HEADER_WEBSOCKET_PROTOCOL]?.let {
                ws.handshakeResponse.addHeader(NanoWSD.HEADER_WEBSOCKET_PROTOCOL, it.split(",")[0].trim())
            }
            return ws.handshakeResponse
        }

        val requested = session.uri.removePrefix("/").ifBlank { "vnc.html" }
        val path = requested.substringBefore('?')
        if (path.contains("..") || path.startsWith("/") || path.contains('\\')) {
            return NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.FORBIDDEN, "text/plain", "Forbidden"
            )
        }
        return try {
            val bytes = context.assets.open("novnc/$path").use { it.readBytes() }
            val extension = path.substringAfterLast('.', "").lowercase()
            NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.OK,
                mime[extension] ?: "application/octet-stream",
                bytes.inputStream(),
                bytes.size.toLong()
            ).apply { addHeader("Cache-Control", "no-store") }
        } catch (_: IOException) {
            NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.NOT_FOUND, "text/plain",
                "noVNC asset not found: $path"
            )
        }
    }

    private inner class RfbWebSocket(handshake: NanoHTTPD.IHTTPSession) : WebSocket(handshake) {
        @Volatile private var tcp: Socket? = null
        @Volatile private var closed = false

        override fun onOpen() {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress("127.0.0.1", vncTcpPort), 5_000)
                tcp = socket
                Thread({
                    val buffer = ByteArray(64 * 1024)
                    try {
                        val input = socket.getInputStream()
                        while (!closed) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            send(buffer.copyOf(count))
                        }
                    } catch (_: Exception) {
                    } finally {
                        closeTcp()
                    }
                }, "cursedarmy-rfb-to-websocket").apply { isDaemon = true; start() }
            } catch (e: Exception) {
                onException(IOException("Cannot connect to VNC TCP port $vncTcpPort", e))
                closeTcp()
            }
        }

        override fun onMessage(message: WebSocketFrame) {
            try {
                tcp?.getOutputStream()?.apply {
                    write(message.binaryPayload)
                    flush()
                }
            } catch (e: Exception) {
                onException(IOException("RFB TCP write failed", e))
                closeTcp()
            }
        }

        override fun onPong(pong: WebSocketFrame) = Unit

        override fun onException(exception: IOException) {
            android.util.Log.e("CursedArmy", "WebSocket/RFB bridge error", exception)
        }

        override fun onClose(
            code: WebSocketFrame.CloseCode?,
            reason: String?,
            initiatedByRemote: Boolean
        ) {
            closeTcp()
        }

        private fun closeTcp() {
            closed = true
            try { tcp?.close() } catch (_: Exception) {}
            tcp = null
        }
    }
}
