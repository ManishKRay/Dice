package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.data.CoinRate
import com.example.data.Formatters
import com.example.data.SupportedCoin
import com.example.engine.ProvablyFairEngine
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.SeedState

@Composable
fun ClientSeedDialog(
    seedState: SeedState,
    siteConnection: com.example.data.SiteConnectionStatus,
    onDismiss: () -> Unit,
    onUpdateClientSeed: (String) -> Unit,
    onRotateSeedPair: (String) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    var clientSeedInput by remember(seedState.clientSeed) { mutableStateOf(seedState.clientSeed) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Client Seed & Fair Pair",
                    style = MaterialTheme.typography.titleLarge,
                )
                if (siteConnection.isConnected) {
                    Text(
                        text = "Synced live with ${siteConnection.domain.removePrefix("https://")} (${siteConnection.username ?: "API"})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extra.profitSteady,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Active Server Seed Hash (SHA-256)",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.mutedText,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = seedState.serverSeedHash,
                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Current Nonce: ${seedState.nonce}",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }

                OutlinedTextField(
                    value = clientSeedInput,
                    onValueChange = { clientSeedInput = it },
                    label = { Text("Client Seed") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { clientSeedInput = ProvablyFairEngine.generateClientSeed() },
                            modifier = Modifier.testTag("randomize_seed_icon"),
                        ) {
                            Icon(Icons.Default.Casino, contentDescription = "Randomize client seed")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("client_seed_text_field"),
                )

                OutlinedButton(
                    onClick = {
                        onRotateSeedPair(clientSeedInput)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotate_seed_pair_button"),
                ) {
                    Text("Rotate Server & Client Seed Pair")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onUpdateClientSeed(clientSeedInput)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_client_seed_button"),
            ) {
                Text("Apply Seed")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BalanceAndCoinDialog(
    settings: AppSettings,
    rates: Map<SupportedCoin, CoinRate>,
    siteConnection: com.example.data.SiteConnectionStatus,
    isRefreshingRates: Boolean,
    isSyncingBalance: Boolean,
    onRefreshRates: () -> Unit,
    onSyncLiveBalance: () -> Unit,
    onOpenSiteLogin: () -> Unit,
    onSelectCoin: (SupportedCoin) -> Unit,
    onUpdateBalance: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    var balanceText by remember(settings.balance, settings.selectedCoin) {
        mutableStateOf(Formatters.crypto8(settings.balance))
    }
    val activeRate = rates[settings.selectedCoin] ?: if (settings.selectedCoin == SupportedCoin.INR) {
        CoinRate(1.0 / SupportedCoin.DEFAULT_USD_TO_INR, 1.0)
    } else {
        CoinRate(settings.selectedCoin.defaultUsdRate, settings.selectedCoin.defaultUsdRate * SupportedCoin.DEFAULT_USD_TO_INR)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Wallet & Currency", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onRefreshRates, enabled = !isRefreshingRates) {
                    if (isRefreshingRates) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh live rates")
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Live Account Balance Sync Strip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(
                        1.dp,
                        if (siteConnection.isConnected) extra.profitSteady else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (siteConnection.isConnected) {
                                    "Auto-Sync Active • ${siteConnection.username ?: "Connected"}"
                                } else {
                                    "Site Wallet Not Synced"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (siteConnection.isConnected) extra.profitSteady else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (siteConnection.isConnected) {
                                    "Auto-refreshing live balances every 10s from ${siteConnection.domain.removePrefix("https://")}"
                                } else {
                                    "Connect Stake / mirror API to load original balance"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.mutedText,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        if (settings.siteAccessToken.isNotBlank()) {
                            OutlinedButton(
                                onClick = onSyncLiveBalance,
                                enabled = !isSyncingBalance,
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("sync_live_balance_button"),
                            ) {
                                if (isSyncingBalance) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Sync", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenSiteLogin()
                                },
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("dialog_connect_site_button"),
                            ) {
                                Text("Login", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Text(
                    text = "Select Currency (INR & Crypto)",
                    style = MaterialTheme.typography.labelMedium,
                    color = extra.mutedText,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SupportedCoin.entries.forEach { coin ->
                        val selected = coin == settings.selectedCoin
                        val syncedAmt = siteConnection.balances[coin]
                        val hasFunds = (syncedAmt ?: 0.0) > 0.0
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (!selected && hasFunds) BorderStroke(1.dp, extra.profitSteady) else null,
                            modifier = Modifier
                                .clickable { onSelectCoin(coin) }
                                .testTag("coin_chip_${coin.symbol}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = coin.symbol,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                                if (syncedAmt != null && hasFunds) {
                                    Text(
                                        text = if (coin == SupportedCoin.INR) {
                                            "₹${Formatters.roll2(syncedAmt)}"
                                        } else {
                                            Formatters.roll2(syncedAmt)
                                        },
                                        style = MonoNumericStyle.copy(fontSize = 9.5.sp),
                                        color = if (selected) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f) else extra.profitSteady,
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "1 ${settings.selectedCoin.symbol}",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.mutedText,
                        )
                        Text(
                            text = "${Formatters.usd(activeRate.usd)}  /  ${Formatters.inr(activeRate.inr)}",
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("Balance (${settings.selectedCoin.symbol})") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("balance_amount_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = balanceText.toDoubleOrNull()
                    if (parsed != null && parsed >= 0.0) {
                        onUpdateBalance(parsed)
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("save_balance_button"),
            ) {
                Text("Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
