package dev.tokyonight.pqmessenger.model

import kotlinx.serialization.Serializable

@Serializable
data class IdentityBundle(
    val peerId: String,
    val displayName: String,
    val ed25519PublicKeyB64: String,
    val x25519PublicKeyB64: String,
    val mlkem768PublicKeyB64: String,
    val bundleSignatureB64: String
)

data class LocalIdentity(
    val bundle: IdentityBundle,
    val ed25519PrivateKey: ByteArray,
    val x25519PrivateKey: ByteArray,
    val mlkem768PrivateKey: ByteArray
)

@Serializable
data class HandshakeInitPayload(
    val sessionId: String,
    val ephemeralX25519PubB64: String,
    val mlkemCiphertextB64: String,
    val signatureB64: String,
    val senderBundle: IdentityBundle
)

@Serializable
data class EncryptedMessagePayload(
    val sessionId: String,
    val counter: Long,
    val ivB64: String,
    val ciphertextB64: String,
    val timestamp: Long
)

@Serializable
data class RelayEnvelope(
    val type: String,
    val senderId: String,
    val recipientId: String = "",
    val payload: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val peerId: String,
    val text: String,
    val timestamp: Long,
    val isOutgoing: Boolean,
    val counter: Long,
    val cipherLabel: String = "ML-KEM-768 + X25519 / AES-256-GCM"
)

data class PeerState(
    val bundle: IdentityBundle,
    val isOnline: Boolean = true,
    val activeSessionId: String? = null,
    val safetyNumber: String = "",
    val isVerified: Boolean = false,
    val lastMessagePreview: String = "",
    val lastMessageTime: Long = 0L,
    val unreadCount: Int = 0
)

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}
