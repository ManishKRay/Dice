package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.data.DiceTab
import com.example.ui.theme.LocalDiceBotColors

/**
 * Left Top Navigation Drawer — cleanly classified into:
 * 1. Appearance (Dark Mode)
 * 2. Display & Currency (INR, USD, Hide Slider)
 * 3. Smart Offline Tools & Overlay (Big Multiplier Suggestion, Offline Mini AI Agent, Floating Mini-HUD)
 * 4. Navigation Tabs (Hide / Show toggle for ALL 7 tabs)
 * 5. Footer Credit (@ManishKRay with ❤️ + Stake referral link + Social links)
 *
 * (All Safety Limits, Loss Streak Suggestion, Cooldown, Site API, Bot Rules, and Alerts
 * live cleanly in the Right Top Navigation Drawer with zero duplication.)
 */
@Composable
fun AppDrawerContent(
    settings: AppSettings,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleShowInr: (Boolean) -> Unit,
    onToggleShowUsd: (Boolean) -> Unit,
    onToggleHideSliderChance: (Boolean) -> Unit,
    onToggleBigMultiplierSuggestion: (Boolean) -> Unit,
    onToggleMiniAiAgent: (Boolean) -> Unit,
    onToggleFloatingHud: (Boolean) -> Unit,
    onToggleTabHidden: (DiceTab, Boolean) -> Unit,
    drawerWidth: Dp = 316.dp,
) {
    val context = LocalContext.current
    val extra = LocalDiceBotColors.current
    var allMinimized by remember { mutableStateOf(false) }
    var collapseEpoch by remember { mutableIntStateOf(0) }

    ModalDrawerSheet(
        modifier = Modifier.width(drawerWidth),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top App Name + Version + Icon + Minimize All button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = androidx.compose.ui.graphics.Color.White,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_dicebot_logo),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .size(44.dp)
                                .padding(4.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} • Display & Tools",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.mutedText,
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    onClick = {
                        allMinimized = !allMinimized
                        collapseEpoch++
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("left_drawer_minimize_all_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (allMinimized) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (allMinimized) "Expand all features" else "Minimize all features",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = if (allMinimized) "Expand" else "Min All",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Scrollable Cleanly-Classified Body (every feature card has its own Minimize button)
            CompositionLocalProvider(
                LocalDrawerCollapseSignal provides DrawerCollapseSignal(
                    epoch = collapseEpoch,
                    expanded = !allMinimized,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. Appearance
                    LeftDrawerCard(icon = Icons.Default.DarkMode, title = "Appearance") {
                    DrawerToggleRow(
                        title = stringResource(R.string.drawer_dark_mode),
                        subtitle = if (settings.isDarkMode) "Dark theme active" else "Light theme active",
                        checked = settings.isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        testTag = "drawer_dark_mode_switch",
                    )
                }

                // 2. Display & Currency
                LeftDrawerCard(icon = Icons.Default.Tune, title = "Display & Currency") {
                    DrawerToggleRow(
                        title = "Value of INR",
                        subtitle = "Show INR fiat conversion",
                        checked = settings.showInrValue,
                        onCheckedChange = onToggleShowInr,
                        testTag = "drawer_inr_switch",
                    )
                    DrawerToggleRow(
                        title = "Value of USD",
                        subtitle = "Show USD fiat conversion",
                        checked = settings.showUsdValue,
                        onCheckedChange = onToggleShowUsd,
                        testTag = "drawer_usd_switch",
                    )
                    DrawerToggleRow(
                        title = "Hide Dice Slider",
                        subtitle = "Collapse slider (Win Chance % stays visible)",
                        checked = settings.hideSliderAndChance,
                        onCheckedChange = onToggleHideSliderChance,
                        testTag = "drawer_hide_slider_switch",
                    )
                }

                // 3. Smart Offline Tools & System Overlay
                LeftDrawerCard(icon = Icons.Default.AutoAwesome, title = "Smart Offline Tools & Overlay") {
                    DrawerToggleRow(
                        title = "Big Multiplier Suggestion",
                        subtitle = "Track 5x–9900x Under/Over drought gaps & top pick",
                        checked = settings.bigMultiplierSuggestionEnabled,
                        onCheckedChange = onToggleBigMultiplierSuggestion,
                        testTag = "drawer_big_multiplier_switch",
                    )
                    DrawerToggleRow(
                        title = "Offline Mini AI Agent (0 ms)",
                        subtitle = "Layer 1 hard guardrails (+3% target, -10% stop)",
                        checked = settings.miniAiAgentEnabled,
                        onCheckedChange = onToggleMiniAiAgent,
                        testTag = "drawer_mini_ai_agent_switch",
                    )
                    DrawerToggleRow(
                        title = "Floating Mini-HUD (Over Apps)",
                        subtitle = "Draggable overlay floating above any Android app",
                        checked = settings.floatingHudEnabled,
                        onCheckedChange = onToggleFloatingHud,
                        testTag = "drawer_floating_hud_switch",
                    )
                }

                // 4. All Tabs Hide / Show Controls
                LeftDrawerCard(icon = Icons.Default.ViewWeek, title = "Navigation Tabs (Hide / Show)") {
                    Text(
                        text = "Hide any tab from the navigation bar (at least 1 tab stays visible).",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                    DiceTab.entries.forEach { tab ->
                        val isHidden = settings.isTabHidden(tab)
                        DrawerToggleRow(
                            title = "Hide ${tab.label} Tab",
                            subtitle = if (isHidden) "${tab.label} is hidden" else "${tab.label} is visible",
                            checked = isHidden,
                            onCheckedChange = { hidden -> onToggleTabHidden(tab, hidden) },
                            testTag = "drawer_hide_tab_${tab.id}",
                        )
                    }
                }
            }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Pinned Bottom Footer with credit ❤️, Stake link & social links
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.drawer_footer_credit),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_stake_url),
                    highlight = true,
                    onClick = { safeOpenUrl(context, "https://stake.ac/?c=48b5c97a86") },
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_github_url),
                    onClick = { safeOpenUrl(context, "https://github.com/ManishKRay") },
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_instagram_url),
                    onClick = { safeOpenUrl(context, "https://instagram.com/imanishkray") },
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_facebook_url),
                    onClick = { safeOpenUrl(context, "https://facebook.com/imanishkray") },
                )
            }
        }
    }
}

@Composable
private fun LeftDrawerCard(
    icon: ImageVector,
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable () -> Unit,
) {
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    val collapseSignal = LocalDrawerCollapseSignal.current

    LaunchedEffect(collapseSignal.epoch) {
        if (collapseSignal.epoch > 0) {
            expanded = collapseSignal.expanded
        }
    }

    val safeTag = remember(title) {
        title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(if (expanded) 8.dp else 0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    onClick = { expanded = !expanded },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("left_drawer_minimize_$safeTag"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Minimize $title" else "Expand $title",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun DrawerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = extra.mutedText,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun SocialLinkRow(
    url: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = url,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                textDecoration = TextDecoration.Underline,
            ),
            color = if (highlight) extra.profitSteady else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Default.OpenInNew,
            contentDescription = "Open $url",
            tint = if (highlight) extra.profitSteady else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp),
        )
    }
}

private fun safeOpenUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Safely ignore if no browser handler is installed
    }
}
