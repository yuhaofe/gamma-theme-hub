//! Native Shell (`nshm`) Rust extension for GammaOS 3DS Theme Downloader.
//!
//! Exposes `ThemeHub` to TSX (`import { ThemeHub } from "gamma-theme-hub-native"`),
//! bridging hShop public catalog browsing, compliant WebView-authorized downloads,
//! pure-Rust 3-stage CIA/NCCH/RomFS/ZIP unpacking, and GammaOS `Themes/` management.

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};

use ctr_unpacker::unpack_theme_file;
use gamma_storage::android_bridge::{
    SecondaryPreviewUpdate, StoragePermissionStatus, check_storage_permission, get_display_info,
    open_storage_permission_settings, swap_hardware_displays, update_secondary_display,
};
use gamma_storage::installer::{
    ConflictPolicy, ConflictResolution, InstallMetadata, InstallOutcome, install_unpacked_theme,
    resolve_install_conflict,
};
use gamma_storage::storage_roots::{
    StorageCandidate, default_themes_dir, discover_storage_candidates,
};
use gamma_storage::{delete_installed_theme, rename_installed_theme, scan_installed_themes};
use nsh_core::prelude::*;
use serde::{Deserialize, Serialize};
use theme_sources::downloader::download_to_file;
use theme_sources::hshop::{HShopClient, validate_hshop_download_url};
use theme_sources::{Region, SortBy, SortOrder};

