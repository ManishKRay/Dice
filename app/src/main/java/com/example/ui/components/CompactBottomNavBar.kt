package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DiceTab

/**
 * Compact bottom navigation bar supporting all 8 tabs:
 * Manual, Auto, Bot, Script, Strategy, Tools, Verify, History.
 * Automatically uses smooth horizontal scroll on narrow screens when all tabs
 * are visible so every touch target remains >= 48dp and labels never clip.
 */
@Composable
fun CompactBottomNavBar(
    selectedTab: DiceTab,
    hiddenTabs: Set<String>,
    onSelectTab: (DiceTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleTabs = DiceTab.entries.filter { tab ->
        !hiddenTabs.contains(tab.id)
    }.ifEmpty { listOf(DiceTab.MANUAL) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val minItemWidth = 50.dp
                val needsScroll = (maxWidth - 4.dp) < (minItemWidth * visibleTabs.size)
                val scrollState = rememberScrollState()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (needsScroll) Modifier.horizontalScroll(scrollState) else Modifier)
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = if (needsScroll) Arrangement.spacedBy(2.dp) else Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    visibleTabs.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val pillBg = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }

                        Column(
                            modifier = Modifier
                                .then(if (needsScroll) Modifier.width(54.dp) else Modifier.weight(1f))
                                .height(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(pillBg)
                                .clickable { onSelectTab(tab) }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .testTag("bottom_tab_${tab.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = iconForTab(tab, isSelected),
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (!needsScroll && visibleTabs.size >= 7) 9.sp else 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive side Navigation Rail used on tablets, foldables, and landscape windows (>= 600.dp).
 */
@Composable
fun AdaptiveNavigationRail(
    selectedTab: DiceTab,
    hiddenTabs: Set<String>,
    onSelectTab: (DiceTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleTabs = DiceTab.entries.filter { tab ->
        !hiddenTabs.contains(tab.id)
    }.ifEmpty { listOf(DiceTab.MANUAL) }

    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                visibleTabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val pillBg = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pillBg)
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("rail_tab_${tab.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = iconForTab(tab, isSelected),
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
            VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

private fun iconForTab(tab: DiceTab, selected: Boolean): ImageVector {
    return when (tab) {
        DiceTab.MANUAL -> if (selected) Icons.Filled.Casino else Icons.Outlined.Casino
        DiceTab.AUTO -> if (selected) Icons.Filled.AutoMode else Icons.Outlined.AutoMode
        DiceTab.BOT -> if (selected) Icons.Filled.SmartToy else Icons.Outlined.SmartToy
        DiceTab.SCRIPT -> if (selected) Icons.Filled.Code else Icons.Outlined.Code
        DiceTab.STRATEGY -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
        DiceTab.GAPS -> if (selected) Icons.Filled.Leaderboard else Icons.Outlined.Leaderboard
        DiceTab.GOAL -> if (selected) Icons.Filled.Flag else Icons.Outlined.Flag
        DiceTab.VERIFY -> if (selected) Icons.Filled.VerifiedUser else Icons.Outlined.VerifiedUser
        DiceTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
    }
}
