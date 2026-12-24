import { signal, Storage } from "nsh";
import * as bridge from "./bridge";
import type {
  AppSettings,
  AppTab,
  ConflictPromptState,
  ConflictResolution,
  InstalledTheme,
  InstallOutcome,
  RegionSlug,
  SortField,
  StorageInfo,
  TaskProgress,
  ThemeDetail,
  ThemeSummary,
} from "./types";

const SETTINGS_STORAGE_KEY = "gamma_theme_hub.settings.v1";

export const activeTab = signal<AppTab>("browse");
export const selectedTheme = signal<ThemeSummary | null>(null);
export const selectedDetail = signal<ThemeDetail | null>(null);
export const detailLoading = signal<boolean>(false);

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

// Installed themes & storage
export const storageInfo = signal<StorageInfo>(bridge.getStorageInfo());
export const installedThemes = signal<InstalledTheme[]>([]);
export const installedLoading = signal<boolean>(false);

// Settings (defaults: Unicode names + region tag + ask before overwriting)
export const settings = signal<AppSettings>({
  themesDir: storageInfo().defaultDir,
  appendRegionTag: true,
  conflictPolicy: "ask",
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

export function showToast(msg: string, durationMs = 3600): void {
  toastMessage.set(msg);
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    toastMessage.set(null);
  }, durationMs);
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
      });
    }
  } catch {
    // Ignore corrupt or unavailable storage during headless test runs.
  }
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
}

export function refreshStorageInfo(): void {
  storageInfo.set(bridge.getStorageInfo());
}

export async function refreshInstalledThemes(): Promise<void> {
  installedLoading.set(true);
  try {
    const list = await bridge.scanInstalled(settings().themesDir);
    installedThemes.set(list);
  } catch (err) {
    showToast(`扫描本地主题失败: ${String(err)}`);
  } finally {
    installedLoading.set(false);
  }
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
    } else {
      const existingIds = new Set(browseItems().map((it) => it.id));
      const merged = [
        ...browseItems(),
        ...page.items.filter((it) => !existingIds.has(it.id)),
      ];
      browseItems.set(merged);
    }
    browseOffset.set(nextOffset + page.items.length);
    browseHasMore.set(page.hasMore);
  } catch (err) {
    browseError.set(String(err));
  } finally {
    browseLoading.set(false);
  }
}

export async function openThemeDetail(item: ThemeSummary): Promise<void> {
  selectedTheme.set(item);
  selectedDetail.set(null);
  detailLoading.set(true);
  try {
    const detail = await bridge.getThemeDetail(item.id);
    if (selectedTheme()?.id === item.id) {
      selectedDetail.set(detail);
    }
  } catch {
    // Summary info is already visible; ignore detail fetch errors gracefully.
  } finally {
    detailLoading.set(false);
  }
}

export function closeThemeDetail(): void {
  selectedTheme.set(null);
  selectedDetail.set(null);
}

function startProgressPolling(): void {
  stopProgressPolling();
  progressTimer = setInterval(() => {
    try {
      taskProgress.set(bridge.getTaskProgress());
    } catch {
      // Ignore transient poll errors.
    }
  }, 160);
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
