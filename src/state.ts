import { signal, Storage, windowSize } from "nsh";
import * as bridge from "./bridge";
import type {
  AppSettings,
  AppTab,
  ConflictPromptState,
  ConflictResolution,
  DisplayInfo,
  InstalledTheme,
  InstallOutcome,
  RegionSlug,
  ResolvedDisplayMode,
  SortField,
  StorageInfo,
  TaskProgress,
  ThemeDetail,
  ThemeSummary,
} from "./types";

const SETTINGS_STORAGE_KEY = "gamma_theme_hub.settings.v1";

export const activeTab = signal<AppTab>("browse");
// Single-screen detail route
export const selectedTheme = signal<ThemeSummary | null>(null);
export const selectedDetail = signal<ThemeDetail | null>(null);
export const detailLoading = signal<boolean>(false);

// Dual-screen focused theme preview state (stays synced with Preview Screen / Secondary Display)
export const focusedBrowseTheme = signal<ThemeSummary | null>(null);
export const focusedBrowseDetail = signal<ThemeDetail | null>(null);
export const focusedInstalledTheme = signal<InstalledTheme | null>(null);

// Browse / search state
export const region = signal<RegionSlug>("north-america");
export const sortBy = signal<SortField>("downloads");
export const searchQuery = signal<string>("");
export const submittedQuery = signal<string>("");
export const browseItems = signal<ThemeSummary[]>([]);
export const browseOffset = signal<number>(0);
export const browseHasMore = signal<boolean>(false);
export const browseLoading = signal<boolean>(false);
export const browseError = signal<string | null>(null);

// Installed themes, storage & display topology
export const storageInfo = signal<StorageInfo>(bridge.getStorageInfo());
export const displayInfo = signal<DisplayInfo>(bridge.getDisplayInfo());
export const installedThemes = signal<InstalledTheme[]>([]);
export const installedLoading = signal<boolean>(false);

// Settings (defaults: Unicode names + region tag + ask before overwriting + auto dual-screen)
export const settings = signal<AppSettings>({
  themesDir: storageInfo().defaultDir,
  appendRegionTag: true,
  conflictPolicy: "ask",
  layoutMode: "auto",
  swapScreens: false,
  screenGapPx: 0,
});

// Download sheet, progress, conflict prompt, and toast feedback
export const webViewTarget = signal<ThemeSummary | null>(null);
export const taskProgress = signal<TaskProgress>({
  active: false,
  stage: "idle",
  themeId: null,
  themeTitle: "",
  downloadedBytes: 0,
  totalBytes: null,
  message: "",
});
export const conflictPrompt = signal<ConflictPromptState | null>(null);
export const toastMessage = signal<string | null>(null);

let toastTimer: ReturnType<typeof setTimeout> | null = null;
let progressTimer: ReturnType<typeof setInterval> | null = null;
let lastSecondarySyncKey = "";

export function showToast(msg: string, durationMs = 3600): void {
  toastMessage.set(msg);
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    toastMessage.set(null);
  }, durationMs);
}

/**
 * Resolves the active display layout for GammaOS handhelds:
 * - `"dual_hardware"`: 2 physical Android displays (Activity on one screen + Presentation on the other).
 * - `"dual_stack"`: Single tall DualStack window split 50/50 into Display Screen + Control Screen.
 * - `"single"`: Standard single-screen layout.
 */
export function resolveDisplayMode(): ResolvedDisplayMode {
  const pref = settings().layoutMode;
  const dInfo = displayInfo();

  if (pref === "single") {
    return "single";
  }
  if (pref === "dual") {
    return "dual_stack";
  }

  // Auto detection
  if (dInfo.hasSecondaryDisplay) {
    return "dual_hardware";
  }
  if (dInfo.isDualStackWindow) {
    return "dual_stack";
  }

  const win = windowSize();
  if (win.width > 0 && win.height > 0) {
    const ratio = win.height / win.width;
    // GammaOS DualStack proportions: 640x960 (1.5), 1024x1536 (1.5), 1280x1440 (1.125)
    if (ratio >= 1.05 && ratio <= 1.78) {
      return "dual_stack";
    }
  }

  return "single";
}

