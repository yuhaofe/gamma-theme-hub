use std::fs;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use ctr_unpacker::UnpackedTheme;
use serde::{Deserialize, Serialize};
use theme_sources::naming::{build_theme_folder_name, sanitize_folder_name, unique_alternative_name};

use crate::{Result, StorageError};

/// How to handle an install when `<themes_dir>/<folder_name>` already exists.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ConflictPolicy {
    /// Stage unpacked files and return `InstallOutcome::Conflict` so the UI asks the user.
    Ask,
    /// Replace the existing folder atomically.
    Overwrite,
    /// Automatically choose a unique suffix (`Name (2)`).
    KeepBoth,
}

/// User decision for a previously staged `InstallOutcome::Conflict`.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ConflictResolution {
    Overwrite,
    KeepBoth,
    Cancel,
}

/// Optional metadata passed alongside an unpacked theme to produce an ideal folder name.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InstallMetadata {
    pub catalog_title: Option<String>,
    pub region_tag: Option<String>,
    pub source_id: Option<u32>,
    pub append_region_tag: bool,
    pub fallback_preview_png: Option<Vec<u8>>,
}

/// Result of attempting to install an unpacked theme into GammaOS `Themes/`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "status", rename_all = "snake_case")]
pub enum InstallOutcome {
    Installed {
        folder_name: String,
        folder_path: String,
        display_name: String,
        has_bgm: bool,
        has_smdh: bool,
    },
    Conflict {
        existing_folder_name: String,
        existing_path: String,
        suggested_alt_name: String,
        staged_dir: String,
        display_name: String,
        has_bgm: bool,
        has_smdh: bool,
    },
}

fn write_unpacked_to_staging(
    themes_dir: &Path,
    theme: &UnpackedTheme,
    fallback_preview_png: Option<&[u8]>,
) -> Result<PathBuf> {
    fs::create_dir_all(themes_dir)?;
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let staging_name = format!(".staging_{nanos}");
    let staging_dir = themes_dir.join(staging_name);
    fs::create_dir_all(&staging_dir)?;

    let write_res = (|| -> std::io::Result<()> {
        fs::write(staging_dir.join("body_LZ.bin"), &theme.body_lz)?;
        if let Some(bgm) = &theme.bgm_bcstm {
            fs::write(staging_dir.join("bgm.bcstm"), bgm)?;
        }
        if let Some(smdh) = &theme.info_smdh {
            fs::write(staging_dir.join("info.smdh"), smdh)?;
        }
        if let Some(preview) = theme.preview_png.as_deref().or(fallback_preview_png) {
            fs::write(staging_dir.join("preview.png"), preview)?;
        }
        Ok(())
    })();

    if let Err(err) = write_res {
        let _ = fs::remove_dir_all(&staging_dir);
        return Err(StorageError::Io(err));
    }

    Ok(staging_dir)
}

/// Stages and installs an `UnpackedTheme` into `<themes_dir>/<folder_name>/`.
///
/// When `policy == ConflictPolicy::Ask` and the target directory already exists, the unpacked
/// files remain ready in `.staging_*` and `InstallOutcome::Conflict` is returned so the UI can
/// ask the user to overwrite, keep both, or cancel without re-downloading.
pub fn install_unpacked_theme(
    themes_dir: &Path,
    theme: &UnpackedTheme,
    meta: &InstallMetadata,
    policy: ConflictPolicy,
) -> Result<InstallOutcome> {
    let smdh = theme.parsed_smdh();
    let smdh_title = smdh.as_ref().and_then(|s| s.preferred_title());

    let folder_name = build_theme_folder_name(
        smdh_title,
        meta.catalog_title.as_deref(),
        theme.suggested_name.as_deref(),
        meta.source_id,
        meta.region_tag.as_deref(),
        meta.append_region_tag,
    );
    let display_name = smdh_title
        .or(meta.catalog_title.as_deref())
        .unwrap_or(&folder_name)
        .to_string();

    let staging_dir =
        write_unpacked_to_staging(themes_dir, theme, meta.fallback_preview_png.as_deref())?;
    let target_dir = themes_dir.join(&folder_name);

    if target_dir.exists() {
        match policy {
            ConflictPolicy::Ask => {
                let suggested_alt_name = unique_alternative_name(themes_dir, &folder_name);
                return Ok(InstallOutcome::Conflict {
                    existing_folder_name: folder_name,
                    existing_path: target_dir.to_string_lossy().to_string(),
                    suggested_alt_name,
                    staged_dir: staging_dir
                        .file_name()
                        .unwrap()
                        .to_string_lossy()
                        .to_string(),
                    display_name,
                    has_bgm: theme.has_bgm(),
                    has_smdh: theme.info_smdh.is_some(),
                });
            }
            ConflictPolicy::Overwrite => {
                fs::remove_dir_all(&target_dir)?;
                fs::rename(&staging_dir, &target_dir)?;
                return Ok(InstallOutcome::Installed {
                    folder_name,
                    folder_path: target_dir.to_string_lossy().to_string(),
                    display_name,
                    has_bgm: theme.has_bgm(),
                    has_smdh: theme.info_smdh.is_some(),
                });
            }
            ConflictPolicy::KeepBoth => {
                let alt_name = unique_alternative_name(themes_dir, &folder_name);
                let alt_dir = themes_dir.join(&alt_name);
                fs::rename(&staging_dir, &alt_dir)?;
                return Ok(InstallOutcome::Installed {
                    folder_name: alt_name,
                    folder_path: alt_dir.to_string_lossy().to_string(),
                    display_name,
                    has_bgm: theme.has_bgm(),
                    has_smdh: theme.info_smdh.is_some(),
                });
            }
        }
    }

    fs::rename(&staging_dir, &target_dir)?;
    Ok(InstallOutcome::Installed {
        folder_name,
        folder_path: target_dir.to_string_lossy().to_string(),
        display_name,
        has_bgm: theme.has_bgm(),
        has_smdh: theme.info_smdh.is_some(),
    })
}

