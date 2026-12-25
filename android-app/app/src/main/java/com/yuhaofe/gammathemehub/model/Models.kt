package com.yuhaofe.gammathemehub.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class RegionSlug(val slug: String, val label: String) {
    NORTH_AMERICA("north-america", "美版 USA"),
    EUROPE("europe", "欧版 EUR"),
    JAPAN("japan", "日版 JPN"),
}

enum class SortField(val value: String, val label: String) {
    DOWNLOADS("downloads", "热门"),
    ADDED_DATE("added_date", "最新"),
    NAME("name", "名称"),
    SIZE("size", "体积"),
}

enum class ConflictPolicy(val value: String, val label: String, val desc: String) {
    ASK("ask", "每次询问（推荐）", "遇到同名目录时弹窗选择覆盖或保留两者"),
    OVERWRITE("overwrite", "自动覆盖", "直接替换已存在的同名主题目录"),
    KEEP_BOTH("keep_both", "自动保留两者", "自动追加 (2) 后缀避免覆盖原主题"),
}

enum class AppTab(val label: String) {
    BROWSE("hShop 主题"),
    INSTALLED("已安装"),
    SETTINGS("设置"),
}

enum class LayoutModePreference(val value: String, val label: String, val desc: String) {
    AUTO("auto", "自动适配（推荐）", "双物理屏自动启用双 Activity 双向触控；RG DS DualStack 长屏自动上下分屏"),
    DUAL_STACK("dual", "强制上下双屏（DualStack）", "将当前窗口上下 50/50 分割为「预览展示屏」与「触控操作屏」"),
    SINGLE("single", "单屏模式", "传统单屏浏览 → 详情页切换布局，关闭副屏 Activity"),
}

enum class ResolvedDisplayMode {
    DUAL_HARDWARE,
    DUAL_STACK,
    SINGLE,
}

@Serializable
data class ThemeSummary(
    val id: Int,
    val source: String = "hshop",
    val title: String,
    val region: String = "",
    val regionTag: String = "",
    val titleId: String = "",
    val sizeDisplay: String = "",
    val productCode: String = "",
    val isInstaller: Boolean = false,
    val iconUrl: String = "",
    val previewUrl: String = "",
    val pageUrl: String = "",
)

@Serializable
data class ThemePage(
    val items: List<ThemeSummary> = emptyList(),
    val offset: Int = 0,
    val count: Int = 25,
    val hasMore: Boolean = false,
)

@Serializable
data class ThemeDetail(
    val summary: ThemeSummary,
    val downloads: Long? = null,
    val version: String? = null,
    val description: String? = null,
)

@Serializable
data class TaskProgress(
    val active: Boolean = false,
    val stage: String = "idle",
    val themeId: Int? = null,
    val themeTitle: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val message: String = "",
)

@Serializable
data class InstallOutcomeDto(
    val status: String,
    @SerialName("folder_name") val folderName: String? = null,
    @SerialName("folder_path") val folderPath: String? = null,
    @SerialName("existing_folder_name") val existingFolderName: String? = null,
    @SerialName("existing_path") val existingPath: String? = null,
    @SerialName("suggested_alt_name") val suggestedAltName: String? = null,
    @SerialName("staged_dir") val stagedDir: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("has_bgm") val hasBgm: Boolean = false,
    @SerialName("has_smdh") val hasSmdh: Boolean = false,
)

@Serializable
data class InstalledTheme(
    val folderName: String,
    val folderPath: String,
    val displayName: String,
    val author: String? = null,
    val hasBgm: Boolean = false,
    val hasSmdh: Boolean = false,
    val hasPreview: Boolean = false,
    val previewPath: String? = null,
    val totalBytes: Long = 0L,
)

@Serializable
data class StorageCandidate(
    val label: String,
    val path: String,
    val isSdCard: Boolean = false,
    val exists: Boolean = false,
    val writable: Boolean = false,
)

@Serializable
data class StorageCandidatesPayload(
    val defaultDir: String = "/storage/emulated/0/Themes",
    val candidates: List<StorageCandidate> = emptyList(),
)

data class ConflictPromptState(
    val existingFolderName: String,
    val existingPath: String,
    val suggestedAltName: String,
    val stagedDir: String,
    val displayName: String,
)

data class AppSettings(
    val themesDir: String = "/storage/emulated/0/Themes",
    val appendRegionTag: Boolean = true,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.ASK,
    val layoutMode: LayoutModePreference = LayoutModePreference.AUTO,
    val swapScreens: Boolean = false,
    val screenGapDp: Int = 0,
)

data class DisplayTopology(
    val displayCount: Int = 1,
    val hasSecondaryDisplay: Boolean = false,
    val isDualStackWindow: Boolean = false,
    val primaryDisplayId: Int = 0,
    val primaryWidth: Int = 0,
    val primaryHeight: Int = 0,
    val secondaryDisplayId: Int = -1,
    val secondaryWidth: Int = 0,
    val secondaryHeight: Int = 0,
    val secondaryName: String = "",
    val deviceModel: String = "",
)

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    if (bytes < 1024L * 1024L) return String.format("%.1f KiB", bytes / 1024.0)
    return String.format("%.2f MiB", bytes / (1024.0 * 1024.0))
}