export function refreshDisplayInfo(): void {
  displayInfo.set(bridge.getDisplayInfo());
  void syncSecondaryHardwareDisplay(true);
}

export async function toggleSwapScreens(): Promise<void> {
  const mode = resolveDisplayMode();
  const nextSwap = !settings().swapScreens;

  if (mode === "dual_hardware") {
    const moved = bridge.swapHardwareDisplays();
    await updateSettings({ swapScreens: nextSwap });
    if (moved) {
      showToast("已触发上下物理屏交换");
      setTimeout(() => refreshDisplayInfo(), 400);
      setTimeout(() => refreshDisplayInfo(), 950);
    } else {
      // Fallback: switch to in-window DualStack split if ROM blocks setLaunchDisplayId
      await updateSettings({ layoutMode: "dual", swapScreens: nextSwap });
      showToast("已切换为双屏分栏并交换上下屏");
    }
    return;
  }

  if (mode === "single") {
    await updateSettings({ layoutMode: "dual", swapScreens: false });
    showToast("已开启上下双屏模式（上屏预览 · 下屏操作）");
    return;
  }

  await updateSettings({ swapScreens: nextSwap });
  showToast(
    nextSwap
      ? "已交换上下屏：上屏操作 · 下屏预览"
      : "已交换上下屏：上屏预览 · 下屏操作",
  );
}

export async function syncSecondaryHardwareDisplay(force = false): Promise<void> {
  const dInfo = displayInfo();
  if (!dInfo.hasSecondaryDisplay) {
    return;
  }

  const mode = resolveDisplayMode();
  if (mode !== "dual_hardware") {
    if (force || lastSecondarySyncKey !== "disabled") {
      lastSecondarySyncKey = "disabled";
      await bridge.syncSecondaryScreen({ enabled: false });
    }
    return;
  }

  const progress = taskProgress();
  const progressPct =
    progress.active && progress.stage === "downloading" && progress.totalBytes && progress.totalBytes > 0
      ? Math.min(100, Math.round((progress.downloadedBytes / progress.totalBytes) * 100))
      : progress.active && progress.stage === "unpacking"
        ? 85
        : progress.active && progress.stage === "installing"
          ? 95
          : -1;
  const statusText = progress.active
    ? progress.stage === "downloading" && progress.totalBytes
      ? `下载中 ${bridge.formatBytes(progress.downloadedBytes)} / ${bridge.formatBytes(progress.totalBytes)}`
      : progress.message
    : progress.stage === "error"
      ? `错误：${progress.message}`
      : "";

  const wv = webViewTarget();
  const tab = activeTab();
  let title = "Gamma Theme Hub";
  let subtitle = "在操作屏浏览或选择 3DS 主题以在此实时预览";
  let regionTag = "hShop";
  let badges = `目标目录: ${settings().themesDir}`;
  let imageUrl: string | null = null;
  let localImagePath: string | null = null;

  if (wv) {
    title = wv.title;
    regionTag = wv.regionTag;
    subtitle = "请在操作屏完成 Cloudflare 人机验证，通过后自动下载并三级解包";
    badges = `hShop #${wv.id} · ${wv.sizeDisplay || "CIA"}`;
    imageUrl = wv.previewUrl;
  } else if (tab === "browse") {
    const item = focusedBrowseTheme() ?? selectedTheme();
    const det = focusedBrowseDetail() ?? selectedDetail();
    if (item) {
      title = item.title;
      regionTag = item.regionTag;
      const dlCount = det?.downloads != null ? ` · ${det.downloads.toLocaleString()} 次下载` : "";
      subtitle = `${item.sizeDisplay || "CIA"}${dlCount} · hShop #${item.id}`;
      badges = item.titleId ? `Title ID: ${item.titleId}` : item.productCode || "CTR-N-THEME";
      imageUrl = item.previewUrl;
    }
  } else if (tab === "installed") {
    const inst = focusedInstalledTheme();
    if (inst) {
      title = inst.displayName;
      regionTag = "已安装";
      subtitle = `Themes/${inst.folderName} · ${bridge.formatBytes(inst.totalBytes)}`;
      const tags: string[] = [];
      if (inst.hasBgm) tags.push("BGM 音乐");
      if (inst.hasSmdh) tags.push("SMDH 元数据");
      if (inst.author) tags.push(`作者: ${inst.author}`);
      badges = tags.join(" · ");
      localImagePath = inst.previewPath;
    }
  } else if (tab === "settings") {
    title = "GammaOS 双屏模式已激活";
    regionTag = `${dInfo.displayCount} 屏`;
    subtitle = `${dInfo.deviceModel} · 当前目录 ${settings().themesDir}`;
    badges = storageInfo().permission.granted
      ? "所有文件访问权限：已授权"
      : "所有文件访问权限：未授权";
  }

  const key = JSON.stringify([
    title,
    subtitle,
    regionTag,
    badges,
    statusText,
    progressPct,
    imageUrl,
    localImagePath,
  ]);
  if (!force && key === lastSecondarySyncKey) {
    return;
  }
  lastSecondarySyncKey = key;

  await bridge.syncSecondaryScreen({
    enabled: true,
    title,
    subtitle,
    regionTag,
    badges,
    statusText,
    progressPercent: progressPct,
    imageUrl,
    localImagePath,
  });
}

