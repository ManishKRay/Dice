package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BettingSystemType
import com.example.data.Formatters
import com.example.data.StrategyEntity
import com.example.engine.ProvablyFairEngine
import com.example.engine.StrategyConditionEngine
import com.example.engine.StrategyShareCodec
import com.example.ui.theme.CodeEditorStyle
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import java.net.URLEncoder

private val DiscordBlurple = Color(0xFF5865F2)
private val TelegramSky = Color(0xFF229ED9)

/**
 * Dialog for exporting & sharing a single Strategy as a compact `DICEBOT1:...` code
 * directly to Discord (app share or Discord Webhook) and Telegram (app share or Bot API).
 */
@Composable
fun ShareStrategyCodeDialog(
    strategy: StrategyEntity,
    houseEdgePercent: Double,
    coinSymbol: String,
    hasDiscordWebhook: Boolean,
    hasTelegramBot: Boolean,
    onPostToDiscordWebhook: (StrategyEntity) -> Unit,
    onPostToTelegramBot: (StrategyEntity) -> Unit,
    onOpenAlertsSetup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalDiceBotColors.current

    val shareCode = remember(strategy) { StrategyShareCodec.encode(strategy) }
    val discordPost = remember(strategy, houseEdgePercent, coinSymbol) {
        StrategyShareCodec.buildDiscordMessage(strategy, houseEdgePercent, coinSymbol)
    }
    val telegramPost = remember(strategy, houseEdgePercent, coinSymbol) {
        StrategyShareCodec.buildTelegramMessage(strategy, houseEdgePercent, coinSymbol)
    }
    val conditionCount = remember(strategy.conditionsJson) {
        StrategyConditionEngine.deserialize(strategy.conditionsJson).size
    }
    val mult = remember(strategy.winChance, houseEdgePercent) {
        ProvablyFairEngine.multiplierFromChance(strategy.winChance, houseEdgePercent)
    }

    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Share Strategy Code",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = strategy.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Strategy Quick Summary Strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${Formatters.roll2(strategy.winChance)}% (${Formatters.roll2(mult)}×)",
                            style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (strategy.isRollOver) "Roll Over" else "Roll Under",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (conditionCount > 0) "$conditionCount Rules" else "Base ${strategy.baseBetPercent}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = extra.profitSteady,
                        )
                    }
                }

                // Compact Copyable Code
                OutlinedTextField(
                    value = shareCode,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Shareable Strategy Code") },
                    textStyle = CodeEditorStyle.copy(fontSize = 10.5.sp),
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_strategy_code_field"),
                )

                // Copy Code / Copy Formatted Post
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(context, "DiceBot Strategy Code", shareCode)
                            feedbackMsg = "Strategy code copied to clipboard"
                        },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("copy_strategy_code_button"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Code", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }

                    OutlinedButton(
                        onClick = {
                            copyToClipboard(context, "DiceBot Strategy Post", discordPost)
                            feedbackMsg = "Formatted Discord/TG post copied"
                        },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("copy_strategy_post_button"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Post", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Section 1: Share directly to Discord & Telegram Android Apps
                Text(
                    text = "Share Directly to App",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            shareToDiscordApp(context, strategy.name, discordPost)
                            feedbackMsg = "Opening Discord share..."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple, contentColor = Color.White),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("share_strategy_discord_app_button"),
                    ) {
                        Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Discord", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }

                    Button(
                        onClick = {
                            shareToTelegramApp(context, strategy.name, telegramPost)
                            feedbackMsg = "Opening Telegram share..."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TelegramSky, contentColor = Color.White),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("share_strategy_telegram_app_button"),
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Telegram", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Section 2: 1-Tap Post to Configured Discord Webhook / Telegram Channel Bot
                Text(
                    text = "Auto-Post to Your Channel / Bot",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (hasDiscordWebhook) {
                                onPostToDiscordWebhook(strategy)
                                feedbackMsg = "Sending to Discord Webhook..."
                            } else {
                                onDismiss()
                                onOpenAlertsSetup()
                            }
                        },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, if (hasDiscordWebhook) DiscordBlurple else MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("post_strategy_discord_webhook_button"),
                    ) {
                        Text(
                            text = if (hasDiscordWebhook) "Discord Webhook" else "Setup Discord",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasDiscordWebhook) DiscordBlurple else extra.mutedText,
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (hasTelegramBot) {
                                onPostToTelegramBot(strategy)
                                feedbackMsg = "Sending to Telegram Bot..."
                            } else {
                                onDismiss()
                                onOpenAlertsSetup()
                            }
                        },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, if (hasTelegramBot) TelegramSky else MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("post_strategy_telegram_bot_button"),
                    ) {
                        Text(
                            text = if (hasTelegramBot) "Telegram Bot" else "Setup Telegram",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasTelegramBot) TelegramSky else extra.mutedText,
                            maxLines = 1,
                        )
                    }
                }

                if (!hasDiscordWebhook || !hasTelegramBot) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenAlertsSetup()
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Configure Discord Webhook / Telegram Bot in Alerts Tab",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }

                feedbackMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = extra.profitSteady,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * Dialog for importing a shared strategy code (`DICEBOT1:...`) pasted from Discord or Telegram.
 * Automatically extracts the code even if the user pasted an entire formatted chat message.
 */
