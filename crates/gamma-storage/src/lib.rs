//! GammaOS 3DS `Themes/` directory scanner, atomic installer with conflict resolution,
//! and Android storage permission / mount discovery bridge.

pub mod android_bridge;
pub mod installer;
pub mod storage_roots;

use std::fs;
use std::path::{Path, PathBuf};

use ctr_unpacker::smdh::SmdhInfo;
use serde::{Deserialize, Serialize};
use thiserror::Error;
use theme_sources::naming::sanitize_folder_name;

#[derive(Debug, Error)]
pub enum StorageError {
    #[error("invalid theme folder name: {0}")]
    InvalidFolderName(String),

    #[error("theme folder already exists: {0}")]
    AlreadyExists(String),

    #[error("theme folder not found: {0}")]
    NotFound(String),

    #[error("staging directory not found or expired: {0}")]
    MissingStaging(String),

    #[error("unpack error: {0}")]
    Unpack(#[from] ctr_unpacker::error::UnpackError),

    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
}

pub type Result<T> = std::result::Result<T, StorageError>;

/// Metadata for a 3DS theme currently installed in GammaOS `Themes/<name>/`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InstalledTheme {
    pub folder_name: String,
    pub folder_path: String,
    pub display_name: String,
    pub author: Option<String>,
    pub has_bgm: bool,
    pub has_smdh: bool,
    pub has_preview: bool,
    pub preview_path: Option<String>,
    pub total_bytes: u64,
}

fn validate_single_segment(name: &str) -> Result<()> {
    if name.is_empty()
        || name == "."
        || name == ".."
        || name.contains('/')
        || name.contains('\\')
        || name.starts_with(".staging_")
    {
        return Err(StorageError::InvalidFolderName(name.to_string()));
    }
    Ok(())
}

fn dir_size(path: &Path) -> u64 {
    let Ok(rd) = fs::read_dir(path) else {
        return 0;
    };
    let mut sum = 0u64;
    for entry in rd.flatten() {
        if let Ok(meta) = entry.metadata()
            && meta.is_file()
        {
            sum += meta.len();
        }
    }
    sum
}

/// Scans `<themes_dir>` for valid GammaOS 3DS themes (directories containing `body_LZ.bin`).
pub fn scan_installed_themes(themes_dir: &Path) -> Result<Vec<InstalledTheme>> {
    if !themes_dir.exists() {
        return Ok(Vec::new());
    }

    let mut result = Vec::new();
    for entry in fs::read_dir(themes_dir)? {
        let entry = entry?;
        let path = entry.path();
        if !path.is_dir() {
            continue;
        }
        let folder_name = entry.file_name().to_string_lossy().to_string();
        if folder_name.starts_with('.') {
            continue;
        }

        // Case-insensitive check for `body_LZ.bin` inside the theme folder.
        let mut has_body = false;
        let mut has_bgm = false;
        let mut smdh_path: Option<PathBuf> = None;
        let mut preview_path: Option<PathBuf> = None;

        if let Ok(sub) = fs::read_dir(&path) {
            for f in sub.flatten() {
                let fname = f.file_name().to_string_lossy().to_string();
                match fname.to_ascii_lowercase().as_str() {
                    "body_lz.bin" => has_body = true,
                    "bgm.bcstm" => has_bgm = true,
                    "info.smdh" => smdh_path = Some(f.path()),
                    "preview.png" => preview_path = Some(f.path()),
                    _ => {}
                }
            }
        }

        if !has_body {
            continue;
        }

        let smdh = smdh_path
            .as_ref()
            .and_then(|p| fs::read(p).ok())
            .and_then(|b| SmdhInfo::parse(&b).ok());

        let display_name = smdh
            .as_ref()
            .and_then(|s| s.preferred_title().map(|t| t.to_string()))
            .unwrap_or_else(|| folder_name.clone());
        let author = smdh
            .as_ref()
            .and_then(|s| s.preferred_author().map(|a| a.to_string()));

        result.push(InstalledTheme {
            folder_name,
            folder_path: path.to_string_lossy().to_string(),
            display_name,
            author,
            has_bgm,
            has_smdh: smdh_path.is_some(),
            has_preview: preview_path.is_some(),
            preview_path: preview_path.map(|p| p.to_string_lossy().to_string()),
            total_bytes: dir_size(&path),
        });
    }

    result.sort_by(|a, b| a.display_name.to_lowercase().cmp(&b.display_name.to_lowercase()));
    Ok(result)
}

/// Deletes an installed theme folder inside `<themes_dir>`.
pub fn delete_installed_theme(themes_dir: &Path, folder_name: &str) -> Result<()> {
    validate_single_segment(folder_name)?;
    let target = themes_dir.join(folder_name);
    if !target.is_dir() {
        return Err(StorageError::NotFound(folder_name.to_string()));
    }
    fs::remove_dir_all(&target)?;
    Ok(())
}

/// Renames an installed theme folder inside `<themes_dir>` using Unicode-safe sanitization.
pub fn rename_installed_theme(
    themes_dir: &Path,
    old_name: &str,
    new_name_raw: &str,
) -> Result<String> {
    validate_single_segment(old_name)?;
    let new_name = sanitize_folder_name(new_name_raw);
    validate_single_segment(&new_name)?;

    let src = themes_dir.join(old_name);
    if !src.is_dir() {
        return Err(StorageError::NotFound(old_name.to_string()));
    }
    let dst = themes_dir.join(&new_name);
    if dst.exists() {
        return Err(StorageError::AlreadyExists(new_name));
    }
    fs::rename(&src, &dst)?;
    Ok(new_name)
}
