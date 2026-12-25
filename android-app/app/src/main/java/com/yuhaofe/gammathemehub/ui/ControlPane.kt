package com.yuhaofe.gammathemehub.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuhaofe.gammathemehub.model.AppTab
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

@Composable
fun ControlPane(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    isDualScreen: Boolean,
    roleLabel: String,
    onOpenStorageSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            if (isDualScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HubColors.Zinc900)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Gamma Theme Hub",
                            color = HubColors.Zinc100,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(7.dp))
                        BadgePill(
                            text = roleLabel,
                            bg = HubColors.Zinc800,
                            fg = HubColors.Emerald400,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Zinc800,
                        border = BorderStroke(1.dp, HubColors.Zinc700),
                        modifier = Modifier.clickable { store.toggleSwapScreens() },
                    ) {
                        Text(
                            text = "⇄ 交换",
                            color = HubColors.Zinc100,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HubColors.Zinc900)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gamma Theme Hub",
                            color = HubColors.Zinc100,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "GammaOS 3DS 主题下载与解包工具",
                            color = HubColors.Zinc400,
                            fontSize = 11.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = HubColors.Zinc800,
                            border = BorderStroke(1.dp, HubColors.Zinc700),
                            modifier = Modifier.clickable { store.toggleSwapScreens() },
                        ) {
                            Text(
                                text = "双屏模式",
                                color = HubColors.Zinc100,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = HubColors.Emerald950,
                            border = BorderStroke(1.dp, HubColors.Emerald800),
                        ) {
                            Text(
                                text = "hShop",
                                color = HubColors.Emerald400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HubColors.Zinc800)
            )

            // Main tab body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.activeTab) {
                    AppTab.BROWSE -> BrowseContent(
                        store = store,
                        state = state,
                        dualScreen = isDualScreen,
                    )
                    AppTab.INSTALLED -> InstalledContent(
                        store = store,
                        state = state,
                        dualScreen = isDualScreen,
                    )
                    AppTab.SETTINGS -> SettingsContent(
                        store = store,
                        state = state,
                        dualScreen = isDualScreen,
                        onOpenStorageSettings = onOpenStorageSettings,
                    )
                }
            }

            // Progress banner
            TaskBanner(store = store, progress = state.taskProgress)

            // Bottom Navigation Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HubColors.Zinc800)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HubColors.Zinc900)
                    .padding(horizontal = 8.dp, vertical = if (isDualScreen) 6.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = state.activeTab == tab
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { store.selectTab(tab) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) HubColors.Emerald600.copy(alpha = 0.22f) else HubColors.Zinc900,
                        border = if (selected) BorderStroke(1.dp, HubColors.Emerald600.copy(alpha = 0.6f)) else null,
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = if (isDualScreen) 7.dp else 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) HubColors.Emerald400 else HubColors.Zinc400,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Overlays scoped cleanly to ControlPane so they appear on the interactive screen
        // without covering PreviewPane on the opposite screen!
        WebViewDownloadOverlay(store = store, state = state)
        ConflictDialogOverlay(store = store, state = state)
    }
}