#[native_module("gamma-theme-hub-native")]
fn native(registry: &mut Registry) {
    registry.module::<ThemeHub>();
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct TaskProgressSnapshot {
    active: bool,
    stage: String,
    theme_id: Option<u32>,
    theme_title: String,
    downloaded_bytes: u64,
    total_bytes: Option<u64>,
    message: String,
}

impl Default for TaskProgressSnapshot {
    fn default() -> Self {
        Self {
            active: false,
            stage: "idle".to_string(),
            theme_id: None,
            theme_title: String::new(),
            downloaded_bytes: 0,
            total_bytes: None,
            message: String::new(),
        }
    }
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct DownloadInstallRequest {
    id: u32,
    download_url: String,
    catalog_title: String,
    region_tag: String,
    themes_dir: String,
    append_region_tag: bool,
    conflict_policy: String,
    preview_url: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct StorageInfoPayload {
    permission: StoragePermissionStatus,
    default_dir: String,
    candidates: Vec<StorageCandidate>,
}

struct HubRuntime {
    tokio: tokio::runtime::Runtime,
    hshop: HShopClient,
    progress: Mutex<TaskProgressSnapshot>,
    cancel_flag: Mutex<Option<Arc<AtomicBool>>>,
}

impl HubRuntime {
    fn global() -> &'static Self {
        static INSTANCE: OnceLock<HubRuntime> = OnceLock::new();
        INSTANCE.get_or_init(|| {
            let tokio = tokio::runtime::Builder::new_multi_thread()
                .worker_threads(2)
                .enable_all()
                .build()
                .expect("failed to start tokio runtime");
            Self {
                tokio,
                hshop: HShopClient::new(),
                progress: Mutex::new(TaskProgressSnapshot::default()),
                cancel_flag: Mutex::new(None),
            }
        })
    }

    fn set_progress(&self, snap: TaskProgressSnapshot) {
        if let Ok(mut guard) = self.progress.lock() {
            *guard = snap;
        }
    }

    fn update_bytes(&self, downloaded: u64, total: Option<u64>) {
        if let Ok(mut guard) = self.progress.lock() {
            guard.downloaded_bytes = downloaded;
            guard.total_bytes = total;
        }
    }
}

fn parse_conflict_policy(s: &str) -> ConflictPolicy {
    match s.trim().to_ascii_lowercase().as_str() {
        "overwrite" => ConflictPolicy::Overwrite,
        "keep_both" | "keepboth" => ConflictPolicy::KeepBoth,
        _ => ConflictPolicy::Ask,
    }
}

fn parse_conflict_resolution(s: &str) -> ConflictResolution {
    match s.trim().to_ascii_lowercase().as_str() {
        "overwrite" => ConflictResolution::Overwrite,
        "keep_both" | "keepboth" => ConflictResolution::KeepBoth,
        _ => ConflictResolution::Cancel,
    }
}

fn temp_download_path(themes_dir: &Path, id: u32) -> PathBuf {
    let base = std::env::temp_dir();
    let candidate = base.join("gamma-theme-hub-cache");
    if std::fs::create_dir_all(&candidate).is_ok() {
        candidate.join(format!("theme_{id}.cia"))
    } else {
        let _ = std::fs::create_dir_all(themes_dir);
        themes_dir.join(format!(".dl_{id}.cia"))
    }
}

async fn run_blocking<T: Send + 'static>(
    f: impl FnOnce() -> Result<T, String> + Send + 'static,
) -> Result<T, String> {
    blocking(f)
        .await
        .map_err(|e| format!("worker task failed: {e}"))?
}

/// Core native bridge for browsing hShop themes, unpacking `.cia`/`.zip` archives,
/// and managing GammaOS `Themes/` directories.
#[module]
pub struct ThemeHub;

#[module]
impl ThemeHub {
    /// Lists official 3DS themes in a given hShop regional subcategory (`north-america`, `europe`, `japan`).
    pub async fn list_themes(
        region: String,
        offset: u32,
        count: u32,
        sort_by: String,
        sort_order: String,
    ) -> Result<String, String> {
        run_blocking(move || {
            let rt = HubRuntime::global();
            let region = Region::from_slug(&region);
            let sort_by = SortBy::from_str_opt(&sort_by);
            let sort_order = SortOrder::from_str_opt(&sort_order);
            let page = rt
                .tokio
                .block_on(rt.hshop.list_themes(
                    region,
                    offset as usize,
                    count as usize,
                    sort_by,
                    sort_order,
                ))
                .map_err(|e| e.to_string())?;
            serde_json::to_string(&page).map_err(|e| e.to_string())
        })
        .await
    }

    /// Searches hShop's `themes` category using the public search endpoint.
    pub async fn search_themes(
        query: String,
        region: String,
        offset: u32,
        count: u32,
    ) -> Result<String, String> {
        run_blocking(move || {
            let rt = HubRuntime::global();
            let region = Region::from_slug(&region);
            let page = rt
                .tokio
                .block_on(rt.hshop.search_themes(&query, region, offset as usize, count as usize))
                .map_err(|e| e.to_string())?;
            serde_json::to_string(&page).map_err(|e| e.to_string())
        })
        .await
    }

    /// Fetches extended metadata from an hShop theme landing page (`/t/{id}`).
    pub async fn get_theme_detail(id: u32) -> Result<String, String> {
        run_blocking(move || {
            let rt = HubRuntime::global();
            let detail = rt
                .tokio
                .block_on(rt.hshop.get_theme_detail(id))
                .map_err(|e| e.to_string())?;
            serde_json::to_string(&detail).map_err(|e| e.to_string())
        })
        .await
    }

    /// Validates that a WebView-captured download URL belongs to `https://*.erista.me`.
    pub fn validate_download_url(url: String) -> Result<String, String> {
        validate_hshop_download_url(&url)
            .map(|u| u.to_string())
            .map_err(|e| e.to_string())
    }

    /// Streams a user-authorized `.cia` download, unpacks CIA -> NCCH0 -> RomFS -> ZIP,
    /// and installs into the configured GammaOS `Themes/<name>/` directory.
    pub async fn download_and_install(request_json: String) -> Result<String, String> {
        run_blocking(move || {
            let req: DownloadInstallRequest =
                serde_json::from_str(&request_json).map_err(|e| format!("invalid request: {e}"))?;
            let validated_url =
                validate_hshop_download_url(&req.download_url).map_err(|e| e.to_string())?;

            let rt = HubRuntime::global();
            let cancel = Arc::new(AtomicBool::new(false));
            if let Ok(mut guard) = rt.cancel_flag.lock() {
                *guard = Some(cancel.clone());
            }

            rt.set_progress(TaskProgressSnapshot {
                active: true,
                stage: "downloading".to_string(),
                theme_id: Some(req.id),
                theme_title: req.catalog_title.clone(),
                downloaded_bytes: 0,
                total_bytes: None,
                message: "正在下载 CIA 主题包…".to_string(),
            });

            let themes_dir = PathBuf::from(&req.themes_dir);
            let tmp_cia = temp_download_path(&themes_dir, req.id);

            let dl_res = rt.tokio.block_on(download_to_file(
                rt.hshop.http(),
                validated_url.as_str(),
                &tmp_cia,
                &cancel,
                |downloaded, total| rt.update_bytes(downloaded, total),
            ));

            if let Err(err) = dl_res {
                let _ = std::fs::remove_file(&tmp_cia);
                rt.set_progress(TaskProgressSnapshot {
                    active: false,
                    stage: "error".to_string(),
                    theme_id: Some(req.id),
                    theme_title: req.catalog_title,
                    downloaded_bytes: 0,
                    total_bytes: None,
                    message: err.to_string(),
                });
                return Err(err.to_string());
            }

            rt.set_progress(TaskProgressSnapshot {
                active: true,
                stage: "unpacking".to_string(),
                theme_id: Some(req.id),
                theme_title: req.catalog_title.clone(),
                downloaded_bytes: 0,
                total_bytes: None,
                message: "正在三级解包 CIA → NCCH → RomFS → ZIP…".to_string(),
            });

            let unpacked_res = unpack_theme_file(&tmp_cia);
            let _ = std::fs::remove_file(&tmp_cia);

            let unpacked = match unpacked_res {
                Ok(theme) => theme,
                Err(err) => {
                    rt.set_progress(TaskProgressSnapshot {
                        active: false,
                        stage: "error".to_string(),
                        theme_id: Some(req.id),
                        theme_title: req.catalog_title,
                        downloaded_bytes: 0,
                        total_bytes: None,
                        message: err.to_string(),
                    });
                    return Err(err.to_string());
                }
            };

            rt.set_progress(TaskProgressSnapshot {
                active: true,
                stage: "installing".to_string(),
                theme_id: Some(req.id),
                theme_title: req.catalog_title.clone(),
                downloaded_bytes: 0,
                total_bytes: None,
                message: "正在写入 GammaOS Themes 目录…".to_string(),
            });

            // Fetch theme-preview PNG as a fallback if the unpacked archive has no preview.png.
            let fallback_preview_png = if unpacked.preview_png.is_none() {
                req.preview_url.as_deref().and_then(|url| {
                    rt.tokio.block_on(async {
                        let resp = rt.hshop.http().get(url).send().await.ok()?;
                        if resp.status().is_success() {
                            resp.bytes().await.ok().map(|b| b.to_vec())
                        } else {
                            None
                        }
                    })
                })
            } else {
                None
            };

            let meta = InstallMetadata {
                catalog_title: Some(req.catalog_title.clone()),
                region_tag: Some(req.region_tag),
                source_id: Some(req.id),
                append_region_tag: req.append_region_tag,
                fallback_preview_png,
            };
            let policy = parse_conflict_policy(&req.conflict_policy);

            let outcome = install_unpacked_theme(&themes_dir, &unpacked, &meta, policy)
                .map_err(|e| e.to_string())?;

            let final_stage = match &outcome {
                InstallOutcome::Installed { .. } => "done",
                InstallOutcome::Conflict { .. } => "conflict",
            };
            let final_msg = match &outcome {
                InstallOutcome::Installed { folder_name, .. } => {
                    format!("已安装到 Themes/{folder_name}")
                }
                InstallOutcome::Conflict {
                    existing_folder_name,
                    ..
                } => format!("目录已存在：{existing_folder_name}，等待确认"),
            };

            rt.set_progress(TaskProgressSnapshot {
                active: false,
                stage: final_stage.to_string(),
                theme_id: Some(req.id),
                theme_title: req.catalog_title,
                downloaded_bytes: 0,
                total_bytes: None,
                message: final_msg,
            });

            serde_json::to_string(&outcome).map_err(|e| e.to_string())
        })
        .await
    }

    /// Returns a JSON snapshot of the active download/unpack task progress.
    pub fn get_task_progress() -> String {
        let rt = HubRuntime::global();
        let snap = rt
            .progress
            .lock()
            .map(|g| g.clone())
            .unwrap_or_default();
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    }

    /// Signals cancellation for the currently running download task, if any.
    pub fn cancel_active_task() -> bool {
        let rt = HubRuntime::global();
        if let Ok(guard) = rt.cancel_flag.lock()
            && let Some(flag) = guard.as_ref()
        {
            flag.store(true, Ordering::Relaxed);
            return true;
        }
        false
    }

    /// Resolves a previously staged install conflict (`overwrite`, `keep_both`, or `cancel`).
    pub async fn resolve_conflict(
        themes_dir: String,
        staged_dir: String,
        target_folder_name: String,
        resolution: String,
    ) -> Result<String, String> {
        run_blocking(move || {
            let res = resolve_install_conflict(
                Path::new(&themes_dir),
                &staged_dir,
                &target_folder_name,
                parse_conflict_resolution(&resolution),
            )
            .map_err(|e| e.to_string())?;
            serde_json::to_string(&res).map_err(|e| e.to_string())
        })
        .await
    }

    /// Unpacks and installs a local `.cia` or `.zip` theme file from disk.
    pub async fn import_local_package(
        file_path: String,
        themes_dir: String,
        append_region_tag: bool,
        conflict_policy: String,
    ) -> Result<String, String> {
        run_blocking(move || {
            let unpacked = unpack_theme_file(&file_path).map_err(|e| e.to_string())?;
            let fallback_stem = Path::new(&file_path)
                .file_stem()
                .map(|s| s.to_string_lossy().to_string());
            let meta = InstallMetadata {
                catalog_title: fallback_stem,
                region_tag: None,
                source_id: None,
                append_region_tag,
                fallback_preview_png: None,
            };
            let outcome = install_unpacked_theme(
                Path::new(&themes_dir),
                &unpacked,
                &meta,
                parse_conflict_policy(&conflict_policy),
            )
            .map_err(|e| e.to_string())?;
            serde_json::to_string(&outcome).map_err(|e| e.to_string())
        })
        .await
    }

    /// Scans the GammaOS `Themes/` directory and returns installed themes as JSON.
    pub async fn scan_installed(themes_dir: String) -> Result<String, String> {
        run_blocking(move || {
            let themes = scan_installed_themes(Path::new(&themes_dir)).map_err(|e| e.to_string())?;
            serde_json::to_string(&themes).map_err(|e| e.to_string())
        })
        .await
    }

    /// Deletes an installed theme folder inside `themes_dir`.
    pub async fn delete_installed(themes_dir: String, folder_name: String) -> Result<bool, String> {
        run_blocking(move || {
            delete_installed_theme(Path::new(&themes_dir), &folder_name)
                .map(|_| true)
                .map_err(|e| e.to_string())
        })
        .await
    }

    /// Renames an installed theme folder inside `themes_dir`, returning the sanitized new name.
    pub async fn rename_installed(
        themes_dir: String,
        old_name: String,
        new_name: String,
    ) -> Result<String, String> {
        run_blocking(move || {
            rename_installed_theme(Path::new(&themes_dir), &old_name, &new_name)
                .map_err(|e| e.to_string())
        })
        .await
    }

    /// Returns storage permission status, default `Themes` path, and discovered storage candidates.
    pub fn storage_info() -> String {
        let payload = StorageInfoPayload {
            permission: check_storage_permission(),
            default_dir: default_themes_dir(),
            candidates: discover_storage_candidates(),
        };
        serde_json::to_string(&payload).unwrap_or_else(|_| "{}".to_string())
    }

    /// Opens Android's "All Files Access" settings page so the user can grant `MANAGE_EXTERNAL_STORAGE`.
    pub fn open_storage_settings() -> Result<bool, String> {
        open_storage_permission_settings().map(|_| true)
    }

    /// Returns Android display topology (`displayCount`, `hasSecondaryDisplay`, `isDualStackWindow`, etc.).
    pub fn display_info() -> String {
        serde_json::to_string(&get_display_info()).unwrap_or_else(|_| "{}".to_string())
    }

    /// Syncs the currently focused theme preview & progress to a secondary physical display (`Presentation`)
    /// on 2-display GammaOS handhelds. Downloads and caches remote preview PNGs on disk when needed.
    pub async fn sync_secondary_screen(payload_json: String) -> Result<bool, String> {
        #[derive(Debug, Deserialize)]
        #[serde(rename_all = "camelCase")]
        struct SecondarySyncRequest {
            enabled: bool,
            #[serde(default)]
            title: String,
            #[serde(default)]
            subtitle: String,
            #[serde(default)]
            region_tag: String,
            #[serde(default)]
            badges: String,
            #[serde(default)]
            status_text: String,
            #[serde(default = "default_neg_one")]
            progress_percent: i32,
            #[serde(default)]
            image_url: Option<String>,
            #[serde(default)]
            local_image_path: Option<String>,
        }
        fn default_neg_one() -> i32 {
            -1
        }

        run_blocking(move || {
            let req: SecondarySyncRequest =
                serde_json::from_str(&payload_json).map_err(|e| format!("invalid payload: {e}"))?;

            if !req.enabled {
                let clear = SecondaryPreviewUpdate {
                    enabled: false,
                    progress_percent: -1,
                    ..SecondaryPreviewUpdate::default()
                };
                return update_secondary_display(&clear);
            }

            let info = get_display_info();
            if !info.has_secondary_display {
                return Ok(false);
            }

            let resolved_image_path = if let Some(local) = req.local_image_path
                && !local.trim().is_empty()
                && Path::new(&local).is_file()
            {
                local
            } else if let Some(url) = req.image_url
                && !url.trim().is_empty()
            {
                cache_preview_image(&url).unwrap_or_default()
            } else {
                String::new()
            };

            let update = SecondaryPreviewUpdate {
                enabled: true,
                title: req.title,
                subtitle: req.subtitle,
                region_tag: req.region_tag,
                badges: req.badges,
                status_text: req.status_text,
                progress_percent: req.progress_percent,
                image_path: resolved_image_path,
            };
            update_secondary_display(&update)
        })
        .await
    }

    /// Swaps the main Activity and secondary Presentation between physical displays on 2-display devices.
    pub fn swap_hardware_displays() -> Result<bool, String> {
        swap_hardware_displays()
    }
}

fn cache_preview_image(url: &str) -> Option<String> {
    use std::collections::hash_map::DefaultHasher;
    use std::hash::{Hash, Hasher};

    let mut hasher = DefaultHasher::new();
    url.hash(&mut hasher);
    let key = format!("{:016x}.png", hasher.finish());

    let dir = std::env::temp_dir().join("gamma-theme-hub-previews");
    std::fs::create_dir_all(&dir).ok()?;
    let path = dir.join(key);

    if let Ok(meta) = std::fs::metadata(&path)
        && meta.len() > 0
    {
        return Some(path.to_string_lossy().to_string());
    }

    let rt = HubRuntime::global();
    let bytes = rt.tokio.block_on(async {
        let resp = rt.hshop.http().get(url).send().await.ok()?;
        if resp.status().is_success() {
            resp.bytes().await.ok()
        } else {
            None
        }
    })?;

    if bytes.is_empty() {
        return None;
    }

    let tmp = dir.join(format!(".tmp_{}", std::process::id()));
    std::fs::write(&tmp, &bytes).ok()?;
    let _ = std::fs::rename(&tmp, &path);
    if path.is_file() {
        Some(path.to_string_lossy().to_string())
    } else {
        None
    }
}