export async function loadPersistedSettings(): Promise<void> {
  try {
    const saved = await Storage.getItem(SETTINGS_STORAGE_KEY);
    if (saved) {
      const parsed = JSON.parse(saved) as Partial<AppSettings>;
      settings.set({
        themesDir: parsed.themesDir || storageInfo().defaultDir,
        appendRegionTag: parsed.appendRegionTag ?? true,
        conflictPolicy: parsed.conflictPolicy ?? "ask",
        layoutMode: parsed.layoutMode ?? "auto",
        swapScreens: parsed.swapScreens ?? false,
        screenGapPx: typeof parsed.screenGapPx === "number" ? parsed.screenGapPx : 0,
      });
    }
  } catch {
    // Ignore corrupt or unavailable storage during headless test runs.
  }
  void syncSecondaryHardwareDisplay(true);
}

export async function updateSettings(patch: Partial<AppSettings>): Promise<void> {
  const next: AppSettings = { ...settings(), ...patch };
  settings.set(next);
  try {
    await Storage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Non-fatal persistence failure.
  }
  if (patch.themesDir) {
    await refreshInstalledThemes();
  }
  void syncSecondaryHardwareDisplay(true);
}

export function refreshStorageInfo(): void {
  storageInfo.set(bridge.getStorageInfo());
  void syncSecondaryHardwareDisplay();
}

export async function refreshInstalledThemes(): Promise<void> {
  installedLoading.set(true);
  try {
    const list = await bridge.scanInstalled(settings().themesDir);
    installedThemes.set(list);
    const cur = focusedInstalledTheme();
    if (!cur || !list.some((it) => it.folderName === cur.folderName)) {
      focusedInstalledTheme.set(list[0] ?? null);
    }
    void syncSecondaryHardwareDisplay();
  } catch (err) {
    showToast(`扫描本地主题失败: ${String(err)}`);
  } finally {
    installedLoading.set(false);
  }
}

export function focusInstalledTheme(item: InstalledTheme): void {
  focusedInstalledTheme.set(item);
  void syncSecondaryHardwareDisplay();
}

