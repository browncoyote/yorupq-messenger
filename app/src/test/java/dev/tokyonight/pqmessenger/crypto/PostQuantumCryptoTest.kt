package dev.tokyonight.pqmessenger.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class PostQuantumCryptoTest {

    @Test
    fun `identity bundle signs and verifies cleanly`() {
        val alice = PostQuantumCrypto.generateLocalIdentity("Alice")
        assertTrue(PostQuantumCrypto.verifyIdentityBundle(alice.bundle))

        val tampered = alice.bundle.copy(displayName = "Mallory")
        assertFalse(PostQuantumCrypto.verifyIdentityBundle(tampered))
    }

    @Test
    fun `hybrid ML-KEM-768 and X25519 handshake derives identical keys and encrypts bidirectionally`() {
        val alice = PostQuantumCrypto.generateLocalIdentity("Alice")
        val bob = PostQuantumCrypto.generateLocalIdentity("Bob")

        val (hsInit, aliceSession) = PostQuantumCrypto.initiateHandshake(alice, bob.bundle)
        val bobSession = PostQuantumCrypto.acceptHandshake(bob, hsInit)

        assertEquals(aliceSession.sessionId, bobSession.sessionId)
        assertTrue(aliceSession.rootKey.contentEquals(bobSession.rootKey))

        val msg1 = PostQuantumCrypto.encryptMessage(
            session = aliceSession,
            senderId = alice.bundle.peerId,
            recipientId = bob.bundle.peerId,
            plaintext = "Hello Bob from a post-quantum Tokyo Night channel!"
        )
        val decrypted1 = PostQuantumCrypto.decryptMessage(
            session = bobSession,
            senderId = alice.bundle.peerId,
            recipientId = bob.bundle.peerId,
            payload = msg1
        )
        assertEquals("Hello Bob from a post-quantum Tokyo Night channel!", decrypted1)

        val msg2 = PostQuantumCrypto.encryptMessage(
            session = bobSession,
            senderId = bob.bundle.peerId,
            recipientId = alice.bundle.peerId,
            plaintext = "Verified ML-KEM-768 + X25519 + AES-256-GCM!"
        )
        val decrypted2 = PostQuantumCrypto.decryptMessage(
            session = aliceSession,
            senderId = bob.bundle.peerId,
            recipientId = alice.bundle.peerId,
            payload = msg2
        )
        assertEquals("Verified ML-KEM-768 + X25519 + AES-256-GCM!", decrypted2)
    }

    @Test
    fun `message chain ratchets forward and rejects replayed messages`() {
        val alice = PostQuantumCrypto.generateLocalIdentity("Alice")
        val bob = PostQuantumCrypto.generateLocalIdentity("Bob")
        val (hsInit, aliceSession) = PostQuantumCrypto.initiateHandshake(alice, bob.bundle)
        val bobSession = PostQuantumCrypto.acceptHandshake(bob, hsInit)
        val forwardSession = PostQuantumCrypto.acceptHandshake(bob, hsInit)

        val messages = listOf("first", "second", "third").map { plaintext ->
            PostQuantumCrypto.encryptMessage(
                session = aliceSession,
                senderId = alice.bundle.peerId,
                recipientId = bob.bundle.peerId,
                plaintext = plaintext
            )
        }

        messages.forEachIndexed { index, message ->
            assertEquals(
                listOf("first", "second", "third")[index],
                PostQuantumCrypto.decryptMessage(
                    session = bobSession,
                    senderId = alice.bundle.peerId,
                    recipientId = bob.bundle.peerId,
                    payload = message
                )
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PostQuantumCrypto.decryptMessage(
                session = bobSession,
                senderId = alice.bundle.peerId,
                recipientId = bob.bundle.peerId,
                payload = messages.first()
            )
        }
        assertEquals(
            "third",
            PostQuantumCrypto.decryptMessage(
                session = forwardSession,
                senderId = alice.bundle.peerId,
                recipientId = bob.bundle.peerId,
                payload = messages.last()
            )
        )
    }

    @Test
    fun `safety numbers are symmetric between peers`() {
        val alice = PostQuantumCrypto.generateLocalIdentity("Alice")
        val bob = PostQuantumCrypto.generateLocalIdentity("Bob")

        val snAlice = PostQuantumCrypto.computeSafetyNumber(alice.bundle, bob.bundle)
        val snBob = PostQuantumCrypto.computeSafetyNumber(bob.bundle, alice.bundle)

        assertEquals(snAlice, snBob)
        assertEquals(12, snAlice.split(" ").size)
    }

    @Test(expected = AEADBadTagException::class)
    fun `tampered AAD counter fails AES-GCM authentication`() {
        val alice = PostQuantumCrypto.generateLocalIdentity("Alice")
        val bob = PostQuantumCrypto.generateLocalIdentity("Bob")

        val (hsInit, aliceSession) = PostQuantumCrypto.initiateHandshake(alice, bob.bundle)
        val bobSession = PostQuantumCrypto.acceptHandshake(bob, hsInit)

        val encrypted = PostQuantumCrypto.encryptMessage(
            session = aliceSession,
            senderId = alice.bundle.peerId,
            recipientId = bob.bundle.peerId,
            plaintext = "Secret payload"
        )
        val tampered = encrypted.copy(timestamp = encrypted.timestamp + 1)
        PostQuantumCrypto.decryptMessage(
            session = bobSession,
            senderId = alice.bundle.peerId,
            recipientId = bob.bundle.peerId,
            payload = tampered
        )
    }
}
