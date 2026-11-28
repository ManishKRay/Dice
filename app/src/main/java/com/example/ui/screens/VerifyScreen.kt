package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Formatters
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.SeedState
import com.example.viewmodel.VerifyInputState

@Composable
fun VerifyScreen(
    seedState: SeedState,
    verifyState: VerifyInputState,
    onRotateSeedPair: () -> Unit,
    onUpdateVerifyInputs: (serverSeed: String, clientSeed: String, nonceText: String) -> Unit,
    onRunVerification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "verify_header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Provably Fair Verifier",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "HMAC-SHA256 deterministic roll verification",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }
            }
        }

        // Active Seed Pair Card
        item(key = "verify_active_seeds") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Active Seed Pair", style = MaterialTheme.typography.titleMedium)

                    SeedDisplayBox("Server Seed Hash (SHA-256)", seedState.serverSeedHash)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeedDisplayBox("Client Seed", seedState.clientSeed, modifier = Modifier.weight(1.4f))
                        SeedDisplayBox("Nonce", seedState.nonce.toString(), modifier = Modifier.weight(0.6f))
                    }

                    OutlinedButton(
                        onClick = onRotateSeedPair,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("verify_rotate_seed_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate Seed Pair & Reveal Server Seed")
                    }

                    if (seedState.previousServerSeed != null) {
                        SeedDisplayBox("Revealed Previous Server Seed", seedState.previousServerSeed)
                    }
                }
            }
        }

        // Interactive HMAC-SHA256 Calculator
        item(key = "verify_calculator") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Verify Any Roll", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = verifyState.serverSeed,
                        onValueChange = { onUpdateVerifyInputs(it, verifyState.clientSeed, verifyState.nonceText) },
                        label = { Text("Server Seed (unhashed)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_server_seed_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = verifyState.clientSeed,
                            onValueChange = { onUpdateVerifyInputs(verifyState.serverSeed, it, verifyState.nonceText) },
                            label = { Text("Client Seed") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("verify_client_seed_input"),
                        )
                        OutlinedTextField(
                            value = verifyState.nonceText,
                            onValueChange = {
                                onUpdateVerifyInputs(
                                    verifyState.serverSeed,
                                    verifyState.clientSeed,
                                    it.filter { c -> c.isDigit() },
                                )
                            },
                            label = { Text("Nonce") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.6f)
                                .testTag("verify_nonce_input"),
                        )
                    }

                    Button(
                        onClick = onRunVerification,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("verify_calculate_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Calculate & Verify Roll")
                    }

                    verifyState.result?.let { res ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = extra.inputSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Verified Roll Outcome", style = MaterialTheme.typography.titleSmall)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = extra.winGreen,
                                    ) {
                                        Text(
                                            text = Formatters.roll2(res.roll),
                                            style = MonoNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                            color = extra.onWinGreen,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "HMAC-SHA256: ${res.hmacHex}",
                                    style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Normal),
                                    color = extra.mutedText,
                                )
                                Text(
                                    text = "First 4 Bytes (Hex): ${res.bytesUsedHex}  •  Nonce: ${res.nonce}",
                                    style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Normal),
                                    color = extra.mutedText,
                                )
                                Text(
                                    text = "SHA-256(ServerSeed): ${res.serverSeedHash}",
                                    style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Normal),
                                    color = extra.mutedText,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeedDisplayBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        Spacer(Modifier.height(3.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = extra.inputSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = value,
                style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}
