//! Thin JNI bridge for the Kotlin + Jetpack Compose Android app (`com.yuhaofe.gammathemehub`).
//!
//! All methods return a JSON envelope `{"ok": true, "data": ...}` or `{"ok": false, "error": "..."}`
//! so Rust never throws unhandled Java exceptions across the FFI boundary.

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};

use ctr_unpacker::unpack_theme_file;
use gamma_storage::installer::{
    ConflictPolicy, ConflictResolution, InstallMetadata, InstallOutcome, install_unpacked_theme,
    resolve_install_conflict,
};
use gamma_storage::storage_roots::{StorageCandidate, default_themes_dir, discover_storage_candidates};
use gamma_storage::{delete_installed_theme, rename_installed_theme, scan_installed_themes};
use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jstring};
use serde::{Deserialize, Serialize};
use theme_sources::downloader::download_to_file;
use theme_sources::hshop::{HShopClient, validate_hshop_download_url};
use theme_sources::{Region, SortBy, SortOrder};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TaskProgressSnapshot {
    pub active: bool,
    pub stage: String,
    pub theme_id: Option<u32>,
    pub theme_title: String,
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub message: String,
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
    cache_dir: Option<String>,
    append_region_tag: bool,
    conflict_policy: String,
    preview_url: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct StorageCandidatesPayload {
    default_dir: String,
    candidates: Vec<StorageCandidate>,
}

#[derive(Debug, Serialize)]
struct Envelope<T: Serialize> {
    ok: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    data: Option<T>,
    #[serde(skip_serializing_if = "Option::is_none")]
    error: Option<String>,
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

fn temp_download_path(cache_dir: Option<&str>, themes_dir: &Path, id: u32) -> PathBuf {
    if let Some(dir) = cache_dir
        && !dir.trim().is_empty()
    {
        let candidate = PathBuf::from(dir).join("gamma-theme-hub-cache");
        if std::fs::create_dir_all(&candidate).is_ok() {
            return candidate.join(format!("theme_{id}.cia"));
        }
    }
    let fallback = std::env::temp_dir().join("gamma-theme-hub-cache");
    if std::fs::create_dir_all(&fallback).is_ok() {
        fallback.join(format!("theme_{id}.cia"))
    } else {
        let _ = std::fs::create_dir_all(themes_dir);
        themes_dir.join(format!(".dl_{id}.cia"))
    }
}

fn ok_json<T: Serialize>(data: T) -> String {
    serde_json::to_string(&Envelope {
        ok: true,
        data: Some(data),
        error: None,
    })
    .unwrap_or_else(|e| err_json(e.to_string()))
}

fn err_json(msg: impl Into<String>) -> String {
    serde_json::to_string(&Envelope::<()> {
        ok: false,
        data: None,
        error: Some(msg.into()),
    })
    .unwrap_or_else(|_| r#"{"ok":false,"error":"serialization error"}"#.to_string())
}

fn read_jstring(env: &mut JNIEnv, value: JString) -> Result<String, String> {
    env.get_string(&value)
        .map(|s| s.into())
        .map_err(|e| format!("JNI string read error: {e}"))
}

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn run_envelope<T: Serialize>(f: impl FnOnce() -> Result<T, String>) -> String {
    match std::panic::catch_unwind(std::panic::AssertUnwindSafe(f)) {
        Ok(Ok(data)) => ok_json(data),
        Ok(Err(err)) => err_json(err),
        Err(_) => err_json("internal Rust panic"),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeListThemes<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    region: JString<'local>,
    offset: jint,
    count: jint,
    sort_by: JString<'local>,
    sort_order: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let region_s = read_jstring(&mut env, region)?;
        let sort_by_s = read_jstring(&mut env, sort_by)?;
        let sort_order_s = read_jstring(&mut env, sort_order)?;
        let rt = HubRuntime::global();
        rt.tokio
            .block_on(rt.hshop.list_themes(
                Region::from_slug(&region_s),
                offset.max(0) as usize,
                count.max(1) as usize,
                SortBy::from_str_opt(&sort_by_s),
                SortOrder::from_str_opt(&sort_order_s),
            ))
            .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeSearchThemes<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    query: JString<'local>,
    region: JString<'local>,
    offset: jint,
    count: jint,
) -> jstring {
    let out = run_envelope(|| {
        let query_s = read_jstring(&mut env, query)?;
        let region_s = read_jstring(&mut env, region)?;
        let rt = HubRuntime::global();
        rt.tokio
            .block_on(rt.hshop.search_themes(
                &query_s,
                Region::from_slug(&region_s),
                offset.max(0) as usize,
                count.max(1) as usize,
            ))
            .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeGetThemeDetail<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    id: jint,
) -> jstring {
    let out = run_envelope(|| {
        let rt = HubRuntime::global();
        rt.tokio
            .block_on(rt.hshop.get_theme_detail(id.max(0) as u32))
            .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeValidateDownloadUrl<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    url: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let url_s = read_jstring(&mut env, url)?;
        validate_hshop_download_url(&url_s)
            .map(|u| u.to_string())
            .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeDownloadAndInstall<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    request_json: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let req_str = read_jstring(&mut env, request_json)?;
        let req: DownloadInstallRequest =
            serde_json::from_str(&req_str).map_err(|e| format!("invalid request: {e}"))?;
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
        let tmp_cia = temp_download_path(req.cache_dir.as_deref(), &themes_dir, req.id);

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

        let (final_stage, final_msg) = match &outcome {
            InstallOutcome::Installed { folder_name, .. } => {
                ("done", format!("已安装到 Themes/{folder_name}"))
            }
            InstallOutcome::Conflict {
                existing_folder_name,
                ..
            } => (
                "conflict",
                format!("目录已存在：{existing_folder_name}，等待确认"),
            ),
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

        Ok(outcome)
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeGetTaskProgress<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let rt = HubRuntime::global();
    let snap = rt
        .progress
        .lock()
        .map(|g| g.clone())
        .unwrap_or_default();
    let out = ok_json(snap);
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeCancelActiveTask<
    'local,
>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jboolean {
    let rt = HubRuntime::global();
    if let Ok(guard) = rt.cancel_flag.lock()
        && let Some(flag) = guard.as_ref()
    {
        flag.store(true, Ordering::Relaxed);
        return 1;
    }
    0
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeResolveConflict<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    themes_dir: JString<'local>,
    staged_dir: JString<'local>,
    target_folder_name: JString<'local>,
    resolution: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let themes_dir_s = read_jstring(&mut env, themes_dir)?;
        let staged_dir_s = read_jstring(&mut env, staged_dir)?;
        let target_s = read_jstring(&mut env, target_folder_name)?;
        let res_s = read_jstring(&mut env, resolution)?;
        resolve_install_conflict(
            Path::new(&themes_dir_s),
            &staged_dir_s,
            &target_s,
            parse_conflict_resolution(&res_s),
        )
        .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeImportLocalPackage<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    file_path: JString<'local>,
    themes_dir: JString<'local>,
    append_region_tag: jboolean,
    conflict_policy: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let file_path_s = read_jstring(&mut env, file_path)?;
        let themes_dir_s = read_jstring(&mut env, themes_dir)?;
        let policy_s = read_jstring(&mut env, conflict_policy)?;
        let unpacked = unpack_theme_file(&file_path_s).map_err(|e| e.to_string())?;
        let fallback_stem = Path::new(&file_path_s)
            .file_stem()
            .map(|s| s.to_string_lossy().to_string());
        let meta = InstallMetadata {
            catalog_title: fallback_stem,
            region_tag: None,
            source_id: None,
            append_region_tag: append_region_tag != 0,
            fallback_preview_png: None,
        };
        install_unpacked_theme(
            Path::new(&themes_dir_s),
            &unpacked,
            &meta,
            parse_conflict_policy(&policy_s),
        )
        .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeScanInstalled<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    themes_dir: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let themes_dir_s = read_jstring(&mut env, themes_dir)?;
        scan_installed_themes(Path::new(&themes_dir_s)).map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeDeleteInstalled<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    themes_dir: JString<'local>,
    folder_name: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let themes_dir_s = read_jstring(&mut env, themes_dir)?;
        let folder_s = read_jstring(&mut env, folder_name)?;
        delete_installed_theme(Path::new(&themes_dir_s), &folder_s)
            .map(|_| true)
            .map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeRenameInstalled<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    themes_dir: JString<'local>,
    old_name: JString<'local>,
    new_name: JString<'local>,
) -> jstring {
    let out = run_envelope(|| {
        let themes_dir_s = read_jstring(&mut env, themes_dir)?;
        let old_s = read_jstring(&mut env, old_name)?;
        let new_s = read_jstring(&mut env, new_name)?;
        rename_installed_theme(Path::new(&themes_dir_s), &old_s, &new_s).map_err(|e| e.to_string())
    });
    to_jstring(&env, &out)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_yuhaofe_gammathemehub_nativebridge_RustBridge_nativeStorageCandidates<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let out = run_envelope(|| {
        Ok(StorageCandidatesPayload {
            default_dir: default_themes_dir(),
            candidates: discover_storage_candidates(),
        })
    });
    to_jstring(&env, &out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn envelope_formats_ok_and_error() {
        let ok = ok_json(42);
        assert!(ok.contains("\"ok\":true"));
        assert!(ok.contains("\"data\":42"));

        let err = err_json("boom");
        assert!(err.contains("\"ok\":false"));
        assert!(err.contains("\"error\":\"boom\""));
    }
}
