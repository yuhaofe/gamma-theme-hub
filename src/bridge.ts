import { ThemeHub } from "gamma-theme-hub-native";
import type {
  ConflictPolicy,
  ConflictResolution,
  DisplayInfo,
  InstalledTheme,
  InstallOutcome,
  RegionSlug,
  SecondarySyncPayload,
  SortDirection,
  SortField,
  StorageInfo,
  TaskProgress,
  ThemeDetail,
  ThemePage,
} from "./types";

export async function listThemes(
  region: RegionSlug,
  offset: number,
  count: number,
  sortBy: SortField,
  sortOrder: SortDirection,
): Promise<ThemePage> {
  const raw = await ThemeHub.listThemes(region, offset, count, sortBy, sortOrder);
  return JSON.parse(raw) as ThemePage;
}

export async function searchThemes(
  query: string,
  region: RegionSlug | "all",
  offset: number,
  count: number,
): Promise<ThemePage> {
  const raw = await ThemeHub.searchThemes(query, region, offset, count);
  return JSON.parse(raw) as ThemePage;
}

export async function getThemeDetail(id: number): Promise<ThemeDetail> {
  const raw = await ThemeHub.getThemeDetail(id);
  return JSON.parse(raw) as ThemeDetail;
}

export function validateDownloadUrl(url: string): string {
  return ThemeHub.validateDownloadUrl(url);
}

export async function downloadAndInstall(params: {
  id: number;
  downloadUrl: string;
  catalogTitle: string;
  regionTag: string;
  themesDir: string;
  appendRegionTag: boolean;
  conflictPolicy: ConflictPolicy;
  previewUrl?: string;
}): Promise<InstallOutcome> {
  const raw = await ThemeHub.downloadAndInstall(JSON.stringify(params));
  return JSON.parse(raw) as InstallOutcome;
}

export function getTaskProgress(): TaskProgress {
  const raw = ThemeHub.getTaskProgress();
  return JSON.parse(raw) as TaskProgress;
}

export function cancelActiveTask(): boolean {
  return ThemeHub.cancelActiveTask();
}

export async function resolveConflict(
  themesDir: string,
  stagedDir: string,
  targetFolderName: string,
  resolution: ConflictResolution,
): Promise<InstallOutcome | null> {
  const raw = await ThemeHub.resolveConflict(
    themesDir,
    stagedDir,
    targetFolderName,
    resolution,
  );
  return JSON.parse(raw) as InstallOutcome | null;
}

export async function importLocalPackage(
  filePath: string,
  themesDir: string,
  appendRegionTag: boolean,
  conflictPolicy: ConflictPolicy,
): Promise<InstallOutcome> {
  const raw = await ThemeHub.importLocalPackage(
    filePath,
    themesDir,
    appendRegionTag,
    conflictPolicy,
  );
  return JSON.parse(raw) as InstallOutcome;
}

export async function scanInstalled(themesDir: string): Promise<InstalledTheme[]> {
  const raw = await ThemeHub.scanInstalled(themesDir);
  return JSON.parse(raw) as InstalledTheme[];
}

export async function deleteInstalled(
  themesDir: string,
  folderName: string,
): Promise<boolean> {
  return ThemeHub.deleteInstalled(themesDir, folderName);
}

export async function renameInstalled(
  themesDir: string,
  oldName: string,
  newName: string,
): Promise<string> {
  return ThemeHub.renameInstalled(themesDir, oldName, newName);
}

export function getStorageInfo(): StorageInfo {
  return JSON.parse(ThemeHub.storageInfo()) as StorageInfo;
}

export function openStorageSettings(): boolean {
  return ThemeHub.openStorageSettings();
}

export function getDisplayInfo(): DisplayInfo {
  try {
    return JSON.parse(ThemeHub.displayInfo()) as DisplayInfo;
  } catch {
    return {
      displayCount: 1,
      hasSecondaryDisplay: false,
      isDualStackWindow: false,
      currentDisplayId: 0,
      currentWidth: 0,
      currentHeight: 0,
      secondaryDisplayId: -1,
      secondaryWidth: 0,
      secondaryHeight: 0,
      secondaryName: "",
      presentationActive: false,
      deviceModel: "unknown",
    };
  }
}

export async function syncSecondaryScreen(
  payload: SecondarySyncPayload,
): Promise<boolean> {
  try {
    return await ThemeHub.syncSecondaryScreen(JSON.stringify(payload));
  } catch {
    return false;
  }
}

export function swapHardwareDisplays(): boolean {
  try {
    return ThemeHub.swapHardwareDisplays();
  } catch {
    return false;
  }
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KiB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MiB`;
}
