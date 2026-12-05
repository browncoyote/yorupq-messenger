package dev.tokyonight.pqmessenger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tokyonight.pqmessenger.model.ChatMessage
import dev.tokyonight.pqmessenger.model.PeerState
import dev.tokyonight.pqmessenger.ui.theme.TokyoNightColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    peer: PeerState,
    messages: List<ChatMessage>,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRekeyHandshake: () -> Unit,
    onToggleVerified: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var showSafetyDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        containerColor = TokyoNightColors.Background,
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TokyoNightColors.Storm
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = TokyoNightColors.Foreground
                        )
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = peer.bundle.displayName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (peer.isOnline) TokyoNightColors.Green else TokyoNightColors.Comment
                                    )
                            )
                        }
                        Text(
                            text = if (peer.activeSessionId != null) {
                                "ML-KEM-768 + X25519 • Session ${peer.activeSessionId}"
                            } else {
                                "Handshake will start on first message"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (peer.activeSessionId != null) TokyoNightColors.Cyan else TokyoNightColors.Comment
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRekeyHandshake) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = "Rekey PQ Session",
                            tint = TokyoNightColors.Purple
                        )
                    }
                    IconButton(onClick = { showSafetyDialog = true }) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = "Verify Safety Number",
                            tint = if (peer.isVerified) TokyoNightColors.Green else TokyoNightColors.Yellow
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = TokyoNightColors.Storm,
                border = BorderStroke(1.dp, TokyoNightColors.Border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text("Encrypted message...", color = TokyoNightColors.Comment)
                        },
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TokyoNightColors.Blue,
                            unfocusedBorderColor = TokyoNightColors.Border,
                            focusedContainerColor = TokyoNightColors.Background,
                            unfocusedContainerColor = TokyoNightColors.Background,
                            focusedTextColor = TokyoNightColors.Foreground,
                            unfocusedTextColor = TokyoNightColors.Foreground,
                            cursorColor = TokyoNightColors.Cyan
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft)
                                draft = ""
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (draft.isNotBlank()) TokyoNightColors.Blue else TokyoNightColors.SurfaceElevated
                            )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (draft.isNotBlank()) TokyoNightColors.Background else TokyoNightColors.Comment
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = TokyoNightColors.Purple,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "End-to-End Post-Quantum Encrypted",
                        color = TokyoNightColors.Foreground,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Messages are encrypted with AES-256-GCM using keys derived from ML-KEM-768 + X25519.",
                        color = TokyoNightColors.ForegroundMuted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    MessageBubble(message = msg)
                }
            }
        }
    }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            containerColor = TokyoNightColors.Storm,
            title = {
                Text("Safety Number", color = TokyoNightColors.Foreground)
            },
            text = {
                Column {
                    Text(
                        text = "Compare this 60-digit code with ${peer.bundle.displayName} out-of-band to verify there is no MITM key substitution:",
                        color = TokyoNightColors.ForegroundMuted,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = TokyoNightColors.Background,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TokyoNightColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = peer.safetyNumber,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = TokyoNightColors.Cyan,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Cipher: ML-KEM-768 + X25519 + Ed25519 + AES-256-GCM",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = TokyoNightColors.Purple
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleVerified()
                        showSafetyDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (peer.isVerified) TokyoNightColors.SurfaceElevated else TokyoNightColors.Green
                    )
                ) {
                    Text(
                        text = if (peer.isVerified) "Unmark Verified" else "Mark Verified",
                        color = if (peer.isVerified) TokyoNightColors.Foreground else TokyoNightColors.Background
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSafetyDialog = false }) {
                    Text("Close", color = TokyoNightColors.ForegroundMuted)
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val alignment = if (message.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        Surface(
            color = if (message.isOutgoing) TokyoNightColors.OutgoingBubble else TokyoNightColors.Storm,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isOutgoing) 16.dp else 4.dp,
                bottomEnd = if (message.isOutgoing) 4.dp else 16.dp
            ),
            border = BorderStroke(
                1.dp,
                if (message.isOutgoing) TokyoNightColors.Blue.copy(alpha = 0.45f) else TokyoNightColors.Border
            ),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text(
                    text = message.text,
                    color = TokyoNightColors.Foreground,
                    fontSize = 15.sp,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = TokyoNightColors.Green,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "#${message.counter} • ${timeFormat.format(Date(message.timestamp))}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = TokyoNightColors.Comment
                    )
                }
            }
        }
    }
}
