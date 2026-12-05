package dev.tokyonight.pqmessenger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tokyonight.pqmessenger.ui.theme.TokyoNightColors

@Composable
fun OnboardingScreen(
    initialRelayUrl: String,
    isGeneratingKeys: Boolean,
    onCreateIdentity: (displayName: String, relayUrl: String) -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var relayUrl by remember { mutableStateOf(initialRelayUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TokyoNightColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = TokyoNightColors.Purple,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "YoruPQ",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 28.sp,
                color = TokyoNightColors.Blue
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Post-Quantum Hybrid E2EE Messenger",
            color = TokyoNightColors.ForegroundMuted,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TokyoNightColors.Storm),
            border = BorderStroke(1.dp, TokyoNightColors.Border),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Create Ephemeral Identity",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Generates Ed25519 + X25519 + ML-KEM-768 keys locally on your device.",
                    color = TokyoNightColors.ForegroundMuted,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Handle") },
                    placeholder = { Text("e.g. Akira", color = TokyoNightColors.Comment) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TokyoNightColors.Blue,
                        unfocusedBorderColor = TokyoNightColors.Border,
                        focusedLabelColor = TokyoNightColors.Blue,
                        unfocusedLabelColor = TokyoNightColors.ForegroundMuted,
                        cursorColor = TokyoNightColors.Cyan,
                        focusedTextColor = TokyoNightColors.Foreground,
                        unfocusedTextColor = TokyoNightColors.Foreground
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = relayUrl,
                    onValueChange = { relayUrl = it },
                    label = { Text("Relay WebSocket URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TokyoNightColors.Purple,
                        unfocusedBorderColor = TokyoNightColors.Border,
                        focusedLabelColor = TokyoNightColors.Purple,
                        unfocusedLabelColor = TokyoNightColors.ForegroundMuted,
                        cursorColor = TokyoNightColors.Cyan,
                        focusedTextColor = TokyoNightColors.Foreground,
                        unfocusedTextColor = TokyoNightColors.Foreground
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SuggestionChip(
                        onClick = { relayUrl = "ws://10.0.2.2:8765" },
                        label = { Text("Emulator", fontSize = 11.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = TokyoNightColors.SurfaceElevated,
                            labelColor = TokyoNightColors.Cyan
                        ),
                        border = BorderStroke(1.dp, TokyoNightColors.Border)
                    )
                    SuggestionChip(
                        onClick = { relayUrl = "ws://192.168.1.100:8765" },
                        label = { Text("LAN IP", fontSize = 11.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = TokyoNightColors.SurfaceElevated,
                            labelColor = TokyoNightColors.Cyan
                        ),
                        border = BorderStroke(1.dp, TokyoNightColors.Border)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onCreateIdentity(displayName, relayUrl) },
                    enabled = !isGeneratingKeys && relayUrl.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TokyoNightColors.Blue,
                        contentColor = TokyoNightColors.Background
                    )
                ) {
                    if (isGeneratingKeys) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = TokyoNightColors.Background,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Generating ML-KEM-768 Keys...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Keys & Connect", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "ML-KEM-768 • X25519 • HKDF-SHA256 • AES-256-GCM",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = TokyoNightColors.Comment
        )
    }
}
