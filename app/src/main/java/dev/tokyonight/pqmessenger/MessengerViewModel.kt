package dev.tokyonight.pqmessenger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.tokyonight.pqmessenger.crypto.PostQuantumCrypto
import dev.tokyonight.pqmessenger.model.ChatMessage
import dev.tokyonight.pqmessenger.model.ConnectionStatus
import dev.tokyonight.pqmessenger.model.EncryptedMessagePayload
import dev.tokyonight.pqmessenger.model.HandshakeInitPayload
import dev.tokyonight.pqmessenger.model.IdentityBundle
import dev.tokyonight.pqmessenger.model.LocalIdentity
import dev.tokyonight.pqmessenger.model.PeerState
import dev.tokyonight.pqmessenger.model.RelayEnvelope
import dev.tokyonight.pqmessenger.network.RelayClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

data class UiState(
    val localIdentity: LocalIdentity? = null,
    val relayUrl: String = "ws://10.0.2.2:8765",
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val statusError: String? = null,
    val peers: Map<String, PeerState> = emptyMap(),
    val selectedPeerId: String? = null,
    val messagesByPeer: Map<String, List<ChatMessage>> = emptyMap(),
    val isGeneratingKeys: Boolean = false
)

class MessengerViewModel : ViewModel() {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // Active sessions keyed by sessionId, plus latest sessionId per peerId
    private val sessionsById = mutableMapOf<String, PostQuantumCrypto.HybridSession>()
    private val activeSessionByPeer = mutableMapOf<String, String>()

    // Buffer encrypted messages if a handshake arrives slightly out-of-order
    private val pendingEncrypted = mutableListOf<RelayEnvelope>()

    private val relayClient = RelayClient(
        onStatusChange = { status, error ->
            _uiState.update { it.copy(connectionStatus = status, statusError = error) }
        },
        onEnvelopeReceived = { envelope ->
            viewModelScope.launch(Dispatchers.Default) {
                handleEnvelope(envelope)
            }
        }
    )

    fun createIdentityAndConnect(displayName: String, relayUrl: String) {
        val cleanName = displayName.trim().ifBlank { "Shinobi" }
        val cleanUrl = relayUrl.trim()
        _uiState.update { it.copy(isGeneratingKeys = true, relayUrl = cleanUrl, statusError = null) }

        viewModelScope.launch(Dispatchers.Default) {
            val identity = PostQuantumCrypto.generateLocalIdentity(cleanName)
            _uiState.update {
                it.copy(
                    localIdentity = identity,
                    isGeneratingKeys = false
                )
            }
            relayClient.connect(cleanUrl, identity.bundle)
        }
    }

    fun reconnect(newRelayUrl: String? = null) {
        val state = _uiState.value
        val identity = state.localIdentity ?: return
        val url = newRelayUrl?.trim()?.takeIf { it.isNotEmpty() } ?: state.relayUrl
        _uiState.update { it.copy(relayUrl = url, statusError = null) }
        relayClient.connect(url, identity.bundle)
    }

    fun selectPeer(peerId: String?) {
        _uiState.update { state ->
            val updatedPeers = if (peerId != null && state.peers.containsKey(peerId)) {
                state.peers.toMutableMap().apply {
                    val current = this[peerId]!!
                    this[peerId] = current.copy(unreadCount = 0)
                }
            } else {
                state.peers
            }
            state.copy(selectedPeerId = peerId, peers = updatedPeers)
        }
    }

    fun togglePeerVerified(peerId: String) {
        _uiState.update { state ->
            val current = state.peers[peerId] ?: return@update state
            val updated = state.peers.toMutableMap()
            updated[peerId] = current.copy(isVerified = !current.isVerified)
            state.copy(peers = updated)
        }
    }

