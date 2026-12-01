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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale

private enum class FairnessDialogTab(val label: String) {
    OVERVIEW("Overview"),
    SEEDS("Seeds"),
    VERIFY("Verify"),
}

@Composable
fun ClientSeedDialog(
    seedState: SeedState,
    siteConnection: com.example.data.SiteConnectionStatus,
    rotateSeedOnNewSession: Boolean,
    onToggleRotateSeedOnNewSession: (Boolean) -> Unit,
    onOpenVerifyTab: () -> Unit,
    onDismiss: () -> Unit,
    onUpdateClientSeed: (String) -> Unit,
    onRotateSeedPair: (String) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val clipboard = LocalClipboardManager.current
    val isDark = MaterialTheme.colorScheme.background.red < 0.3f

    val cardBg = if (isDark) Color(0xFF1A2C38) else MaterialTheme.colorScheme.surface
    val fieldBg = if (isDark) Color(0xFF0F212E) else extra.inputSurface
    val nestedCardBg = if (isDark) Color(0xFF162530) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val buttonBg = if (isDark) Color(0xFF2F4553) else MaterialTheme.colorScheme.primaryContainer
    val pillTrackBg = if (isDark) Color(0xFF0F212E) else MaterialTheme.colorScheme.surfaceVariant
    val pillActiveBg = if (isDark) Color(0xFF2F4553) else MaterialTheme.colorScheme.surface
    val borderCol = if (isDark) Color(0xFF2F4553) else MaterialTheme.colorScheme.outlineVariant
    val labelCol = if (isDark) Color(0xFFB1BAD3) else extra.mutedText
    val textCol = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface

    var activeTab by remember { mutableStateOf(FairnessDialogTab.SEEDS) }
    var newClientSeedInput by remember { mutableStateOf(ProvablyFairEngine.generateClientSeed().take(10)) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    val formattedNonce = remember(seedState.nonce) {
        String.format(Locale.US, "%,d", seedState.nonce)
    }

    fun copyValue(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        copiedNotice = "$label copied"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderCol),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 18.dp)
                .testTag("fairness_seed_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header: Shield-Check + Fairness + Close X
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Fairness",
                            tint = labelCol,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fairness",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = textCol,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("fairness_dialog_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Fairness",
                            tint = labelCol,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Segmented Pill Bar: Overview | Seeds | Verify
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = pillTrackBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FairnessDialogTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) pillActiveBg else Color.Transparent)
                                    .clickable {
                                        if (tab == FairnessDialogTab.VERIFY) {
                                            onDismiss()
                                            onOpenVerifyTab()
                                        } else {
                                            activeTab = tab
                                        }
                                    }
                                    .testTag("fairness_tab_${tab.name}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                    ),
                                    color = if (selected) textCol else labelCol,
                                )
                            }
                        }
                    }
                }

                if (siteConnection.isConnected) {
                    Text(
                        text = "Synced live with ${siteConnection.domain.removePrefix("https://")} (${siteConnection.username ?: "API"})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extra.profitSteady,
                    )
                }

                copiedNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extra.profitSteady,
                    )
                }

                if (activeTab == FairnessDialogTab.OVERVIEW) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Provably Fair Seed Pairs",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = textCol,
                        )
                        Text(
                            text = "Every roll is derived deterministically from your Active Server Seed, Active Client Seed, and incrementing Nonce using HMAC-SHA256. The server seed hash is committed before play and revealed when you rotate your seed pair.",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelCol,
                        )
                        Button(
                            onClick = { activeTab = FairnessDialogTab.SEEDS },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Manage & Rotate Seeds", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // Active Client Seed
                    FairnessCopyBox(
                        label = "Active Client Seed",
                        value = seedState.clientSeed,
                        singleLine = true,
                        fieldBg = fieldBg,
                        buttonBg = buttonBg,
                        borderCol = borderCol,
                        labelCol = labelCol,
                        textCol = textCol,
                        onCopy = { copyValue("Active Client Seed", seedState.clientSeed) },
                        testTag = "copy_active_client_seed",
                    )

                    // Active Server Seed (Hashed)
                    FairnessCopyBox(
                        label = "Active Server Seed (Hashed)",
                        value = seedState.serverSeedHash,
                        singleLine = false,
                        fieldBg = fieldBg,
                        buttonBg = buttonBg,
                        borderCol = borderCol,
                        labelCol = labelCol,
                        textCol = textCol,
                        onCopy = { copyValue("Active Server Seed Hash", seedState.serverSeedHash) },
                        testTag = "copy_active_server_hash",
                    )

                    // Total bets made with pair
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Total bets made with pair",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = labelCol,
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = fieldBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = formattedNonce,
                                style = MonoNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                color = textCol,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            )
                        }
                    }

                    // Nested Card: Rotate Seed Pair
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = nestedCardBg,
                        border = BorderStroke(1.dp, borderCol.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Rotate Seed Pair",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = textCol,
                            )

                            // New Client Seed * + Random button + Change button
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "New Client Seed",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = labelCol,
                                    )
                                    Text(
                                        text = " *",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFFEF4444),
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = fieldBg,
                                    border = BorderStroke(1.dp, borderCol),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 11.dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            BasicTextField(
                                                value = newClientSeedInput,
                                                onValueChange = { newClientSeedInput = it.take(64) },
                                                singleLine = true,
                                                textStyle = MonoNumericStyle.copy(
                                                    fontSize = 13.5.sp,
                                                    color = textCol,
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("client_seed_text_field"),
                                            )
                                        }

                                        // Random Client Seed button right inside the bar
                                        Box(
                                            modifier = Modifier
                                                .width(42.dp)
                                                .fillMaxHeight()
                                                .background(buttonBg.copy(alpha = 0.65f))
                                                .clickable {
                                                    newClientSeedInput = ProvablyFairEngine.generateClientSeed().take(10)
                                                }
                                                .testTag("randomize_seed_icon"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Casino,
                                                contentDescription = "Randomize client seed",
                                                tint = textCol,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }

                                        // Change button (rotates pair with new client seed)
                                        Box(
                                            modifier = Modifier
                                                .width(84.dp)
                                                .fillMaxHeight()
                                                .background(buttonBg)
                                                .clickable {
                                                    val candidate = newClientSeedInput.trim()
                                                        .ifEmpty { ProvablyFairEngine.generateClientSeed().take(10) }
                                                    onRotateSeedPair(candidate)
                                                    newClientSeedInput = ProvablyFairEngine.generateClientSeed().take(10)
                                                }
                                                .testTag("rotate_seed_pair_button"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "Change",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                ),
                                                color = textCol,
                                            )
                                        }
                                    }
                                }
                            }

                            // Next Server Seed (Hashed)
                            val nextHashDisplay = seedState.nextServerSeedHash.ifBlank {
                                ProvablyFairEngine.sha256(seedState.nextServerSeed.ifBlank { seedState.serverSeed })
                            }
                            FairnessCopyBox(
                                label = "Next Server Seed (Hashed)",
                                value = nextHashDisplay,
                                singleLine = false,
                                fieldBg = fieldBg,
                                buttonBg = buttonBg,
                                borderCol = borderCol,
                                labelCol = labelCol,
                                textCol = textCol,
                                onCopy = { copyValue("Next Server Seed Hash", nextHashDisplay) },
                                testTag = "copy_next_server_hash",
                            )
                        }
                    }

                    // Compact Auto-Rotate on New Session toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = fieldBg,
                        border = BorderStroke(1.dp, borderCol),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleRotateSeedOnNewSession(!rotateSeedOnNewSession) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "New Session = New Seed",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = textCol,
                                )
                                Text(
                                    text = "Auto-rotate seed pair when starting a new session",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = labelCol,
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = rotateSeedOnNewSession,
                                onCheckedChange = onToggleRotateSeedOnNewSession,
                                modifier = Modifier.testTag("dialog_new_session_new_seed_switch"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FairnessCopyBox(
    label: String,
    value: String,
    singleLine: Boolean,
    fieldBg: Color,
    buttonBg: Color,
    borderCol: Color,
    labelCol: Color,
    textCol: Color,
    onCopy: () -> Unit,
    testTag: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = labelCol,
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = fieldBg,
            border = BorderStroke(1.dp, borderCol),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    style = MonoNumericStyle.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = textCol,
                    maxLines = if (singleLine) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(if (singleLine) 42.dp else 70.dp)
                        .background(buttonBg)
                        .clickable(onClick = onCopy)
                        .testTag(testTag),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy $label",
                        tint = textCol,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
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