export async function loadBrowsePage(reset: boolean): Promise<void> {
  if (browseLoading()) return;
  const nextOffset = reset ? 0 : browseOffset();
  browseLoading.set(true);
  browseError.set(null);
  try {
    const q = submittedQuery().trim();
    const page = q
      ? await bridge.searchThemes(q, region(), nextOffset, 25)
      : await bridge.listThemes(region(), nextOffset, 25, sortBy(), "descending");

    if (reset) {
      browseItems.set(page.items);
      if (page.items.length > 0) {
        void focusBrowseTheme(page.items[0]);
      } else {
        focusedBrowseTheme.set(null);
        focusedBrowseDetail.set(null);
      }
    } else {
      const existingIds = new Set(browseItems().map((it) => it.id));
      const merged = [
        ...browseItems(),
        ...page.items.filter((it) => !existingIds.has(it.id)),
      ];
      browseItems.set(merged);
      if (focusedBrowseTheme() === null && merged.length > 0) {
        void focusBrowseTheme(merged[0]);
      }
    }
    browseOffset.set(nextOffset + page.items.length);
    browseHasMore.set(page.hasMore);
  } catch (err) {
    browseError.set(String(err));
  } finally {
    browseLoading.set(false);
  }
}

export async function focusBrowseTheme(item: ThemeSummary): Promise<void> {
  const alreadySame = focusedBrowseTheme()?.id === item.id;
  focusedBrowseTheme.set(item);
  if (!alreadySame) {
    focusedBrowseDetail.set(null);
  }
  void syncSecondaryHardwareDisplay();

  if (alreadySame && focusedBrowseDetail()?.summary.id === item.id) {
    return;
  }

  detailLoading.set(true);
  try {
    const detail = await bridge.getThemeDetail(item.id);
    if (focusedBrowseTheme()?.id === item.id) {
      focusedBrowseDetail.set(detail);
      void syncSecondaryHardwareDisplay();
    }
  } catch {
    // Summary metadata is already displayed.
  } finally {
    detailLoading.set(false);
  }
}

export async function openThemeDetail(item: ThemeSummary): Promise<void> {
  selectedTheme.set(item);
  selectedDetail.set(null);
  focusedBrowseTheme.set(item);
  focusedBrowseDetail.set(null);
  void syncSecondaryHardwareDisplay();

  detailLoading.set(true);
  try {
    const detail = await bridge.getThemeDetail(item.id);
    if (selectedTheme()?.id === item.id) {
      selectedDetail.set(detail);
    }
    if (focusedBrowseTheme()?.id === item.id) {
      focusedBrowseDetail.set(detail);
    }
    void syncSecondaryHardwareDisplay();
  } catch {
    // Summary info is already visible; ignore detail fetch errors gracefully.
  } finally {
    detailLoading.set(false);
  }
}

export function closeThemeDetail(): void {
  selectedTheme.set(null);
  selectedDetail.set(null);
  void syncSecondaryHardwareDisplay();
}

export function openWebViewDownload(theme: ThemeSummary): void {
  focusedBrowseTheme.set(theme);
  webViewTarget.set(theme);
  void syncSecondaryHardwareDisplay();
}

export function closeWebViewDownload(): void {
  webViewTarget.set(null);
  void syncSecondaryHardwareDisplay();
}

export function selectTab(tab: AppTab): void {
  activeTab.set(tab);
  if (tab === "installed") {
    void refreshInstalledThemes();
  }
  if (tab === "settings") {
    refreshDisplayInfo();
  }
  void syncSecondaryHardwareDisplay();
}

function startProgressPolling(): void {
  stopProgressPolling();
  progressTimer = setInterval(() => {
    try {
      taskProgress.set(bridge.getTaskProgress());
      void syncSecondaryHardwareDisplay();
    } catch {
      // Ignore transient poll errors.
    }
  }, 180);
}

function stopProgressPolling(): void {
  if (progressTimer) {
    clearInterval(progressTimer);
    progressTimer = null;
  }
}

