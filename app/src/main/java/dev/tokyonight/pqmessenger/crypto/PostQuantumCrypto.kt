package dev.tokyonight.pqmessenger.crypto

import dev.tokyonight.pqmessenger.model.EncryptedMessagePayload
import dev.tokyonight.pqmessenger.model.HandshakeInitPayload
import dev.tokyonight.pqmessenger.model.IdentityBundle
import dev.tokyonight.pqmessenger.model.LocalIdentity
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.pqc.crypto.mlkem.MLKEMExtractor
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyPairGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Post-Quantum Hybrid E2EE engine:
 * - Identity & Authentication: Ed25519
 * - Classical Key Agreement: X25519 (ephemeral-static)
 * - Post-Quantum KEM: NIST FIPS 203 ML-KEM-768 (Kyber-768)
 * - Key Derivation: HKDF-SHA256 combining both X25519 and ML-KEM-768 shared secrets
 * - Authenticated Encryption: AES-256-GCM with per-message HKDF-derived keys and AAD binding
 */
object PostQuantumCrypto {

    private const val PROTOCOL_SALT = "YORUPQ-MLKEM768-X25519-V1"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    private val secureRandom = SecureRandom()

    data class HybridSession(
        val sessionId: String,
        val peerId: String,
        val rootKey: ByteArray,
        var txCounter: Long = 0L,
        var rxHighestCounter: Long = -1L
    )

    fun generateLocalIdentity(displayName: String): LocalIdentity {
        // 1. Ed25519 identity signing keypair
        val edGen = Ed25519KeyPairGenerator()
        edGen.init(Ed25519KeyGenerationParameters(secureRandom))
        val edPair = edGen.generateKeyPair()
        val edPriv = (edPair.private as Ed25519PrivateKeyParameters).encoded
        val edPub = (edPair.public as Ed25519PublicKeyParameters).encoded

        // 2. X25519 keypair
        val xGen = X25519KeyPairGenerator()
        xGen.init(X25519KeyGenerationParameters(secureRandom))
        val xPair = xGen.generateKeyPair()
        val xPriv = (xPair.private as X25519PrivateKeyParameters).encoded
        val xPub = (xPair.public as X25519PublicKeyParameters).encoded

        // 3. ML-KEM-768 keypair
        val kemGen = MLKEMKeyPairGenerator()
        kemGen.init(MLKEMKeyGenerationParameters(secureRandom, MLKEMParameters.ml_kem_768))
        val kemPair = kemGen.generateKeyPair()
        val kemPriv = (kemPair.private as MLKEMPrivateKeyParameters).encoded
        val kemPub = (kemPair.public as MLKEMPublicKeyParameters).encoded

        // Peer ID derived from SHA-256 of Ed25519 public key (first 16 hex chars)
        val peerId = sha256(edPub).take(8).joinToString("") { "%02x".format(it) }

        val edPubB64 = b64Encode(edPub)
        val xPubB64 = b64Encode(xPub)
        val kemPubB64 = b64Encode(kemPub)

        val bundleTranscript = bundleSignatureInput(peerId, displayName, xPub, kemPub)
        val bundleSig = signEd25519(edPriv, bundleTranscript)

        val bundle = IdentityBundle(
            peerId = peerId,
            displayName = displayName,
            ed25519PublicKeyB64 = edPubB64,
            x25519PublicKeyB64 = xPubB64,
            mlkem768PublicKeyB64 = kemPubB64,
            bundleSignatureB64 = b64Encode(bundleSig)
        )

        return LocalIdentity(
            bundle = bundle,
            ed25519PrivateKey = edPriv,
            x25519PrivateKey = xPriv,
            mlkem768PrivateKey = kemPriv
        )
    }

