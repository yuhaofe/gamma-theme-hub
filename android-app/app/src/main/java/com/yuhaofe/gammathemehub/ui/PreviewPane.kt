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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yuhaofe.gammathemehub.model.AppTab
import com.yuhaofe.gammathemehub.model.formatBytes
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState
import java.io.File

/**
 * Interactive 3DS-style Display Screen pane.
 * Supports full direct touch controls (Prev/Next theme, Download CTA, Swap Top/Bottom Screens)
 * whether rendered in DualStack split or on a separate physical Android Display Activity!
 */
@Composable
fun PreviewPane(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    roleLabel: String,
    oppositeSideName: String,
    showToastOverlay: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Slim 3DS-style HUD bar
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
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(HubColors.Emerald400)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = roleLabel,
                        color = HubColors.Emerald400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    val ctxText = when {
                        state.webViewTarget != null -> "· 验证下载中"
                        state.activeTab == AppTab.BROWSE -> "· hShop 3DS 预览"
                        state.activeTab == AppTab.INSTALLED -> "· 已安装主题预览"
                        else -> "· 双屏布局状态"
                    }
                    Text(
                        text = ctxText,
                        color = HubColors.Zinc500,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                        text = "⇄ 交换上下屏",
                        color = HubColors.Zinc100,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HubColors.Zinc800)
            )

            // Body synced live with shared ThemeHubStore
            when {
                state.webViewTarget != null -> {
                    val target = state.webViewTarget
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = HubColors.Zinc900,
                            border = BorderStroke(1.dp, HubColors.Emerald800),
                        ) {
                            AsyncImage(
                                model = target.previewUrl,
                                contentDescription = target.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = HubColors.Emerald950.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, HubColors.Emerald800),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "正在验证下载：${target.title}",
                                    color = HubColors.Emerald300,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "请在${oppositeSideName}完成 Cloudflare 人机验证，通过后自动流式下载并执行三级解包。",
                                    color = HubColors.Zinc300,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }

                state.activeTab == AppTab.BROWSE -> {
                    val focused = state.focusedBrowseTheme
                    if (focused != null) {
                        val detail = state.focusedBrowseDetail
                        val display = detail?.summary ?: focused
                        val prog = state.taskProgress
                        val isDownloadingThis = prog.active && prog.themeId == display.id
                        val fraction = when {
                            prog.stage == "downloading" && prog.totalBytes != null && prog.totalBytes > 0 ->
                                (prog.downloadedBytes.toFloat() / prog.totalBytes.toFloat()).coerceIn(0.05f, 1f)
                            prog.stage == "unpacking" -> 0.85f
                            prog.stage == "installing" -> 0.95f
                            else -> 0.15f
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Full-bleed 3DS top+bottom theme artwork
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = HubColors.Zinc900,
                                border = BorderStroke(1.dp, HubColors.Zinc800),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = display.previewUrl,
                                        contentDescription = display.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                    )
                                    // Touch Prev / Next controls directly on the Preview Screen!
                                    if (state.browseItems.size > 1) {
                                        Surface(
                                            shape = CircleShape,
                                            color = HubColors.Zinc950.copy(alpha = 0.72f),
                                            border = BorderStroke(1.dp, HubColors.Zinc700),
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 8.dp)
                                                .clickable { store.moveFocus(-1) },
                                        ) {
                                            Text(
                                                text = "◀",
                                                color = HubColors.Zinc100,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = HubColors.Zinc950.copy(alpha = 0.72f),
                                            border = BorderStroke(1.dp, HubColors.Zinc700),
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 8.dp)
                                                .clickable { store.moveFocus(1) },
                                        ) {
                                            Text(
                                                text = "▶",
                                                color = HubColors.Zinc100,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // Interactive metadata + Download CTA bar
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = HubColors.Zinc900,
                                border = BorderStroke(1.dp, HubColors.Zinc800),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AsyncImage(
                                            model = display.iconUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(HubColors.Zinc800),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = display.title,
                                                color = HubColors.Zinc100,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                BadgePill(
                                                    text = display.regionTag,
                                                    bg = HubColors.Emerald900,
                                                    fg = HubColors.Emerald300,
                                                )
                                                Text(
                                                    text = display.sizeDisplay.ifEmpty { "CIA" },
                                                    color = HubColors.Zinc400,
                                                    fontSize = 11.sp,
                                                )
                                                Text(
                                                    text = "#${display.id}",
                                                    color = HubColors.Zinc500,
                                                    fontSize = 11.sp,
                                                )
                                                if (detail?.downloads != null) {
                                                    Text(
                                                        text = "· ${detail.downloads} 下载",
                                                        color = HubColors.Zinc400,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = HubColors.Emerald600,
                                            modifier = Modifier.clickable {
                                                store.openWebViewDownload(display)
                                            },
                                        ) {
                                            Text(
                                                text = "下载安装",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            )
                                        }
                                    }

                                    if (isDownloadingThis) {
                                        val statusText = if (prog.stage == "downloading" && prog.totalBytes != null) {
                                            "下载中 ${formatBytes(prog.downloadedBytes)} / ${formatBytes(prog.totalBytes)}"
                                        } else {
                                            prog.message
                                        }
                                        Text(
                                            text = statusText,
                                            color = HubColors.Emerald400,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            color = HubColors.Emerald500,
                                            trackColor = HubColors.Zinc800,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Gamma Theme Hub",
                                    color = HubColors.Zinc100,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "在${oppositeSideName}点选任意 hShop 3DS 主题，即可在此实时查看大图预览（支持双屏触摸操作与手柄快捷键）",
                                    color = HubColors.Zinc400,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                state.activeTab == AppTab.INSTALLED -> {
                    val inst = state.focusedInstalledTheme
                    if (inst != null) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = HubColors.Zinc900,
                                border = BorderStroke(1.dp, HubColors.Zinc800),
                            ) {
                                if (inst.hasPreview && !inst.previewPath.isNullOrBlank()) {
                                    AsyncImage(
                                        model = File(inst.previewPath),
                                        contentDescription = inst.displayName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${inst.displayName}\n（该目录未含 preview.png，但已包含 GammaOS 所需 body_LZ.bin）",
                                            color = HubColors.Zinc400,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = HubColors.Zinc900,
                                border = BorderStroke(1.dp, HubColors.Zinc800),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = inst.displayName,
                                            color = HubColors.Zinc100,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        BadgePill(
                                            text = formatBytes(inst.totalBytes),
                                            bg = HubColors.Zinc800,
                                            fg = HubColors.Zinc300,
                                        )
                                        if (inst.hasBgm) {
                                            BadgePill("BGM", HubColors.Indigo950, HubColors.Indigo300)
                                        }
                                        if (inst.hasSmdh) {
                                            BadgePill("SMDH", HubColors.Emerald950, HubColors.Emerald300)
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append("目录：Themes/${inst.folderName}")
                                            if (!inst.author.isNullOrBlank()) append(" · 作者：${inst.author}")
                                        },
                                        color = HubColors.Zinc400,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "本地已安装主题预览\n目录：${state.settings.themesDir}",
                                color = HubColors.Zinc400,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                else -> {
                    // Settings tab: live visual topology diagram
                    val swapped = state.settings.swapScreens
                    val topo = state.displayTopology
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = HubColors.Zinc900,
                            border = BorderStroke(1.dp, HubColors.Zinc800),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "GammaOS 双屏双向触控拓扑",
                                        color = HubColors.Zinc100,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    BadgePill(
                                        text = "${topo.displayCount} 块屏幕",
                                        bg = HubColors.Emerald950,
                                        fg = HubColors.Emerald300,
                                    )
                                }

                                ScreenSlotRow(
                                    label = if (topo.hasSecondaryDisplay) "主物理屏 #${topo.primaryDisplayId}" else "上屏（Top）",
                                    role = if (swapped) "触控操作与列表" else "3DS 主题大图预览（可触摸）",
                                    highlighted = !swapped,
                                )
                                ScreenSlotRow(
                                    label = if (topo.hasSecondaryDisplay) "副物理屏 #${topo.secondaryDisplayId}" else "下屏（Bottom）",
                                    role = if (swapped) "3DS 主题大图预览（可触摸）" else "触控操作与列表",
                                    highlighted = swapped,
                                )

                                Text(
                                    text = "手柄快捷键：D-Pad 上下预览 · A 下载 · X 交换上下屏 · L1/R1 切区",
                                    color = HubColors.Emerald400,
                                    fontSize = 11.sp,
                                )
                                Text(
                                    text = "包名：com.yuhaofe.gammathemehub · 设备：${topo.deviceModel.ifEmpty { "GammaOS" }}",
                                    color = HubColors.Zinc400,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showToastOverlay) {
            ToastOverlay(
                message = state.toastMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun ScreenSlotRow(label: String, role: String, highlighted: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) HubColors.Emerald950.copy(alpha = 0.55f) else HubColors.Zinc950,
        border = BorderStroke(1.dp, if (highlighted) HubColors.Emerald600 else HubColors.Zinc700),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, color = HubColors.Zinc200Color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = role,
                color = if (highlighted) HubColors.Emerald300 else HubColors.Zinc300,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val HubColors.Zinc200Color: Color
    get() = Color(0xFFE4E4E7)

@Composable
fun BadgePill(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
