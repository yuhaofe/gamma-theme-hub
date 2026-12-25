package com.yuhaofe.gammathemehub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yuhaofe.gammathemehub.model.InstalledTheme
import com.yuhaofe.gammathemehub.model.formatBytes
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState
import java.io.File

@Composable
fun InstalledContent(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    dualScreen: Boolean,
) {
    var showImport by remember { mutableStateOf(false) }
    var localPath by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<InstalledTheme?>(null) }
    var pendingRename by remember { mutableStateOf<InstalledTheme?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        // Header bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (dualScreen) 10.dp else 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "已安装主题（${state.installedThemes.size}）",
                        color = HubColors.Zinc100,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = state.settings.themesDir,
                        color = HubColors.Zinc400,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Zinc800,
                        modifier = Modifier.clickable { showImport = !showImport },
                    ) {
                        Text(
                            text = "导入 CIA/ZIP",
                            color = HubColors.Emerald400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Zinc800,
                        modifier = Modifier.clickable { store.refreshInstalledThemes() },
                    ) {
                        Text(
                            text = "刷新",
                            color = HubColors.Zinc300,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (showImport) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HubColors.Zinc900,
                    border = BorderStroke(1.dp, HubColors.Zinc800),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "输入设备上的 .cia 或 .zip 路径，自动三级解包到 Themes 目录：",
                            color = HubColors.Zinc300,
                            fontSize = 11.sp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = HubColors.Zinc950,
                                border = BorderStroke(1.dp, HubColors.Zinc700),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    if (localPath.isEmpty()) {
                                        Text(
                                            text = "/storage/emulated/0/Download/theme.cia",
                                            color = HubColors.Zinc500,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = localPath,
                                        onValueChange = { localPath = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = HubColors.Zinc100, fontSize = 12.sp),
                                        cursorBrush = SolidColor(HubColors.Emerald400),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = HubColors.Emerald600,
                                modifier = Modifier.clickable { store.importLocalThemeFile(localPath) },
                            ) {
                                Text(
                                    text = "解包安装",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.installedThemes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.installedLoading) {
                        "正在扫描本地 Themes 目录…"
                    } else {
                        "还没有已安装的 3DS 主题\n在「hShop 主题」页下载，或点击右上角导入本地 .cia / .zip"
                    },
                    color = HubColors.Zinc400,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = if (dualScreen) 10.dp else 12.dp,
                    vertical = 4.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (dualScreen) 6.dp else 8.dp),
            ) {
                items(state.installedThemes, key = { it.folderName }) { item ->
                    val isFocused = dualScreen && state.focusedInstalledTheme?.folderName == item.folderName
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFocused) HubColors.Emerald950.copy(alpha = 0.45f) else HubColors.Zinc900,
                        border = BorderStroke(
                            1.dp,
                            if (isFocused) HubColors.Emerald500 else HubColors.Zinc800,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (dualScreen) store.focusInstalledTheme(item)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(if (dualScreen) 8.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (item.hasPreview && !item.previewPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = File(item.previewPath),
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(if (dualScreen) 44.dp else 52.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(HubColors.Zinc800),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.displayName,
                                    color = if (isFocused) HubColors.Emerald300 else HubColors.Zinc100,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "目录：${item.folderName}",
                                    color = HubColors.Zinc400,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    BadgePill(formatBytes(item.totalBytes), HubColors.Zinc800, HubColors.Zinc300)
                                    if (item.hasBgm) BadgePill("BGM", HubColors.Indigo950, HubColors.Indigo300)
                                    if (item.hasSmdh) BadgePill("SMDH", HubColors.Emerald950, HubColors.Emerald300)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = HubColors.Zinc800,
                                    modifier = Modifier.clickable {
                                        pendingRename = item
                                        renameDraft = item.folderName
                                    },
                                ) {
                                    Text(
                                        text = "重命名",
                                        color = HubColors.Zinc300,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = HubColors.Red950,
                                    modifier = Modifier.clickable { pendingDelete = item },
                                ) {
                                    Text(
                                        text = "删除",
                                        color = HubColors.Red300,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = HubColors.Zinc900,
            title = { Text("确认删除主题？", color = HubColors.Zinc100, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "将永久删除目录 Themes/${target.folderName} 及其内部主题文件。",
                    color = HubColors.Zinc300,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val folder = target.folderName
                    pendingDelete = null
                    store.deleteInstalledTheme(folder)
                }) {
                    Text("删除", color = HubColors.Red300, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = HubColors.Zinc400)
                }
            },
        )
    }

    // Rename Dialog
    pendingRename?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            containerColor = HubColors.Zinc900,
            title = { Text("重命名主题目录", color = HubColors.Zinc100, fontWeight = FontWeight.Bold) },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc950,
                    border = BorderStroke(1.dp, HubColors.Zinc700),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BasicTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = HubColors.Zinc100, fontSize = 14.sp),
                        cursorBrush = SolidColor(HubColors.Emerald400),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val oldName = target.folderName
                    val next = renameDraft
                    pendingRename = null
                    store.renameInstalledTheme(oldName, next)
                }) {
                    Text("确认", color = HubColors.Emerald400, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) {
                    Text("取消", color = HubColors.Zinc400)
                }
            },
        )
    }
}