/// Finalizes or cancels a previously staged theme installation after user confirmation.
pub fn resolve_install_conflict(
    themes_dir: &Path,
    staged_dir_name: &str,
    target_folder_name: &str,
    resolution: ConflictResolution,
) -> Result<Option<InstallOutcome>> {
    if !staged_dir_name.starts_with(".staging_")
        || staged_dir_name.contains('/')
        || staged_dir_name.contains('\\')
    {
        return Err(StorageError::MissingStaging(staged_dir_name.to_string()));
    }
    let staged_path = themes_dir.join(staged_dir_name);
    if !staged_path.is_dir() {
        return Err(StorageError::MissingStaging(staged_dir_name.to_string()));
    }

    if resolution == ConflictResolution::Cancel {
        let _ = fs::remove_dir_all(&staged_path);
        return Ok(None);
    }

    let clean_target = sanitize_folder_name(target_folder_name);
    let final_name = match resolution {
        ConflictResolution::Overwrite => {
            let existing = themes_dir.join(&clean_target);
            if existing.exists() {
                fs::remove_dir_all(&existing)?;
            }
            clean_target
        }
        ConflictResolution::KeepBoth => unique_alternative_name(themes_dir, &clean_target),
        ConflictResolution::Cancel => unreachable!(),
    };

    let final_path = themes_dir.join(&final_name);
    let has_bgm = staged_path.join("bgm.bcstm").exists();
    let has_smdh = staged_path.join("info.smdh").exists();
    fs::rename(&staged_path, &final_path)?;

    Ok(Some(InstallOutcome::Installed {
        display_name: final_name.clone(),
        folder_name: final_name,
        folder_path: final_path.to_string_lossy().to_string(),
        has_bgm,
        has_smdh,
    }))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{delete_installed_theme, scan_installed_themes};

    fn sample_theme() -> UnpackedTheme {
        UnpackedTheme {
            body_lz: b"\x11sample_body".to_vec(),
            bgm_bcstm: Some(b"CSTMsample_bgm".to_vec()),
            info_smdh: None,
            preview_png: Some(b"\x89PNGpreview".to_vec()),
            suggested_name: Some("Sample".to_string()),
        }
    }

    #[test]
    fn handles_install_conflict_prompt_and_resolution() {
        let tmp = tempfile::tempdir().unwrap();
        let themes_dir = tmp.path().join("Themes");
        let theme = sample_theme();
        let meta = InstallMetadata {
            catalog_title: Some("动物森友会：豆狸".to_string()),
            region_tag: Some("JPN".to_string()),
            source_id: Some(15493),
            append_region_tag: true,
            fallback_preview_png: None,
        };

        // First install succeeds directly.
        let first = install_unpacked_theme(&themes_dir, &theme, &meta, ConflictPolicy::Ask).unwrap();
        let installed_name = match first {
            InstallOutcome::Installed { folder_name, .. } => folder_name,
            other => panic!("expected Installed, got {other:?}"),
        };
        assert_eq!(installed_name, "动物森友会：豆狸 [JPN]");

        // Second install returns Conflict with staged_dir ready.
        let second =
            install_unpacked_theme(&themes_dir, &theme, &meta, ConflictPolicy::Ask).unwrap();
        let (staged, existing, alt) = match second {
            InstallOutcome::Conflict {
                staged_dir,
                existing_folder_name,
                suggested_alt_name,
                ..
            } => (staged_dir, existing_folder_name, suggested_alt_name),
            other => panic!("expected Conflict, got {other:?}"),
        };
        assert_eq!(existing, "动物森友会：豆狸 [JPN]");
        assert_eq!(alt, "动物森友会：豆狸 [JPN] (2)");

        // Resolve with KeepBoth.
        let resolved = resolve_install_conflict(
            &themes_dir,
            &staged,
            &existing,
            ConflictResolution::KeepBoth,
        )
        .unwrap()
        .expect("should produce Installed");
        assert!(matches!(resolved, InstallOutcome::Installed { folder_name, .. } if folder_name == alt));

        // Verify scanner finds both installed themes and skips hidden dirs.
        let installed = scan_installed_themes(&themes_dir).unwrap();
        assert_eq!(installed.len(), 2);
        assert!(installed[0].has_bgm);

        // Delete one and re-scan.
        delete_installed_theme(&themes_dir, &alt).unwrap();
        assert_eq!(scan_installed_themes(&themes_dir).unwrap().len(), 1);
    }
}