    fun initiateHandshakeWithPeer(peerId: String) {
        val state = _uiState.value
        val local = state.localIdentity ?: return
        val peerState = state.peers[peerId] ?: return

        viewModelScope.launch(Dispatchers.Default) {
            try {
                val (hsInit, session) = PostQuantumCrypto.initiateHandshake(local, peerState.bundle)
                sessionsById[session.sessionId] = session
                activeSessionByPeer[peerId] = session.sessionId

                val envelope = RelayEnvelope(
                    type = "HANDSHAKE_INIT",
                    senderId = local.bundle.peerId,
                    recipientId = peerId,
                    payload = json.encodeToString(hsInit)
                )
                relayClient.sendEnvelope(envelope)

                _uiState.update { current ->
                    val updatedPeers = current.peers.toMutableMap()
                    updatedPeers[peerId]?.let { p ->
                        updatedPeers[peerId] = p.copy(activeSessionId = session.sessionId)
                    }
                    current.copy(peers = updatedPeers)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusError = "Handshake failed: ${e.message}") }
            }
        }
    }

    fun sendMessage(peerId: String, text: String) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val state = _uiState.value
        val local = state.localIdentity ?: return
        val peerState = state.peers[peerId] ?: return

        viewModelScope.launch(Dispatchers.Default) {
            var sessionId = activeSessionByPeer[peerId]
            var session = sessionId?.let { sessionsById[it] }

            // Automatically perform PQ hybrid handshake if no session exists yet
            if (session == null) {
                val (hsInit, newSession) = PostQuantumCrypto.initiateHandshake(local, peerState.bundle)
                sessionsById[newSession.sessionId] = newSession
                activeSessionByPeer[peerId] = newSession.sessionId
                session = newSession
                sessionId = newSession.sessionId

                relayClient.sendEnvelope(
                    RelayEnvelope(
                        type = "HANDSHAKE_INIT",
                        senderId = local.bundle.peerId,
                        recipientId = peerId,
                        payload = json.encodeToString(hsInit)
                    )
                )
            }

            val encrypted = PostQuantumCrypto.encryptMessage(
                session = session,
                senderId = local.bundle.peerId,
                recipientId = peerId,
                plaintext = cleanText
            )

            val sent = relayClient.sendEnvelope(
                RelayEnvelope(
                    type = "CHAT_MESSAGE",
                    senderId = local.bundle.peerId,
                    recipientId = peerId,
                    payload = json.encodeToString(encrypted),
                    timestamp = encrypted.timestamp
                )
            )

            if (sent) {
                val chatMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    peerId = peerId,
                    text = cleanText,
                    timestamp = encrypted.timestamp,
                    isOutgoing = true,
                    counter = encrypted.counter
                )
                appendMessage(peerId, chatMsg, sessionId)
            } else {
                _uiState.update { it.copy(statusError = "Not connected to relay") }
            }
        }
    }

    private fun handleEnvelope(envelope: RelayEnvelope) {
        val local = _uiState.value.localIdentity ?: return

        when (envelope.type) {
            "PEERS_LIST" -> {
                val bundles = json.decodeFromString<List<IdentityBundle>>(envelope.payload)
                _uiState.update { state ->
                    val nextPeers = state.peers.toMutableMap()
                    val onlineIds = bundles.map { it.peerId }.toSet()

                    // Mark existing peers offline if absent
                    for ((id, existing) in nextPeers) {
                        if (id !in onlineIds) {
                            nextPeers[id] = existing.copy(isOnline = false)
                        }
                    }

                    // Add or update online peers (excluding self)
                    for (bundle in bundles) {
                        if (bundle.peerId == local.bundle.peerId) continue
                        if (!PostQuantumCrypto.verifyIdentityBundle(bundle)) continue

                        val existing = nextPeers[bundle.peerId]
                        val safety = PostQuantumCrypto.computeSafetyNumber(local.bundle, bundle)
                        nextPeers[bundle.peerId] = if (existing != null) {
                            existing.copy(
                                bundle = bundle,
                                isOnline = true,
                                safetyNumber = safety
                            )
                        } else {
                            PeerState(
                                bundle = bundle,
                                isOnline = true,
                                safetyNumber = safety
                            )
                        }
                    }
                    state.copy(peers = nextPeers)
                }
            }

            "HANDSHAKE_INIT" -> {
                val hsInit = json.decodeFromString<HandshakeInitPayload>(envelope.payload)
                val session = PostQuantumCrypto.acceptHandshake(local, hsInit)
                sessionsById[session.sessionId] = session
                activeSessionByPeer[session.peerId] = session.sessionId

                _uiState.update { state ->
                    val nextPeers = state.peers.toMutableMap()
                    val sender = hsInit.senderBundle
                    val existing = nextPeers[sender.peerId]
                    val safety = PostQuantumCrypto.computeSafetyNumber(local.bundle, sender)
                    nextPeers[sender.peerId] = (existing ?: PeerState(
                        bundle = sender,
                        isOnline = true,
                        safetyNumber = safety
                    )).copy(
                        activeSessionId = session.sessionId,
                        isOnline = true
                    )
                    state.copy(peers = nextPeers)
                }

                // Drain any buffered messages for this session
                val ready = pendingEncrypted.filter { it.senderId == session.peerId }
                pendingEncrypted.removeAll(ready)
                ready.forEach { handleChatMessage(local, it) }
            }

            "CHAT_MESSAGE" -> {
                handleChatMessage(local, envelope)
            }

            "ERROR" -> {
                _uiState.update { it.copy(statusError = envelope.payload) }
            }
        }
    }

    private fun handleChatMessage(local: LocalIdentity, envelope: RelayEnvelope) {
        val encrypted = json.decodeFromString<EncryptedMessagePayload>(envelope.payload)
        val session = sessionsById[encrypted.sessionId]
        if (session == null) {
            if (pendingEncrypted.size < 50) {
                pendingEncrypted.add(envelope)
            }
            return
        }

        val plaintext = try {
            PostQuantumCrypto.decryptMessage(
                session = session,
                senderId = envelope.senderId,
                recipientId = local.bundle.peerId,
                payload = encrypted
            )
        } catch (_: Exception) {
            "[Decryption failed — invalid tag or key mismatch]"
        }

        val chatMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            peerId = envelope.senderId,
            text = plaintext,
            timestamp = encrypted.timestamp,
            isOutgoing = false,
            counter = encrypted.counter
        )
        appendMessage(envelope.senderId, chatMsg, session.sessionId)
    }

    private fun appendMessage(peerId: String, message: ChatMessage, sessionId: String?) {
        _uiState.update { state ->
            val currentList = state.messagesByPeer[peerId].orEmpty()
            val nextMessages = state.messagesByPeer.toMutableMap()
            nextMessages[peerId] = currentList + message

            val nextPeers = state.peers.toMutableMap()
            val peer = nextPeers[peerId]
            if (peer != null) {
                val isSelected = state.selectedPeerId == peerId
                nextPeers[peerId] = peer.copy(
                    activeSessionId = sessionId ?: peer.activeSessionId,
                    lastMessagePreview = message.text,
                    lastMessageTime = message.timestamp,
                    unreadCount = if (!message.isOutgoing && !isSelected) peer.unreadCount + 1 else 0
                )
            }

            state.copy(messagesByPeer = nextMessages, peers = nextPeers)
        }
    }

    override fun onCleared() {
        super.onCleared()
        relayClient.disconnect()
        sessionsById.values.forEach { it.clearSecretMaterial() }
        sessionsById.clear()
        _uiState.value.localIdentity?.let { identity ->
            identity.ed25519PrivateKey.fill(0)
            identity.x25519PrivateKey.fill(0)
            identity.mlkem768PrivateKey.fill(0)
        }
    }
}
