package dev.tokyonight.pqmessenger

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.tokyonight.pqmessenger.ui.screens.ChatScreen
import dev.tokyonight.pqmessenger.ui.screens.OnboardingScreen
import dev.tokyonight.pqmessenger.ui.screens.PeersScreen
import dev.tokyonight.pqmessenger.ui.theme.TokyoNightTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            TokyoNightTheme {
                val vm: MessengerViewModel = viewModel()
                val uiState by vm.uiState.collectAsState()

                val selectedPeerId = uiState.selectedPeerId
                val selectedPeer = selectedPeerId?.let { uiState.peers[it] }

                when {
                    uiState.localIdentity == null -> {
                        OnboardingScreen(
                            initialRelayUrl = uiState.relayUrl,
                            isGeneratingKeys = uiState.isGeneratingKeys,
                            onCreateIdentity = { name, url ->
                                vm.createIdentityAndConnect(name, url)
                            }
                        )
                    }
                    selectedPeer != null -> {
                        BackHandler {
                            vm.selectPeer(null)
                        }
                        ChatScreen(
                            peer = selectedPeer,
                            messages = uiState.messagesByPeer[selectedPeer.bundle.peerId].orEmpty(),
                            onBack = { vm.selectPeer(null) },
                            onSendMessage = { text ->
                                vm.sendMessage(selectedPeer.bundle.peerId, text)
                            },
                            onRekeyHandshake = {
                                vm.initiateHandshakeWithPeer(selectedPeer.bundle.peerId)
                            },
                            onToggleVerified = {
                                vm.togglePeerVerified(selectedPeer.bundle.peerId)
                            }
                        )
                    }
                    else -> {
                        PeersScreen(
                            uiState = uiState,
                            onSelectPeer = { peerId -> vm.selectPeer(peerId) },
                            onReconnect = { url -> vm.reconnect(url) }
                        )
                    }
                }
            }
        }
    }
}