    fun verifyIdentityBundle(bundle: IdentityBundle): Boolean {
        return try {
            val edPub = b64Decode(bundle.ed25519PublicKeyB64)
            val xPub = b64Decode(bundle.x25519PublicKeyB64)
            val kemPub = b64Decode(bundle.mlkem768PublicKeyB64)
            val sig = b64Decode(bundle.bundleSignatureB64)

            val expectedPeerId = sha256(edPub).take(8).joinToString("") { "%02x".format(it) }
            if (expectedPeerId != bundle.peerId) return false

            val transcript = bundleSignatureInput(bundle.peerId, bundle.displayName, xPub, kemPub)
            verifyEd25519(edPub, transcript, sig)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Initiator side: creates an ephemeral X25519 key + ML-KEM-768 encapsulation against peer's bundle,
     * signs the handshake transcript with our Ed25519 identity key, and derives the hybrid root key.
     */
    fun initiateHandshake(
        local: LocalIdentity,
        peer: IdentityBundle
    ): Pair<HandshakeInitPayload, HybridSession> {
        require(verifyIdentityBundle(peer)) { "Peer identity bundle signature verification failed" }

        val peerXPubBytes = b64Decode(peer.x25519PublicKeyB64)
        val peerKemPubBytes = b64Decode(peer.mlkem768PublicKeyB64)

        // Ephemeral X25519 keypair
        val xGen = X25519KeyPairGenerator()
        xGen.init(X25519KeyGenerationParameters(secureRandom))
        val ephPair = xGen.generateKeyPair()
        val ephPriv = ephPair.private as X25519PrivateKeyParameters
        val ephPubBytes = (ephPair.public as X25519PublicKeyParameters).encoded

        val xAgreement = X25519Agreement()
        xAgreement.init(ephPriv)
        val ssX25519 = ByteArray(xAgreement.agreementSize)
        xAgreement.calculateAgreement(X25519PublicKeyParameters(peerXPubBytes, 0), ssX25519, 0)

        // ML-KEM-768 encapsulation
        val kemPubParams = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, peerKemPubBytes)
        val kemGenerator = MLKEMGenerator(secureRandom)
        val encapsulated = kemGenerator.generateEncapsulated(kemPubParams)
        val kemCiphertext = encapsulated.encapsulation
        val ssMlKem = encapsulated.secret

        val transcript = handshakeTranscript(
            initiatorId = local.bundle.peerId,
            responderId = peer.peerId,
            ephX25519Pub = ephPubBytes,
            peerX25519Pub = peerXPubBytes,
            kemCiphertext = kemCiphertext
        )

        val sessionId = sha256(transcript).take(8).joinToString("") { "%02x".format(it) }
        val signature = signEd25519(local.ed25519PrivateKey, transcript)
        val rootKey = deriveHybridRootKey(ssX25519, ssMlKem, transcript)

        // Zeroize intermediate secrets
        ssX25519.fill(0)
        ssMlKem.fill(0)

        val payload = HandshakeInitPayload(
            sessionId = sessionId,
            ephemeralX25519PubB64 = b64Encode(ephPubBytes),
            mlkemCiphertextB64 = b64Encode(kemCiphertext),
            signatureB64 = b64Encode(signature),
            senderBundle = local.bundle
        )
        val session = HybridSession(
            sessionId = sessionId,
            peerId = peer.peerId,
            rootKey = rootKey
        )
        return payload to session
    }

    /**
     * Responder side: verifies the sender's bundle and handshake signature,
     * decapsulates ML-KEM-768 + computes X25519 agreement, and derives the identical hybrid root key.
     */
    fun acceptHandshake(
        local: LocalIdentity,
        initPayload: HandshakeInitPayload
    ): HybridSession {
        val sender = initPayload.senderBundle
        require(verifyIdentityBundle(sender)) { "Sender identity bundle verification failed" }

        val ephPubBytes = b64Decode(initPayload.ephemeralX25519PubB64)
        val kemCiphertext = b64Decode(initPayload.mlkemCiphertextB64)
        val signature = b64Decode(initPayload.signatureB64)
        val senderEdPub = b64Decode(sender.ed25519PublicKeyB64)

        val transcript = handshakeTranscript(
            initiatorId = sender.peerId,
            responderId = local.bundle.peerId,
            ephX25519Pub = ephPubBytes,
            peerX25519Pub = b64Decode(local.bundle.x25519PublicKeyB64),
            kemCiphertext = kemCiphertext
        )

        require(verifyEd25519(senderEdPub, transcript, signature)) {
            "Handshake signature verification failed"
        }

        val expectedSessionId = sha256(transcript).take(8).joinToString("") { "%02x".format(it) }
        require(expectedSessionId == initPayload.sessionId) {
            "Handshake session ID mismatch"
        }

        // X25519 agreement
        val xAgreement = X25519Agreement()
        xAgreement.init(X25519PrivateKeyParameters(local.x25519PrivateKey, 0))
        val ssX25519 = ByteArray(xAgreement.agreementSize)
        xAgreement.calculateAgreement(X25519PublicKeyParameters(ephPubBytes, 0), ssX25519, 0)

        // ML-KEM-768 decapsulation
        val kemPrivParams = MLKEMPrivateKeyParameters(MLKEMParameters.ml_kem_768, local.mlkem768PrivateKey)
        val kemExtractor = MLKEMExtractor(kemPrivParams)
        val ssMlKem = kemExtractor.extractSecret(kemCiphertext)

        val rootKey = deriveHybridRootKey(ssX25519, ssMlKem, transcript)

        ssX25519.fill(0)
        ssMlKem.fill(0)

        return HybridSession(
            sessionId = initPayload.sessionId,
            peerId = sender.peerId,
            rootKey = rootKey
        )
    }

    fun encryptMessage(
        session: HybridSession,
        senderId: String,
        recipientId: String,
        plaintext: String
    ): EncryptedMessagePayload {
        val counter = session.txCounter++
        val timestamp = System.currentTimeMillis()
        val msgKey = deriveMessageKey(session.rootKey, senderId, counter)

        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)

        val aad = buildAad(session.sessionId, senderId, recipientId, counter, timestamp)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(msgKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

        msgKey.fill(0)

        return EncryptedMessagePayload(
            sessionId = session.sessionId,
            counter = counter,
            ivB64 = b64Encode(iv),
            ciphertextB64 = b64Encode(ciphertext),
            timestamp = timestamp
        )
    }

    fun decryptMessage(
        session: HybridSession,
        senderId: String,
        recipientId: String,
        payload: EncryptedMessagePayload
    ): String {
        val iv = b64Decode(payload.ivB64)
        val ciphertext = b64Decode(payload.ciphertextB64)
        val msgKey = deriveMessageKey(session.rootKey, senderId, payload.counter)

        val aad = buildAad(payload.sessionId, senderId, recipientId, payload.counter, payload.timestamp)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(msgKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val plaintextBytes = cipher.doFinal(ciphertext)

        msgKey.fill(0)
        if (payload.counter > session.rxHighestCounter) {
            session.rxHighestCounter = payload.counter
        }
        return String(plaintextBytes, StandardCharsets.UTF_8)
    }

    /**
     * Generates a 60-digit Signal-style safety number (12 groups of 5 digits)
     * from both peers' full public key material (Ed25519 + X25519 + ML-KEM-768).
     */
    fun computeSafetyNumber(local: IdentityBundle, peer: IdentityBundle): String {
        val first: IdentityBundle
        val second: IdentityBundle
        if (local.peerId <= peer.peerId) {
            first = local
            second = peer
        } else {
            first = peer
            second = local
        }

        val combined = (first.peerId + first.ed25519PublicKeyB64 + first.x25519PublicKeyB64 + first.mlkem768PublicKeyB64 +
            second.peerId + second.ed25519PublicKeyB64 + second.x25519PublicKeyB64 + second.mlkem768PublicKeyB64)
            .toByteArray(StandardCharsets.UTF_8)

        var digest = sha256(combined)
        val digits = StringBuilder(60)
        for (chunk in 0 until 12) {
            if (chunk > 0 && chunk % 4 == 0) {
                digest = sha256(digest)
            }
            val offset = (chunk % 4) * 4
            val value = ((digest[offset].toInt() and 0xFF) shl 24) or
                ((digest[offset + 1].toInt() and 0xFF) shl 16) or
                ((digest[offset + 2].toInt() and 0xFF) shl 8) or
                (digest[offset + 3].toInt() and 0xFF)
            val fiveDigits = (value.toLong() and 0xFFFFFFFFL) % 100000L
            digits.append(String.format("%05d", fiveDigits))
        }
        return digits.toString().chunked(5).joinToString(" ")
    }

    private fun deriveHybridRootKey(
        ssX25519: ByteArray,
        ssMlKem: ByteArray,
        transcript: ByteArray
    ): ByteArray {
        val ikm = ByteArray(ssX25519.size + ssMlKem.size)
        System.arraycopy(ssX25519, 0, ikm, 0, ssX25519.size)
        System.arraycopy(ssMlKem, 0, ikm, ssX25519.size, ssMlKem.size)

        val hkdf = HKDFBytesGenerator(SHA256Digest())
        val salt = PROTOCOL_SALT.toByteArray(StandardCharsets.UTF_8)
        val info = "hybrid-root-key".toByteArray(StandardCharsets.UTF_8) + transcript
        hkdf.init(HKDFParameters(ikm, salt, info))

        val out = ByteArray(32)
        hkdf.generateBytes(out, 0, 32)
        ikm.fill(0)
        return out
    }

    private fun deriveMessageKey(
        rootKey: ByteArray,
        senderId: String,
        counter: Long
    ): ByteArray {
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        val info = ByteBuffer.allocate(senderId.length + 8 + 11)
            .put("msg-key-v1:".toByteArray(StandardCharsets.UTF_8))
            .put(senderId.toByteArray(StandardCharsets.UTF_8))
            .putLong(counter)
            .array()
        hkdf.init(HKDFParameters(rootKey, PROTOCOL_SALT.toByteArray(StandardCharsets.UTF_8), info))
        val key = ByteArray(32)
        hkdf.generateBytes(key, 0, 32)
        return key
    }

    private fun buildAad(
        sessionId: String,
        senderId: String,
        recipientId: String,
        counter: Long,
        timestamp: Long
    ): ByteArray {
        return "$sessionId|$senderId|$recipientId|$counter|$timestamp"
            .toByteArray(StandardCharsets.UTF_8)
    }

    private fun bundleSignatureInput(
        peerId: String,
        displayName: String,
        xPub: ByteArray,
        kemPub: ByteArray
    ): ByteArray {
        val header = "BUNDLE|$peerId|$displayName|".toByteArray(StandardCharsets.UTF_8)
        return header + xPub + kemPub
    }

    private fun handshakeTranscript(
        initiatorId: String,
        responderId: String,
        ephX25519Pub: ByteArray,
        peerX25519Pub: ByteArray,
        kemCiphertext: ByteArray
    ): ByteArray {
        val header = "HS-INIT|$initiatorId|$responderId|".toByteArray(StandardCharsets.UTF_8)
        return header + ephX25519Pub + peerX25519Pub + kemCiphertext
    }

    private fun signEd25519(privateKeyBytes: ByteArray, data: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKeyBytes, 0))
        signer.update(data, 0, data.size)
        return signer.generateSignature()
    }

    private fun verifyEd25519(publicKeyBytes: ByteArray, data: ByteArray, signature: ByteArray): Boolean {
        val verifier = Ed25519Signer()
        verifier.init(false, Ed25519PublicKeyParameters(publicKeyBytes, 0))
        verifier.update(data, 0, data.size)
        return verifier.verifySignature(signature)
    }

    private fun sha256(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input)
    }

    private fun b64Encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun b64Decode(str: String): ByteArray = Base64.getDecoder().decode(str)
}
