package dev.tokyonight.pqmessenger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tokyonight.pqmessenger.UiState
import dev.tokyonight.pqmessenger.model.ConnectionStatus
import dev.tokyonight.pqmessenger.model.PeerState
import dev.tokyonight.pqmessenger.ui.theme.TokyoNightColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeersScreen(
    uiState: UiState,
    onSelectPeer: (String) -> Unit,
    onReconnect: (String?) -> Unit
) {
    var showRelayDialog by remember { mutableStateOf(false) }

    val statusColor = when (uiState.connectionStatus) {
        ConnectionStatus.CONNECTED -> TokyoNightColors.Green
        ConnectionStatus.CONNECTING -> TokyoNightColors.Yellow
        ConnectionStatus.DISCONNECTED -> TokyoNightColors.Comment
        ConnectionStatus.ERROR -> TokyoNightColors.Red
    }

    val statusLabel = when (uiState.connectionStatus) {
        ConnectionStatus.CONNECTED -> "Relay Connected"
        ConnectionStatus.CONNECTING -> "Connecting..."
        ConnectionStatus.DISCONNECTED -> "Disconnected"
        ConnectionStatus.ERROR -> "Relay Error"
    }

    Scaffold(
        containerColor = TokyoNightColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TokyoNightColors.Storm
                ),
                title = {
                    Column {
                        Text(
                            text = uiState.localIdentity?.bundle?.displayName ?: "YoruPQ",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "ID: ${uiState.localIdentity?.bundle?.peerId.orEmpty()}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = TokyoNightColors.Cyan
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onReconnect(null) }) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reconnect",
                            tint = TokyoNightColors.Blue
                        )
                    }
                    IconButton(onClick = { showRelayDialog = true }) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Relay Settings",
                            tint = TokyoNightColors.ForegroundMuted
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Connection & Cipher Suite Banner
            Surface(
                color = TokyoNightColors.Storm,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TokyoNightColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = statusLabel,
                            color = statusColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "ML-KEM-768 + X25519",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = TokyoNightColors.Purple
                    )
                }
            }

            if (!uiState.statusError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiState.statusError,
                    color = TokyoNightColors.Red,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "PEERS ON RELAY (${uiState.peers.size})",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = TokyoNightColors.Comment,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            val peerList = uiState.peers.values.sortedWith(
                compareByDescending<PeerState> { it.isOnline }
                    .thenByDescending { it.lastMessageTime }
                    .thenBy { it.bundle.displayName }
            )

            if (peerList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = TokyoNightColors.Comment,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Waiting for peers to join the relay...",
                            color = TokyoNightColors.ForegroundMuted,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.relayUrl,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = TokyoNightColors.Comment
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(peerList, key = { it.bundle.peerId }) { peer ->
                        PeerCard(peer = peer, onClick = { onSelectPeer(peer.bundle.peerId) })
                    }
                }
            }
        }
    }

    if (showRelayDialog) {
        var editedUrl by remember { mutableStateOf(uiState.relayUrl) }
        AlertDialog(
            onDismissRequest = { showRelayDialog = false },
            containerColor = TokyoNightColors.Storm,
            title = { Text("Relay Server URL", color = TokyoNightColors.Foreground) },
            text = {
                OutlinedTextField(
                    value = editedUrl,
                    onValueChange = { editedUrl = it },
                    singleLine = true,
                    label = { Text("WebSocket URL") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRelayDialog = false
                        onReconnect(editedUrl)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TokyoNightColors.Blue)
                ) {
                    Text("Connect", color = TokyoNightColors.Background)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRelayDialog = false }) {
                    Text("Cancel", color = TokyoNightColors.ForegroundMuted)
                }
            }
        )
    }
}

@Composable
private fun PeerCard(
    peer: PeerState,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = TokyoNightColors.Storm),
        border = BorderStroke(
            1.dp,
            if (peer.activeSessionId != null) TokyoNightColors.Blue.copy(alpha = 0.5f) else TokyoNightColors.Border
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(TokyoNightColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = peer.bundle.displayName.take(1).uppercase(),
                    color = TokyoNightColors.Blue,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = peer.bundle.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (peer.isOnline) TokyoNightColors.Green else TokyoNightColors.Comment)
                    )
                    if (peer.isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = "Verified",
                            tint = TokyoNightColors.Green,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = peer.lastMessagePreview.ifBlank {
                        if (peer.activeSessionId != null) {
                            "PQ Hybrid session active (${peer.activeSessionId})"
                        } else {
                            "ID: ${peer.bundle.peerId} • Tap to start E2EE chat"
                        }
                    },
                    color = TokyoNightColors.ForegroundMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (peer.unreadCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TokyoNightColors.Purple)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = peer.unreadCount.toString(),
                        color = TokyoNightColors.Background,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
