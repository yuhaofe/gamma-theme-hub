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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yuhaofe.gammathemehub.model.RegionSlug
import com.yuhaofe.gammathemehub.model.SortField
import com.yuhaofe.gammathemehub.model.ThemeSummary
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

@Composable
fun BrowseContent(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    dualScreen: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        // Search + Filters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (dualScreen) 10.dp else 12.dp,
                    vertical = if (dualScreen) 6.dp else 10.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (dualScreen) 6.dp else 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc900,
                    border = BorderStroke(1.dp, HubColors.Zinc800),
                ) {
                    Box(
                        modifier = Modifier.padding(
                            horizontal = 10.dp,
                            vertical = if (dualScreen) 8.dp else 10.dp,
                        )
                    ) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "搜索 hShop 3DS 主题（支持英文/日文）…",
                                color = HubColors.Zinc500,
                                fontSize = if (dualScreen) 12.sp else 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = { store.setSearchQuery(it) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = HubColors.Zinc100,
                                fontSize = if (dualScreen) 12.sp else 13.sp,
                            ),
                            cursorBrush = SolidColor(HubColors.Emerald400),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { store.submitSearch() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Emerald600,
                    modifier = Modifier.clickable { store.submitSearch() },
                ) {
                    Text(
                        text = "搜索",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(
                            horizontal = if (dualScreen) 12.dp else 14.dp,
                            vertical = if (dualScreen) 8.dp else 10.dp,
                        ),
                    )
                }

                if (state.submittedQuery.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = HubColors.Zinc800,
                        modifier = Modifier.clickable { store.resetSearch() },
                    ) {
                        Text(
                            text = "重置",
                            color = HubColors.Zinc300,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Region pills & sort chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    RegionSlug.entries.forEach { reg ->
                        val active = state.region == reg
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) HubColors.Emerald600 else HubColors.Zinc900,
                            border = if (active) null else BorderStroke(1.dp, HubColors.Zinc800),
                            modifier = Modifier.clickable { store.setRegion(reg) },
                        ) {
                            Text(
                                text = reg.label,
                                color = if (active) Color.White else HubColors.Zinc300,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (state.submittedQuery.isEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        SortField.entries.forEach { s ->
                            val active = state.sortBy == s
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (active) HubColors.Zinc800 else Color.Transparent,
                                modifier = Modifier.clickable { store.setSortBy(s) },
                            ) {
                                Text(
                                    text = s.label,
                                    color = if (active) HubColors.Emerald400 else HubColors.Zinc500,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error Banner
        if (state.browseError != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                color = HubColors.Red950.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, HubColors.Red800),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "加载失败：${state.browseError}",
                        color = HubColors.Red300,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Red800,
                        modifier = Modifier.clickable { store.loadBrowsePage(reset = true) },
                    ) {
                        Text(
                            text = "重试",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // Theme list
        if (state.browseItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.browseLoading) "正在从 hShop 加载主题列表…" else "暂无匹配的 3DS 主题",
                    color = HubColors.Zinc400,
                    fontSize = 13.sp,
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
                items(state.browseItems, key = { it.id }) { item ->
                    val isFocused = dualScreen && state.focusedBrowseTheme?.id == item.id
                    val installed = isLikelyInstalled(item, state)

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
                                if (dualScreen) {
                                    store.focusBrowseTheme(item)
                                } else {
                                    store.openSingleDetail(item)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(if (dualScreen) 8.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = item.iconUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(if (dualScreen) 42.dp else 48.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(HubColors.Zinc800),
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    color = if (isFocused) HubColors.Emerald300 else HubColors.Zinc100,
                                    fontSize = 13.sp,
                                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    BadgePill(item.regionTag, HubColors.Zinc800, HubColors.Emerald400)
                                    Text(
                                        text = item.sizeDisplay.ifEmpty { "CIA" },
                                        color = HubColors.Zinc400,
                                        fontSize = 11.sp,
                                    )
                                    Text(
                                        text = "#${item.id}",
                                        color = HubColors.Zinc500,
                                        fontSize = 11.sp,
                                    )
                                    if (installed) {
                                        BadgePill("已安装", HubColors.Emerald900, HubColors.Emerald300)
                                    }
                                }
                            }

                            if (dualScreen) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isFocused) HubColors.Emerald600 else HubColors.Zinc800,
                                    modifier = Modifier.clickable {
                                        store.openWebViewDownload(item)
                                    },
                                ) {
                                    Text(
                                        text = "下载",
                                        color = if (isFocused) Color.White else HubColors.Zinc300,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            } else {
                                Text(text = "›", color = HubColors.Zinc500, fontSize = 18.sp)
                            }
                        }
                    }
                }

                if (state.browseHasMore) {
                    item(key = "load_more_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = HubColors.Zinc900,
                                border = BorderStroke(1.dp, HubColors.Zinc700),
                                modifier = Modifier.clickable { store.loadBrowsePage(reset = false) },
                            ) {
                                Text(
                                    text = if (state.browseLoading) "正在加载更多…" else "加载下一页",
                                    color = HubColors.Emerald400,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun isLikelyInstalled(item: ThemeSummary, state: ThemeHubUiState): Boolean {
    val target = item.title.lowercase()
    return state.installedThemes.any {
        it.displayName.lowercase().contains(target) || it.folderName.lowercase().contains(target)
    }
}
