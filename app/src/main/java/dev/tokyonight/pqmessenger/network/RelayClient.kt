package dev.tokyonight.pqmessenger.network

import dev.tokyonight.pqmessenger.model.ConnectionStatus
import dev.tokyonight.pqmessenger.model.IdentityBundle
import dev.tokyonight.pqmessenger.model.RelayEnvelope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class RelayClient(
    private val onStatusChange: (ConnectionStatus, String?) -> Unit,
    private val onEnvelopeReceived: (RelayEnvelope) -> Unit
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null

    fun connect(relayUrl: String, identityBundle: IdentityBundle) {
        disconnect()
        onStatusChange(ConnectionStatus.CONNECTING, null)

        val request = try {
            Request.Builder().url(relayUrl.trim()).build()
        } catch (e: Exception) {
            onStatusChange(ConnectionStatus.ERROR, "Invalid relay URL: ${e.message}")
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStatusChange(ConnectionStatus.CONNECTED, null)
                val registerEnvelope = RelayEnvelope(
                    type = "REGISTER",
                    senderId = identityBundle.peerId,
                    payload = json.encodeToString(identityBundle)
                )
                webSocket.send(json.encodeToString(registerEnvelope))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val envelope = json.decodeFromString<RelayEnvelope>(text)
                    onEnvelopeReceived(envelope)
                } catch (_: Exception) {
                    // Ignore malformed frames
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                onStatusChange(ConnectionStatus.DISCONNECTED, reason.ifBlank { null })
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatusChange(ConnectionStatus.ERROR, t.message ?: "Connection failed")
            }
        })
    }

    fun sendEnvelope(envelope: RelayEnvelope): Boolean {
        val ws = webSocket ?: return false
        return ws.send(json.encodeToString(envelope))
    }

    fun disconnect() {
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
    }
}