@Composable
fun ImportStrategyCodeDialog(
    houseEdgePercent: Double,
    coinSymbol: String,
    onImport: (StrategyEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalDiceBotColors.current
    var rawInput by remember { mutableStateOf("") }

    val decodedResult = remember(rawInput) {
        if (rawInput.isBlank()) null else StrategyShareCodec.decode(rawInput)
    }
    val previewStrategy = decodedResult?.getOrNull()
    val errorText = decodedResult?.exceptionOrNull()?.message

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Import Strategy Code",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Paste a DICEBOT1:... code or an entire copied Discord / Telegram strategy message.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedText,
                )

                OutlinedButton(
                    onClick = {
                        val pasted = readFromClipboard(context)
                        if (pasted.isNotBlank()) rawInput = pasted
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .testTag("paste_strategy_code_button"),
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste from Clipboard", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }

                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    placeholder = { Text("Paste DICEBOT1:... code here") },
                    textStyle = CodeEditorStyle.copy(fontSize = 11.sp),
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_strategy_code_input"),
                )

                if (previewStrategy != null) {
                    val mult = ProvablyFairEngine.multiplierFromChance(previewStrategy.winChance, houseEdgePercent)
                    val blocks = StrategyConditionEngine.deserialize(previewStrategy.conditionsJson)
                    val sysLabel = BettingSystemType.fromName(previewStrategy.bettingSystem).label

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extra.profitSteady.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extra.profitSteady.copy(alpha = 0.6f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = extra.profitSteady,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = previewStrategy.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (previewStrategy.description.isNotBlank()) {
                                Text(
                                    text = previewStrategy.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedText,
                                )
                            }
                            Text(
                                text = "Chance ${Formatters.roll2(previewStrategy.winChance)}% (${Formatters.roll2(mult)}×) • " +
                                    "${if (previewStrategy.isRollOver) "Roll Over" else "Roll Under"} • " +
                                    "Base ${previewStrategy.baseBetPercent}% • $sysLabel",
                                style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (blocks.isNotEmpty()) {
                                Text(
                                    text = "${blocks.size} Top-Down Condition Block(s):",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                blocks.take(3).forEachIndexed { idx, block ->
                                    Text(
                                        text = "${idx + 1}. ${block.summaryText(coinSymbol)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (blocks.size > 3) {
                                    Text(
                                        text = "+${blocks.size - 3} more block(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extra.mutedText,
                                    )
                                }
                            }
                        }
                    }
                } else if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extra.warningAccent,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { previewStrategy?.let(onImport) },
                enabled = previewStrategy != null,
                modifier = Modifier.testTag("confirm_import_strategy_button"),
            ) {
                Text("Import Strategy", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: Exception) {
    }
}

private fun readFromClipboard(context: Context): String {
    return try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    } catch (_: Exception) {
        ""
    }
}

private fun shareToDiscordApp(context: Context, title: String, message: String) {
    val directIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage("com.discord")
        putExtra(Intent.EXTRA_SUBJECT, "DiceBot Strategy: $title")
        putExtra(Intent.EXTRA_TEXT, message)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(directIntent)
    } catch (_: Exception) {
        openGenericShareChooser(context, "Share Strategy to Discord", message)
    }
}

private fun shareToTelegramApp(context: Context, title: String, message: String) {
    val telegramPackages = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
    )
    for (pkg in telegramPackages) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(pkg)
            putExtra(Intent.EXTRA_SUBJECT, "DiceBot Strategy: $title")
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Try next Telegram client package
        }
    }
    // Fallback to Telegram universal web share link, or Android share chooser
    try {
        val encoded = URLEncoder.encode(message, "UTF-8")
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/share/url?url=&text=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    } catch (_: Exception) {
        openGenericShareChooser(context, "Share Strategy to Telegram", message)
    }
}

private fun openGenericShareChooser(context: Context, chooserTitle: String, message: String) {
    try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
    }
}
