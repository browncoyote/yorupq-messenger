# YoruPQ — Post-Quantum Hybrid E2EE Android Messenger

An end-to-end encrypted Android messaging app styled in **Tokyo Night**, using a **Post-Quantum hybrid key exchange (`ML-KEM-768 + X25519`)** paired with **Ed25519** identity signatures, **HKDF-SHA256** key derivation, and **AES-256-GCM** authenticated encryption.

## Cryptography Overview

| Layer | Algorithm | Purpose |
| :--- | :--- | :--- |
| **Post-Quantum KEM** | `ML-KEM-768` (NIST FIPS 203) | Quantum-resistant key encapsulation |
| **Classical ECDH** | `X25519` | Ephemeral-static classical key agreement |
| **Identity Signing** | `Ed25519` | Signs public key bundles & handshake transcripts |
| **Key Derivation** | `HKDF-SHA256` | Combines X25519 + ML-KEM-768 secrets into root & per-message keys |
| **Message Cipher** | `AES-256-GCM` | 256-bit AEAD with 96-bit random IV and AAD binding |
| **Verification** | 60-digit Safety Number | Out-of-band MITM verification across all public keys |

## Building the Android APK

### Option 1: GitHub Actions (No local Android Studio required)
1. Push this repository to GitHub.
2. Open the **Actions** tab and run **Build Android APK** (or let it trigger automatically on push).
3. Download `tokyo-pq-messenger-debug-apk` (`app-debug.apk`) from the workflow run artifacts and install it on your Android devices.

### Option 2: Local Build (Android Studio / Gradle)
```bash
# Run Post-Quantum crypto unit tests
gradle testDebugUnitTest

# Build installable Debug APK
gradle assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

## Running the Zero-Knowledge Relay Server

The included `relay-server/relay_server.py` uses only the Python 3 standard library (no `pip install` required):

```bash
python3 relay-server/relay_server.py --port 8765
```

- **Android Emulator**: Connect to `ws://10.0.2.2:8765`
- **Same Wi-Fi / LAN**: Connect to `ws://<your-computer-lan-ip>:8765`
- **Across Networks**: Host `relay_server.py` on any VPS, Render, Railway, or Fly.io instance behind TLS (`wss://your-domain`).
