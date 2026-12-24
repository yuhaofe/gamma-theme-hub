use std::fs;
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

/// A discovered storage location where GammaOS scans `Themes/<name>/body_LZ.bin`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StorageCandidate {
    pub label: String,
    pub path: String,
    pub is_sd_card: bool,
    pub exists: bool,
    pub writable: bool,
}

fn check_writable(dir: &Path) -> bool {
    let probe_dir = if dir.exists() {
        dir.to_path_buf()
    } else if let Some(parent) = dir.parent() {
        if parent.exists() {
            parent.to_path_buf()
        } else {
            return false;
        }
    } else {
        return false;
    };

    let probe_file = probe_dir.join(".gamma_theme_hub_write_probe");
    if fs::write(&probe_file, b"ok").is_ok() {
        let _ = fs::remove_file(&probe_file);
        true
    } else {
        false
    }
}

/// Discovers GammaOS `Themes` target directories on Android (internal storage + removable SD cards)
/// or provides a clean local fallback path on desktop/test environments.
pub fn discover_storage_candidates() -> Vec<StorageCandidate> {
    let mut candidates = Vec::new();

    #[cfg(target_os = "android")]
    {
        let internal = PathBuf::from("/storage/emulated/0/Themes");
        candidates.push(StorageCandidate {
            label: "内置存储 (Internal Storage/Themes)".to_string(),
            path: internal.to_string_lossy().to_string(),
            is_sd_card: false,
            exists: internal.exists(),
            writable: check_writable(&internal),
        });

        if let Ok(entries) = fs::read_dir("/storage") {
            for entry in entries.flatten() {
                let name = entry.file_name().to_string_lossy().to_string();
                if name == "emulated" || name == "self" || name.starts_with('.') {
                    continue;
                }
                let root = entry.path();
                if !root.is_dir() {
                    continue;
                }
                let sd_themes = root.join("Themes");
                candidates.push(StorageCandidate {
                    label: format!("外置 SD 卡 ({name}/Themes)"),
                    path: sd_themes.to_string_lossy().to_string(),
                    is_sd_card: true,
                    exists: sd_themes.exists(),
                    writable: check_writable(&sd_themes),
                });
            }
        }
    }

    #[cfg(not(target_os = "android"))]
    {
        let home = std::env::var("HOME")
            .map(PathBuf::from)
            .unwrap_or_else(|_| std::env::temp_dir());
        let local_themes = home.join("GammaOS-Themes");
        candidates.push(StorageCandidate {
            label: "本地测试目录 (GammaOS-Themes)".to_string(),
            path: local_themes.to_string_lossy().to_string(),
            is_sd_card: false,
            exists: local_themes.exists(),
            writable: check_writable(&local_themes),
        });
    }

    candidates
}

/// Returns the default `Themes` directory path (prefers writable SD card if present,
/// otherwise internal storage `/storage/emulated/0/Themes`).
pub fn default_themes_dir() -> String {
    let candidates = discover_storage_candidates();
    if let Some(sd) = candidates.iter().find(|c| c.is_sd_card && c.writable) {
        return sd.path.clone();
    }
    candidates
        .into_iter()
        .next()
        .map(|c| c.path)
        .unwrap_or_else(|| "/storage/emulated/0/Themes".to_string())
}
