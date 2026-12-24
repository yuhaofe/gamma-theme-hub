export type RegionSlug = "north-america" | "europe" | "japan";
export type SortField = "downloads" | "name" | "added_date" | "size";
export type SortDirection = "descending" | "ascending";
export type ConflictPolicy = "ask" | "overwrite" | "keep_both";
export type ConflictResolution = "overwrite" | "keep_both" | "cancel";
export type AppTab = "browse" | "installed" | "settings";
export type LayoutModePreference = "auto" | "dual" | "single";
export type ResolvedDisplayMode = "dual_stack" | "dual_hardware" | "single";

export interface ThemeSummary {
  id: number;
  source: string;
  title: string;
  region: string;
  regionTag: string;
  titleId: string;
  sizeDisplay: string;
  productCode: string;
  isInstaller: boolean;
  iconUrl: string;
  previewUrl: string;
  pageUrl: string;
}

export interface ThemePage {
  items: ThemeSummary[];
  offset: number;
  count: number;
  hasMore: boolean;
}

export interface ThemeDetail {
  summary: ThemeSummary;
  downloads: number | null;
  version: string | null;
  description: string | null;
}

export interface TaskProgress {
  active: boolean;
  stage: "idle" | "downloading" | "unpacking" | "installing" | "done" | "conflict" | "error";
  themeId: number | null;
  themeTitle: string;
  downloadedBytes: number;
  totalBytes: number | null;
  message: string;
}

export type InstallOutcome =
  | {
      status: "installed";
      folder_name: string;
      folder_path: string;
      display_name: string;
      has_bgm: boolean;
      has_smdh: boolean;
    }
  | {
      status: "conflict";
      existing_folder_name: string;
      existing_path: string;
      suggested_alt_name: string;
      staged_dir: string;
      display_name: string;
      has_bgm: boolean;
      has_smdh: boolean;
    };

export interface InstalledTheme {
  folderName: string;
  folderPath: string;
  displayName: string;
  author: string | null;
  hasBgm: boolean;
  hasSmdh: boolean;
  hasPreview: boolean;
  previewPath: string | null;
  totalBytes: number;
}

export interface StoragePermissionStatus {
  granted: boolean;
  platform: string;
  apiLevel: number;
  hint: string;
}

export interface StorageCandidate {
  label: string;
  path: string;
  isSdCard: boolean;
  exists: boolean;
  writable: boolean;
}

export interface StorageInfo {
  permission: StoragePermissionStatus;
  defaultDir: string;
  candidates: StorageCandidate[];
}

export interface DisplayInfo {
  displayCount: number;
  hasSecondaryDisplay: boolean;
  isDualStackWindow: boolean;
  currentDisplayId: number;
  currentWidth: number;
  currentHeight: number;
  secondaryDisplayId: number;
  secondaryWidth: number;
  secondaryHeight: number;
  secondaryName: string;
  presentationActive: boolean;
  deviceModel: string;
}

export interface SecondarySyncPayload {
  enabled: boolean;
  title?: string;
  subtitle?: string;
  regionTag?: string;
  badges?: string;
  statusText?: string;
  progressPercent?: number;
  imageUrl?: string | null;
  localImagePath?: string | null;
}

export interface ConflictPromptState {
  existingFolderName: string;
  existingPath: string;
  suggestedAltName: string;
  stagedDir: string;
  displayName: string;
}

export interface AppSettings {
  themesDir: string;
  appendRegionTag: boolean;
  conflictPolicy: ConflictPolicy;
  layoutMode: LayoutModePreference;
  swapScreens: boolean;
  screenGapPx: number;
}
