package com.yuhaofe.gammathemehub.state

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import com.yuhaofe.gammathemehub.model.AppSettings
import com.yuhaofe.gammathemehub.model.AppTab
import com.yuhaofe.gammathemehub.model.ConflictPolicy
import com.yuhaofe.gammathemehub.model.ConflictPromptState
import com.yuhaofe.gammathemehub.model.DisplayTopology
import com.yuhaofe.gammathemehub.model.InstallOutcomeDto
import com.yuhaofe.gammathemehub.model.InstalledTheme
import com.yuhaofe.gammathemehub.model.LayoutModePreference
import com.yuhaofe.gammathemehub.model.RegionSlug
import com.yuhaofe.gammathemehub.model.ResolvedDisplayMode
import com.yuhaofe.gammathemehub.model.SortField
import com.yuhaofe.gammathemehub.model.StorageCandidate
import com.yuhaofe.gammathemehub.model.TaskProgress
import com.yuhaofe.gammathemehub.model.ThemeDetail
import com.yuhaofe.gammathemehub.model.ThemeSummary
import com.yuhaofe.gammathemehub.nativebridge.RustBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ThemeHubUiState(
    val activeTab: AppTab = AppTab.BROWSE,
    // Single-screen detail route
    val selectedSingleTheme: ThemeSummary? = null,
    val selectedSingleDetail: ThemeDetail? = null,
    // Dual-screen live focused preview items (synced instantaneously across both Activities!)
    val focusedBrowseTheme: ThemeSummary? = null,
    val focusedBrowseDetail: ThemeDetail? = null,
    val focusedInstalledTheme: InstalledTheme? = null,
    val detailLoading: Boolean = false,
    // Browse & search
    val region: RegionSlug = RegionSlug.NORTH_AMERICA,
    val sortBy: SortField = SortField.DOWNLOADS,
    val searchQuery: String = "",
    val submittedQuery: String = "",
    val browseItems: List<ThemeSummary> = emptyList(),
    val browseOffset: Int = 0,
    val browseHasMore: Boolean = false,
    val browseLoading: Boolean = false,
    val browseError: String? = null,
    // Installed & storage
    val hasStoragePermission: Boolean = true,
    val storageCandidates: List<StorageCandidate> = emptyList(),
    val installedThemes: List<InstalledTheme> = emptyList(),
    val installedLoading: Boolean = false,
    // Settings & dual-screen state
    val settings: AppSettings = AppSettings(),
    val displayTopology: DisplayTopology = DisplayTopology(),
    val secondaryActivityAttached: Boolean = false,
    // Overlays & tasks
    val webViewTarget: ThemeSummary? = null,
    val taskProgress: TaskProgress = TaskProgress(),
    val conflictPrompt: ConflictPromptState? = null,
    val toastMessage: String? = null,
) {
    fun resolveDisplayMode(windowWidthPx: Int = 0, windowHeightPx: Int = 0): ResolvedDisplayMode {
        return when (settings.layoutMode) {
            LayoutModePreference.SINGLE -> ResolvedDisplayMode.SINGLE
            LayoutModePreference.DUAL_STACK -> ResolvedDisplayMode.DUAL_STACK
            LayoutModePreference.AUTO -> {
                if (displayTopology.hasSecondaryDisplay && secondaryActivityAttached) {
                    ResolvedDisplayMode.DUAL_HARDWARE
                } else if (displayTopology.isDualStackWindow) {
                    ResolvedDisplayMode.DUAL_STACK
                } else if (windowWidthPx > 0 && windowHeightPx > 0) {
                    val ratio = windowHeightPx.toFloat() / windowWidthPx.toFloat()
                    if (ratio in 1.05f..1.78f) ResolvedDisplayMode.DUAL_STACK
                    else ResolvedDisplayMode.SINGLE
                } else {
                    ResolvedDisplayMode.SINGLE
                }
            }
        }
    }
}

/**
 * Process-wide singleton store shared directly by BOTH [MainActivity] and [SecondaryActivity].
 * Because both physical screens subscribe to this same [StateFlow], screen swapping and
 * cross-screen touch interaction happen in a single Compose recomposition frame with zero IPC lag.
 */
