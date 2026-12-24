use std::io::{Cursor, Read};

use zip::ZipArchive;

use crate::error::{Result, UnpackError};
use crate::UnpackedTheme;

/// Safety cap per extracted file (32 MiB is well above any 3DS theme asset).
const MAX_SINGLE_FILE_BYTES: u64 = 32 * 1024 * 1024;

pub fn is_zip_magic(bytes: &[u8]) -> bool {
    bytes.len() >= 4 && &bytes[0..4] == b"PK\x03\x04"
}

/// Safely unpacks an Anemone3DS / 3DS theme `.zip` archive into normalized GammaOS assets.
pub fn extract_theme_zip(zip_bytes: &[u8], fallback_name: Option<String>) -> Result<UnpackedTheme> {
    let cursor = Cursor::new(zip_bytes);
    let mut archive = ZipArchive::new(cursor)?;

    let mut body_lz: Option<Vec<u8>> = None;
    let mut bgm_bcstm: Option<Vec<u8>> = None;
    let mut info_smdh: Option<Vec<u8>> = None;
    let mut preview_png: Option<Vec<u8>> = None;
    let mut inferred_folder_name: Option<String> = None;

    for i in 0..archive.len() {
        let mut file = archive.by_index(i)?;
        if file.is_dir() {
            continue;
        }
        let raw_name = file.name().to_string();
        if raw_name.contains("..") || raw_name.starts_with('/') || raw_name.starts_with('\\') {
            return Err(UnpackError::UnsafeArchivePath(raw_name));
        }

        let normalized_path = raw_name.replace('\\', "/");
        let parts: Vec<&str> = normalized_path
            .split('/')
            .filter(|s| !s.is_empty())
            .collect();
        let Some(&basename) = parts.last() else {
            continue;
        };
        if parts.len() >= 2 && inferred_folder_name.is_none() {
            inferred_folder_name = Some(parts[0].to_string());
        }

        let lower = basename.to_ascii_lowercase();
        let target_slot = match lower.as_str() {
            "body_lz.bin" => Some(&mut body_lz),
            "bgm.bcstm" => Some(&mut bgm_bcstm),
            "info.smdh" => Some(&mut info_smdh),
            "preview.png" => Some(&mut preview_png),
            _ => None,
        };

        let Some(slot) = target_slot else {
            continue;
        };

        if file.size() > MAX_SINGLE_FILE_BYTES {
            return Err(UnpackError::EntryTooLarge {
                entry: raw_name,
                limit: MAX_SINGLE_FILE_BYTES,
            });
        }

        let mut buf = Vec::with_capacity(file.size() as usize);
        let mut limited = (&mut file).take(MAX_SINGLE_FILE_BYTES + 1);
        limited.read_to_end(&mut buf)?;
        if buf.len() as u64 > MAX_SINGLE_FILE_BYTES {
            return Err(UnpackError::EntryTooLarge {
                entry: raw_name,
                limit: MAX_SINGLE_FILE_BYTES,
            });
        }
        *slot = Some(buf);
    }

    let body_lz = body_lz
        .filter(|b| !b.is_empty())
        .ok_or(UnpackError::MissingBodyLz)?;

    Ok(UnpackedTheme {
        body_lz,
        bgm_bcstm: bgm_bcstm.filter(|b| !b.is_empty()),
        info_smdh: info_smdh.filter(|b| !b.is_empty()),
        preview_png: preview_png.filter(|b| !b.is_empty()),
        suggested_name: fallback_name.or(inferred_folder_name),
    })
}
