package com.yuhaofe.gammathemehub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuhaofe.gammathemehub.BuildConfig
import com.yuhaofe.gammathemehub.model.ConflictPolicy
import com.yuhaofe.gammathemehub.model.LayoutModePreference
import com.yuhaofe.gammathemehub.model.ResolvedDisplayMode
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

private val GAP_OPTIONS = listOf(0, 8, 16, 24)

@Composable
fun SettingsContent(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    dualScreen: Boolean,
    onOpenStorageSettings: () -> Unit,
) {
    var customDirDraft by remember { mutableStateOf("") }
    val topo = state.displayTopology
    val modeLabel = when (state.resolveDisplayMode()) {
        ResolvedDisplayMode.DUAL_HARDWARE -> "双物理屏双向触控"
        ResolvedDisplayMode.DUAL_STACK -> "DualStack 上下双屏"
        ResolvedDisplayMode.SINGLE -> "单屏模式"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
            .verticalScroll(rememberScrollState())
            .padding(if (dualScreen) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (dualScreen) 10.dp else 12.dp),
    ) {
        // 1. GammaOS Dual-Screen & Swap Card
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GammaOS 双屏与上下屏交换",
                    color = HubColors.Zinc100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                BadgePill(modeLabel, HubColors.Emerald950, HubColors.Emerald300)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = HubColors.Zinc950,
                border = BorderStroke(1.dp, HubColors.Zinc800),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = buildString {
                            append("检测到 ${topo.displayCount} 块屏幕 · 主屏 ${topo.primaryWidth}×${topo.primaryHeight}")
                            if (topo.hasSecondaryDisplay) {
                                append(" · 副屏 ${topo.secondaryWidth}×${topo.secondaryHeight}")
                                append(if (state.secondaryActivityAttached) "（已联动）" else "（就绪）")
                            }
                        },
                        color = HubColors.Zinc300,
                        fontSize = 11.sp,
                    )
                    Text(
                        text = if (state.settings.swapScreens) {
                            "当前分工：主/上屏操作 · 副/下屏预览（已交换）"
                        } else {
                            "当前分工：主/上屏预览 · 副/下屏操作（3DS 默认）"
                        },
                        color = HubColors.Zinc500,
                        fontSize = 11.sp,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Emerald600,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { store.toggleSwapScreens() },
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "⇄ 交换上下屏（零重启）",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc800,
                    modifier = Modifier.clickable {
                        store.refreshDisplayTopology()
                        store.showToast("已重新检测屏幕拓扑")
                    },
                ) {
                    Text(
                        text = "刷新屏幕",
                        color = HubColors.Zinc300,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            Text(text = "显示模式", color = HubColors.Zinc300, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            LayoutModePreference.entries.forEach { opt ->
                val active = state.settings.layoutMode == opt
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) HubColors.Emerald950.copy(alpha = 0.4f) else HubColors.Zinc950,
                    border = BorderStroke(1.dp, if (active) HubColors.Emerald500 else HubColors.Zinc800),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            store.updateSettings { it.copy(layoutMode = opt) }
                            store.showToast("已切换显示模式：${opt.label}")
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(text = opt.label, color = HubColors.Zinc100, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = opt.desc, color = HubColors.Zinc400, fontSize = 11.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "DualStack 中缝留白", color = HubColors.Zinc400, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GAP_OPTIONS.forEach { gap ->
                        val active = state.settings.screenGapDp == gap
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) HubColors.Emerald600 else HubColors.Zinc800,
                            modifier = Modifier.clickable {
                                store.updateSettings { it.copy(screenGapDp = gap) }
                            },
                        ) {
                            Text(
                                text = "${gap}dp",
                                color = if (active) Color.White else HubColors.Zinc300,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // 2. Android Storage Permission Card
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Android 存储权限", color = HubColors.Zinc100, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                BadgePill(
                    text = if (state.hasStoragePermission) "已授权" else "未授权",
                    bg = if (state.hasStoragePermission) HubColors.Emerald900 else HubColors.Amber950,
                    fg = if (state.hasStoragePermission) HubColors.Emerald300 else HubColors.Amber300,
                )
            }
            Text(
                text = if (state.hasStoragePermission) {
                    "已获得所有文件访问权限，可直接写入内置存储或 SD 卡的 Themes 目录。"
                } else {
                    "需要授予「所有文件访问权限」以直接写入内置存储或外置 SD 卡的 Themes 目录。"
                },
                color = HubColors.Zinc400,
                fontSize = 11.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.hasStoragePermission) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = HubColors.Emerald600,
                        modifier = Modifier.clickable { onOpenStorageSettings() },
                    ) {
                        Text(
                            text = "前往系统设置授权",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc800,
                    modifier = Modifier.clickable {
                        store.refreshStorageInfo()
                        store.showToast("已刷新存储与权限状态")
                    },
                ) {
                    Text(
                        text = "刷新状态",
                        color = HubColors.Zinc300,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // 3. Target Themes Directory Card
        SettingsCard {
            Text(text = "GammaOS 主题安装目录", color = HubColors.Zinc100, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "GammaOS 3DS Menu 扫描存储根目录下的 Themes/<名称>/body_LZ.bin：",
                color = HubColors.Zinc400,
                fontSize = 11.sp,
            )
            state.storageCandidates.forEach { cand ->
                val active = state.settings.themesDir == cand.path
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) HubColors.Emerald950.copy(alpha = 0.4f) else HubColors.Zinc950,
                    border = BorderStroke(1.dp, if (active) HubColors.Emerald500 else HubColors.Zinc800),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            store.updateSettings { it.copy(themesDir = cand.path) }
                            store.showToast("已切换目录到 ${cand.path}")
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = cand.label, color = HubColors.Zinc100, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (cand.writable) "可写入" else "需授权",
                                color = if (cand.writable) HubColors.Emerald400 else HubColors.Amber300,
                                fontSize = 11.sp,
                            )
                        }
                        Text(text = cand.path, color = HubColors.Zinc400, fontSize = 11.sp)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc950,
                    border = BorderStroke(1.dp, HubColors.Zinc700),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                        if (customDirDraft.isEmpty()) {
                            Text(text = state.settings.themesDir, color = HubColors.Zinc500, fontSize = 12.sp, maxLines = 1)
                        }
                        BasicTextField(
                            value = customDirDraft,
                            onValueChange = { customDirDraft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = HubColors.Zinc100, fontSize = 12.sp),
                            cursorBrush = SolidColor(HubColors.Emerald400),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc800,
                    modifier = Modifier.clickable {
                        val trimmed = customDirDraft.trim()
                        if (trimmed.isEmpty()) {
                            store.showToast("请输入自定义目录路径")
                        } else {
                            store.updateSettings { it.copy(themesDir = trimmed) }
                            customDirDraft = ""
                            store.showToast("已设置自定义目录：$trimmed")
                        }
                    },
                ) {
                    Text(
                        text = "应用",
                        color = HubColors.Zinc100,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }
        }

        // 4. Naming & Conflict Policy Card
        SettingsCard {
            Text(text = "命名与覆盖策略", color = HubColors.Zinc100, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = HubColors.Zinc950,
                border = BorderStroke(1.dp, HubColors.Zinc800),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        store.updateSettings { it.copy(appendRegionTag = !it.appendRegionTag) }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "目录名附带地区标签（[USA] / [EUR] / [JPN]）",
                            color = HubColors.Zinc100,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "保留中日文 Unicode 名称，自动区分多分区同名主题",
                            color = HubColors.Zinc400,
                            fontSize = 11.sp,
                        )
                    }
                    BadgePill(
                        text = if (state.settings.appendRegionTag) "开启" else "关闭",
                        bg = if (state.settings.appendRegionTag) HubColors.Emerald600 else HubColors.Zinc700,
                        fg = Color.White,
                    )
                }
            }

            ConflictPolicy.entries.forEach { opt ->
                val active = state.settings.conflictPolicy == opt
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) HubColors.Emerald950.copy(alpha = 0.4f) else HubColors.Zinc950,
                    border = BorderStroke(1.dp, if (active) HubColors.Emerald500 else HubColors.Zinc800),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { store.updateSettings { it.copy(conflictPolicy = opt) } },
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(text = opt.label, color = HubColors.Zinc100, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = opt.desc, color = HubColors.Zinc400, fontSize = 11.sp)
                    }
                }
            }
        }

        // 5. About
        SettingsCard {
            Text(
                text = "关于 Gamma Theme Hub v${BuildConfig.VERSION_NAME}",
                color = HubColors.Zinc100,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "包名：${BuildConfig.APPLICATION_ID} · 基于 Kotlin + Jetpack Compose（双 Activity 共享 StateFlow 双向触控）与纯 Rust 三级 CIA/NCCH/RomFS/ZIP 解包引擎构建。",
                color = HubColors.Zinc400,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HubColors.Zinc900,
        border = BorderStroke(1.dp, HubColors.Zinc800),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