async function handleInstallOutcome(outcome: InstallOutcome): Promise<void> {
  if (outcome.status === "installed") {
    showToast(`已安装到 Themes/${outcome.folder_name}`);
    await refreshInstalledThemes();
  } else {
    conflictPrompt.set({
      existingFolderName: outcome.existing_folder_name,
      existingPath: outcome.existing_path,
      suggestedAltName: outcome.suggested_alt_name,
      stagedDir: outcome.staged_dir,
      displayName: outcome.display_name,
    });
  }
  void syncSecondaryHardwareDisplay();
}

export async function startDownloadFromVerifiedUrl(
  theme: ThemeSummary,
  downloadUrl: string,
): Promise<void> {
  webViewTarget.set(null);
  startProgressPolling();
  try {
    const cfg = settings();
    const outcome = await bridge.downloadAndInstall({
      id: theme.id,
      downloadUrl,
      catalogTitle: theme.title,
      regionTag: theme.regionTag,
      themesDir: cfg.themesDir,
      appendRegionTag: cfg.appendRegionTag,
      conflictPolicy: cfg.conflictPolicy,
      previewUrl: theme.previewUrl,
    });
    taskProgress.set(bridge.getTaskProgress());
    await handleInstallOutcome(outcome);
  } catch (err) {
    taskProgress.set(bridge.getTaskProgress());
    showToast(`下载/解包失败: ${String(err)}`, 5000);
    void syncSecondaryHardwareDisplay();
  } finally {
    stopProgressPolling();
  }
}

export async function importLocalThemeFile(
  filePath: string,
  catalogOverride?: { title: string; regionTag: string },
): Promise<void> {
  const trimmed = filePath.trim();
  if (!trimmed) {
    showToast("请输入本地 .cia 或 .zip 文件路径");
    return;
  }
  taskProgress.set({
    active: true,
    stage: "unpacking",
    themeId: null,
    themeTitle: catalogOverride?.title ?? trimmed.split("/").pop() ?? "本地主题包",
    downloadedBytes: 0,
    totalBytes: null,
    message: "正在解包本地主题包…",
  });
  void syncSecondaryHardwareDisplay();
  try {
    const cfg = settings();
    const outcome = await bridge.importLocalPackage(
      trimmed,
      cfg.themesDir,
      cfg.appendRegionTag,
      cfg.conflictPolicy,
    );
    taskProgress.set({
      active: false,
      stage: outcome.status === "installed" ? "done" : "conflict",
      themeId: null,
      themeTitle: catalogOverride?.title ?? "",
      downloadedBytes: 0,
      totalBytes: null,
      message:
        outcome.status === "installed"
          ? `已安装到 Themes/${outcome.folder_name}`
          : `目录已存在：${outcome.existing_folder_name}`,
    });
    await handleInstallOutcome(outcome);
  } catch (err) {
    taskProgress.set({
      active: false,
      stage: "error",
      themeId: null,
      themeTitle: "",
      downloadedBytes: 0,
      totalBytes: null,
      message: String(err),
    });
    showToast(`解包失败: ${String(err)}`, 5000);
    void syncSecondaryHardwareDisplay();
  }
}

export async function confirmConflictResolution(
  resolution: ConflictResolution,
): Promise<void> {
  const prompt = conflictPrompt();
  if (!prompt) return;
  conflictPrompt.set(null);
  try {
    const outcome = await bridge.resolveConflict(
      settings().themesDir,
      prompt.stagedDir,
      prompt.existingFolderName,
      resolution,
    );
    if (outcome && outcome.status === "installed") {
      showToast(`已保存到 Themes/${outcome.folder_name}`);
      await refreshInstalledThemes();
    } else if (resolution === "cancel") {
      showToast("已取消安装并清理临时文件");
    }
  } catch (err) {
    showToast(`处理同名主题失败: ${String(err)}`, 5000);
  }
}
