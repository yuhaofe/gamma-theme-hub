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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

@Composable
fun DetailContent(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    modifier: Modifier = Modifier,
) {
    val item = state.selectedSingleTheme ?: return
    val detail = state.selectedSingleDetail
    val display = detail?.summary ?: item

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HubColors.Zinc900)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = HubColors.Zinc800,
                modifier = Modifier.clickable { store.closeSingleDetail() },
            ) {
                Text(
                    text = "← 返回",
                    color = HubColors.Zinc100,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Text(
                text = display.title,
                color = HubColors.Zinc100,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HubColors.Zinc800)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 3DS Preview card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HubColors.Zinc900,
                border = BorderStroke(1.dp, HubColors.Zinc800),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "3DS 上下屏主题预览",
                        color = HubColors.Zinc400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    AsyncImage(
                        model = display.previewUrl,
                        contentDescription = display.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(HubColors.Zinc950),
                    )
                }
            }

            // Metadata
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AsyncImage(
                            model = display.iconUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(HubColors.Zinc800),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = display.title,
                                color = HubColors.Zinc100,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                BadgePill(display.regionTag, HubColors.Emerald900, HubColors.Emerald300)
                                Text(text = "hShop #${display.id}", color = HubColors.Zinc400, fontSize = 12.sp)
                                if (detail?.downloads != null) {
                                    Text(
                                        text = "· ${detail.downloads} 次下载",
                                        color = HubColors.Zinc400,
                                        fontSize = 12.sp,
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

                    MetaRow("体积", display.sizeDisplay.ifEmpty { if (state.detailLoading) "加载中…" else "未知" })
                    MetaRow("Title ID", display.titleId.ifEmpty { "—" })
                    MetaRow("Product Code", display.productCode.ifEmpty { "CTR-N-THEME" })
                    MetaRow("目标目录", state.settings.themesDir, valueColor = HubColors.Emerald400)
                }
            }

            if (!state.hasStoragePermission) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HubColors.Amber950.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, HubColors.Amber800),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "提示：尚未授予「所有文件访问权限」，安装写入 Themes 目录前请先在「设置」页开启权限。",
                        color = HubColors.Amber300,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = HubColors.Emerald600,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { store.openWebViewDownload(display) },
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "下载并自动解包安装",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Text(
                text = "将弹出 hShop 官方页面完成验证，验证后自动流式下载并执行 CIA → NCCH → RomFS → ZIP 三级解包。完成后请在 GammaOS「Settings › Theme Settings › 3DS Theme」启用。",
                color = HubColors.Zinc500,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        TaskBanner(store = store, progress = state.taskProgress)
    }
}

@Composable
private fun MetaRow(label: String, value: String, valueColor: Color = HubColors.Zinc300) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = HubColors.Zinc400, fontSize = 12.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