class ThemeHubStore(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("gamma_theme_hub_prefs", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(ThemeHubUiState())
    val state: StateFlow<ThemeHubUiState> = _state.asStateFlow()

    private var toastJob: Job? = null
    private var progressJob: Job? = null
    private var detailJob: Job? = null
    private var initialized = false

    private val displayManager = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplayTopology()
        override fun onDisplayRemoved(displayId: Int) = refreshDisplayTopology()
        override fun onDisplayChanged(displayId: Int) = refreshDisplayTopology()
    }

    fun initIfNeeded() {
        if (initialized) return
        initialized = true
        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        loadPersistedSettings()
        refreshStorageInfo()
        refreshDisplayTopology()
        refreshInstalledThemes()
        loadBrowsePage(reset = true)
    }

    fun setSecondaryAttached(attached: Boolean) {
        _state.update { it.copy(secondaryActivityAttached = attached) }
    }

    private fun loadPersistedSettings() {
        val candidates = RustBridge.storageCandidates()
        val savedDir = prefs.getString("themesDir", null) ?: candidates.defaultDir
        val appendTag = prefs.getBoolean("appendRegionTag", true)
        val policyVal = prefs.getString("conflictPolicy", ConflictPolicy.ASK.value)
        val layoutVal = prefs.getString("layoutMode", LayoutModePreference.AUTO.value)
        val swap = prefs.getBoolean("swapScreens", false)
        val gap = prefs.getInt("screenGapDp", 0)

        val policy = ConflictPolicy.entries.firstOrNull { it.value == policyVal } ?: ConflictPolicy.ASK
        val layout = LayoutModePreference.entries.firstOrNull { it.value == layoutVal }
            ?: LayoutModePreference.AUTO

        _state.update {
            it.copy(
                storageCandidates = candidates.candidates,
                settings = AppSettings(
                    themesDir = savedDir,
                    appendRegionTag = appendTag,
                    conflictPolicy = policy,
                    layoutMode = layout,
                    swapScreens = swap,
                    screenGapDp = gap,
                )
            )
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val prev = _state.value.settings
        val next = transform(prev)
        _state.update { it.copy(settings = next) }
        prefs.edit()
            .putString("themesDir", next.themesDir)
            .putBoolean("appendRegionTag", next.appendRegionTag)
            .putString("conflictPolicy", next.conflictPolicy.value)
            .putString("layoutMode", next.layoutMode.value)
            .putBoolean("swapScreens", next.swapScreens)
            .putInt("screenGapDp", next.screenGapDp)
            .apply()

        if (prev.themesDir != next.themesDir) {
            refreshInstalledThemes()
        }
    }

    fun refreshStorageInfo() {
        val granted = if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
        scope.launch {
            val payload = withContext(Dispatchers.IO) { RustBridge.storageCandidates() }
            _state.update {
                it.copy(
                    hasStoragePermission = granted,
                    storageCandidates = payload.candidates,
                )
            }
        }
    }

    fun openStoragePermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
                .onFailure { showToast("无法打开权限设置页：${it.message}") }
        }
    }

    @Suppress("DEPRECATION")
    fun refreshDisplayTopology(primaryDisplayId: Int = Display.DEFAULT_DISPLAY) {
        val dm = displayManager ?: return
        val displays = dm.displays
        val primary = displays.firstOrNull { it.displayId == primaryDisplayId } ?: displays.firstOrNull()
        val pSize = Point().also { primary?.getRealSize(it) }

        var secondary: Display? = null
        var bestScore = -1
        for (d in displays) {
            if (primary != null && d.displayId == primary.displayId) continue
            val sSize = Point().also { d.getRealSize(it) }
            if (sSize.x < 240 || sSize.y < 240) continue
            var score = 0
            if (d.state == Display.STATE_ON) score += 4
            if ((d.flags and Display.FLAG_PRESENTATION) != 0) score += 2
            if (score > bestScore) {
                bestScore = score
                secondary = d
            }
        }

        val sSize = Point().also { secondary?.getRealSize(it) }
        val hasSecondary = secondary != null
        val isDualStack = !hasSecondary && pSize.x > 0 && pSize.y > 0 && run {
            val ratio = pSize.y.toFloat() / pSize.x.toFloat()
            ratio in 1.05f..1.78f
        }
        val model = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
            .joinToString(" ")
            .trim()

        _state.update {
            it.copy(
                displayTopology = DisplayTopology(
                    displayCount = displays.size.coerceAtLeast(1),
                    hasSecondaryDisplay = hasSecondary,
                    isDualStackWindow = isDualStack,
                    primaryDisplayId = primary?.displayId ?: Display.DEFAULT_DISPLAY,
                    primaryWidth = pSize.x,
                    primaryHeight = pSize.y,
                    secondaryDisplayId = secondary?.displayId ?: -1,
                    secondaryWidth = sSize.x,
                    secondaryHeight = sSize.y,
                    secondaryName = secondary?.name.orEmpty(),
                    deviceModel = model,
                )
            )
        }
    }

    /**
     * Instantly swaps Top/Display and Bottom/Control screens via shared StateFlow.
     * Works with zero Activity restart on BOTH dual-physical-screen and DualStack devices!
     */
    fun toggleSwapScreens() {
        val current = _state.value
        val mode = current.resolveDisplayMode()
        if (mode == ResolvedDisplayMode.SINGLE && !current.displayTopology.hasSecondaryDisplay) {
            updateSettings { it.copy(layoutMode = LayoutModePreference.DUAL_STACK, swapScreens = false) }
            showToast("已开启上下双屏模式（上屏预览 · 下屏操作）")
            return
        }
        val nextSwap = !current.settings.swapScreens
        updateSettings { it.copy(swapScreens = nextSwap) }
        showToast(
            if (nextSwap) "已交换上下屏：上屏操作 · 下屏预览"
            else "已交换上下屏：上屏预览 · 下屏操作"
        )
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(activeTab = tab) }
        if (tab == AppTab.INSTALLED) refreshInstalledThemes()
        if (tab == AppTab.SETTINGS) {
            refreshStorageInfo()
            refreshDisplayTopology()
        }
    }

    fun setSearchQuery(q: String) {
        _state.update { it.copy(searchQuery = q) }
    }

    fun submitSearch() {
        _state.update { it.copy(submittedQuery = it.searchQuery.trim()) }
        loadBrowsePage(reset = true)
    }

    fun resetSearch() {
        _state.update { it.copy(searchQuery = "", submittedQuery = "") }
        loadBrowsePage(reset = true)
    }

    fun setRegion(region: RegionSlug) {
        if (_state.value.region == region) return
        _state.update { it.copy(region = region) }
        loadBrowsePage(reset = true)
    }

    fun cycleRegion(delta: Int) {
        val entries = RegionSlug.entries
        val idx = entries.indexOf(_state.value.region)
        val next = entries[(idx + delta + entries.size) % entries.size]
        setRegion(next)
        showToast("已切换区域：${next.label}")
    }

    fun setSortBy(sortBy: SortField) {
        if (_state.value.sortBy == sortBy) return
        _state.update { it.copy(sortBy = sortBy) }
        loadBrowsePage(reset = true)
    }

    fun loadBrowsePage(reset: Boolean) {
        val snapshot = _state.value
        if (snapshot.browseLoading) return
        val nextOffset = if (reset) 0 else snapshot.browseOffset
        _state.update { it.copy(browseLoading = true, browseError = null) }

        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val q = snapshot.submittedQuery.trim()
                    if (q.isNotEmpty()) {
                        RustBridge.searchThemes(q, snapshot.region.slug, nextOffset, 25)
                    } else {
                        RustBridge.listThemes(
                            snapshot.region.slug,
                            nextOffset,
                            25,
                            snapshot.sortBy.value,
                            "descending",
                        )
                    }
                }
            }.onSuccess { page ->
                val merged = if (reset) {
                    page.items
                } else {
                    val existing = _state.value.browseItems.mapTo(HashSet()) { it.id }
                    _state.value.browseItems + page.items.filter { it.id !in existing }
                }
                _state.update {
                    it.copy(
                        browseItems = merged,
                        browseOffset = nextOffset + page.items.size,
                        browseHasMore = page.hasMore,
                        browseLoading = false,
                    )
                }
                if (reset || _state.value.focusedBrowseTheme == null) {
                    merged.firstOrNull()?.let { focusBrowseTheme(it) }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        browseLoading = false,
                        browseError = err.message ?: err.toString(),
                    )
                }
            }
        }
    }

    fun focusBrowseTheme(item: ThemeSummary) {
        val same = _state.value.focusedBrowseTheme?.id == item.id
        _state.update {
            it.copy(
                focusedBrowseTheme = item,
                focusedBrowseDetail = if (same) it.focusedBrowseDetail else null,
            )
        }
        if (same && _state.value.focusedBrowseDetail?.summary?.id == item.id) return
        fetchThemeDetailAsync(item.id)
    }

    fun moveFocus(delta: Int) {
        val cur = _state.value
        when (cur.activeTab) {
            AppTab.BROWSE -> {
                val list = cur.browseItems
                if (list.isEmpty()) return
                val idx = list.indexOfFirst { it.id == cur.focusedBrowseTheme?.id }
                val nextIdx = ((if (idx < 0) 0 else idx + delta)).coerceIn(0, list.lastIndex)
                focusBrowseTheme(list[nextIdx])
            }
            AppTab.INSTALLED -> {
                val list = cur.installedThemes
                if (list.isEmpty()) return
                val idx = list.indexOfFirst { it.folderName == cur.focusedInstalledTheme?.folderName }
                val nextIdx = ((if (idx < 0) 0 else idx + delta)).coerceIn(0, list.lastIndex)
                focusInstalledTheme(list[nextIdx])
            }
            AppTab.SETTINGS -> Unit
        }
    }

    fun openSingleDetail(item: ThemeSummary) {
        _state.update {
            it.copy(
                selectedSingleTheme = item,
                selectedSingleDetail = null,
                focusedBrowseTheme = item,
                focusedBrowseDetail = null,
            )
        }
        fetchThemeDetailAsync(item.id)
    }

    fun closeSingleDetail() {
        _state.update { it.copy(selectedSingleTheme = null, selectedSingleDetail = null) }
    }

    private fun fetchThemeDetailAsync(themeId: Int) {
        detailJob?.cancel()
        detailJob = scope.launch {
            _state.update { it.copy(detailLoading = true) }
            runCatching {
                withContext(Dispatchers.IO) { RustBridge.getThemeDetail(themeId) }
            }.onSuccess { detail ->
                _state.update { cur ->
                    cur.copy(
                        detailLoading = false,
                        focusedBrowseDetail = if (cur.focusedBrowseTheme?.id == themeId) detail else cur.focusedBrowseDetail,
                        selectedSingleDetail = if (cur.selectedSingleTheme?.id == themeId) detail else cur.selectedSingleDetail,
                    )
                }
            }.onFailure {
                _state.update { it.copy(detailLoading = false) }
            }
        }
    }

    fun refreshInstalledThemes() {
        _state.update { it.copy(installedLoading = true) }
        val dir = _state.value.settings.themesDir
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { RustBridge.scanInstalled(dir) }
            }.onSuccess { list ->
                _state.update { cur ->
                    val kept = cur.focusedInstalledTheme?.let { f ->
                        list.firstOrNull { it.folderName == f.folderName }
                    } ?: list.firstOrNull()
                    cur.copy(
                        installedThemes = list,
                        focusedInstalledTheme = kept,
                        installedLoading = false,
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(installedLoading = false) }
                showToast("扫描本地主题失败：${err.message}")
            }
        }
    }

    fun focusInstalledTheme(item: InstalledTheme) {
        _state.update { it.copy(focusedInstalledTheme = item) }
    }

    fun openWebViewDownload(theme: ThemeSummary) {
        _state.update {
            it.copy(
                focusedBrowseTheme = theme,
                webViewTarget = theme,
            )
        }
    }

    fun closeWebViewDownload() {
        _state.update { it.copy(webViewTarget = null) }
    }

    fun startDownloadFromVerifiedUrl(theme: ThemeSummary, rawUrl: String) {
        scope.launch {
            val safeUrl = runCatching {
                withContext(Dispatchers.IO) { RustBridge.validateDownloadUrl(rawUrl) }
            }.getOrElse { err ->
                showToast("下载地址校验失败：${err.message}")
                return@launch
            }

            _state.update { it.copy(webViewTarget = null) }
            startProgressPolling()
            try {
                val cfg = _state.value.settings
                val outcome = withContext(Dispatchers.IO) {
                    RustBridge.downloadAndInstall(
                        id = theme.id,
                        downloadUrl = safeUrl,
                        catalogTitle = theme.title,
                        regionTag = theme.regionTag,
                        themesDir = cfg.themesDir,
                        cacheDir = app.cacheDir.absolutePath,
                        appendRegionTag = cfg.appendRegionTag,
                        conflictPolicy = cfg.conflictPolicy.value,
                        previewUrl = theme.previewUrl,
                    )
                }
                _state.update { it.copy(taskProgress = RustBridge.getTaskProgress()) }
                handleInstallOutcome(outcome)
            } catch (err: Throwable) {
                _state.update { it.copy(taskProgress = RustBridge.getTaskProgress()) }
                showToast("下载/解包失败：${err.message}", durationMs = 4500)
            } finally {
                stopProgressPolling()
            }
        }
    }

    fun importLocalThemeFile(filePath: String, titleOverride: String? = null) {
        val trimmed = filePath.trim()
        if (trimmed.isEmpty()) {
            showToast("请输入本地 .cia 或 .zip 文件路径")
            return
        }
        val displayTitle = titleOverride ?: trimmed.substringAfterLast('/')
        _state.update {
            it.copy(
                taskProgress = TaskProgress(
                    active = true,
                    stage = "unpacking",
                    themeTitle = displayTitle,
                    message = "正在解包本地主题包…",
                )
            )
        }
        scope.launch {
            runCatching {
                val cfg = _state.value.settings
                withContext(Dispatchers.IO) {
                    RustBridge.importLocalPackage(
                        filePath = trimmed,
                        themesDir = cfg.themesDir,
                        appendRegionTag = cfg.appendRegionTag,
                        conflictPolicy = cfg.conflictPolicy.value,
                    )
                }
            }.onSuccess { outcome ->
                _state.update {
                    it.copy(
                        taskProgress = TaskProgress(
                            active = false,
                            stage = if (outcome.status == "installed") "done" else "conflict",
                            themeTitle = displayTitle,
                            message = if (outcome.status == "installed") {
                                "已安装到 Themes/${outcome.folderName}"
                            } else {
                                "目录已存在：${outcome.existingFolderName}"
                            }
                        )
                    )
                }
                handleInstallOutcome(outcome)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        taskProgress = TaskProgress(
                            active = false,
                            stage = "error",
                            themeTitle = displayTitle,
                            message = err.message ?: err.toString(),
                        )
                    )
                }
                showToast("解包失败：${err.message}", durationMs = 4500)
            }
        }
    }

    private fun handleInstallOutcome(outcome: InstallOutcomeDto) {
        if (outcome.status == "installed") {
            showToast("已安装到 Themes/${outcome.folderName}")
            refreshInstalledThemes()
        } else if (outcome.status == "conflict" && outcome.stagedDir != null && outcome.existingFolderName != null) {
            _state.update {
                it.copy(
                    conflictPrompt = ConflictPromptState(
                        existingFolderName = outcome.existingFolderName,
                        existingPath = outcome.existingPath.orEmpty(),
                        suggestedAltName = outcome.suggestedAltName ?: "${outcome.existingFolderName} (2)",
                        stagedDir = outcome.stagedDir,
                        displayName = outcome.displayName ?: outcome.existingFolderName,
                    )
                )
            }
        }
    }

    fun confirmConflictResolution(resolution: String) {
        val prompt = _state.value.conflictPrompt ?: return
        _state.update { it.copy(conflictPrompt = null) }
        val themesDir = _state.value.settings.themesDir
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    RustBridge.resolveConflict(
                        themesDir = themesDir,
                        stagedDir = prompt.stagedDir,
                        targetFolderName = prompt.existingFolderName,
                        resolution = resolution,
                    )
                }
            }.onSuccess { outcome ->
                if (outcome?.status == "installed") {
                    showToast("已保存到 Themes/${outcome.folderName}")
                    refreshInstalledThemes()
                } else if (resolution == "cancel") {
                    showToast("已取消安装并清理暂存目录")
                }
            }.onFailure { err ->
                showToast("处理同名主题失败：${err.message}", durationMs = 4500)
            }
        }
    }

    fun deleteInstalledTheme(folderName: String) {
        val dir = _state.value.settings.themesDir
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { RustBridge.deleteInstalled(dir, folderName) }
            }.onSuccess {
                showToast("已删除 $folderName")
                refreshInstalledThemes()
            }.onFailure { err ->
                showToast("删除失败：${err.message}")
            }
        }
    }

    fun renameInstalledTheme(oldName: String, newName: String) {
        val dir = _state.value.settings.themesDir
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { RustBridge.renameInstalled(dir, oldName, newName) }
            }.onSuccess { finalName ->
                showToast("已重命名为 $finalName")
                refreshInstalledThemes()
            }.onFailure { err ->
                showToast("重命名失败：${err.message}")
            }
        }
    }

    fun cancelActiveTask() {
        RustBridge.cancelActiveTask()
    }

    fun clearTaskError() {
        _state.update { it.copy(taskProgress = TaskProgress()) }
    }

    private fun startProgressPolling() {
        stopProgressPolling()
        progressJob = scope.launch {
            while (isActive) {
                val snap = withContext(Dispatchers.IO) { RustBridge.getTaskProgress() }
                _state.update { it.copy(taskProgress = snap) }
                delay(160L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    fun showToast(message: String, durationMs: Long = 3200L) {
        _state.update { it.copy(toastMessage = message) }
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(durationMs)
            _state.update { it.copy(toastMessage = null) }
        }
    }
}
