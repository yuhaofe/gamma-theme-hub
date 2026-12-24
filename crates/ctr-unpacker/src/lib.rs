//! Pure-Rust 3DS theme package unpacker for GammaOS.
//!
//! Supports the full 3-stage unpacking pipeline used by hShop theme installer CIAs:
//! 1. **CIA -> NCCH0** (`cia.rs`): Parses CIA header, TMD chunk records, and Content 0.
//! 2. **NCCH0 -> RomFS** (`ncch.rs`, `romfs.rs`): Parses NCCH header (NoCrypto / zero-key
//!    FixedCryptoKey), IVFC header, and Level 3 RomFS directory/file metadata tables.
//! 3. **RomFS -> GammaOS Theme** (`forwarder.rs`, `zip_extract.rs`, `smdh.rs`): Detects
//!    `/config.ini` File Forwarder payloads (extracting the nested Anemone3DS `.zip`) OR
//!    direct RomFS `body_LZ.bin` layouts, plus direct `.zip` inputs.

pub mod cia;
pub mod error;
pub mod forwarder;
pub mod ncch;
pub mod romfs;
pub mod smdh;
pub mod zip_extract;

use std::path::Path;

use crate::cia::CiaArchive;
use crate::error::{Result, UnpackError};
use crate::forwarder::ForwarderConfig;
use crate::ncch::extract_romfs;
use crate::romfs::RomFs;
use crate::smdh::SmdhInfo;
use crate::zip_extract::{extract_theme_zip, is_zip_magic};

/// Normalized 3DS theme files ready to install into GammaOS `Themes/<name>/`.
#[derive(Debug, Clone)]
pub struct UnpackedTheme {
    pub body_lz: Vec<u8>,
    pub bgm_bcstm: Option<Vec<u8>>,
    pub info_smdh: Option<Vec<u8>>,
    pub preview_png: Option<Vec<u8>>,
    /// Suggested theme name extracted from `config.ini` or ZIP top-level directory.
    pub suggested_name: Option<String>,
}

impl UnpackedTheme {
    /// Parses `info.smdh` if present and valid.
    pub fn parsed_smdh(&self) -> Option<SmdhInfo> {
        self.info_smdh
            .as_deref()
            .and_then(|bytes| SmdhInfo::parse(bytes).ok())
    }

    /// Returns whether the theme contains a valid-looking `bgm.bcstm` audio stream.
    pub fn has_bgm(&self) -> bool {
        self.bgm_bcstm.as_ref().is_some_and(|b| !b.is_empty())
    }
}

/// Unpacks a `.cia` or `.zip` theme file from disk.
pub fn unpack_theme_file(path: impl AsRef<Path>) -> Result<UnpackedTheme> {
    let bytes = std::fs::read(path)?;
    unpack_theme_bytes(&bytes)
}

/// Unpacks raw bytes of either a 3DS `.cia` theme package or an Anemone3DS `.zip` archive.
pub fn unpack_theme_bytes(data: &[u8]) -> Result<UnpackedTheme> {
    if is_zip_magic(data) {
        return extract_theme_zip(data, None);
    }

    // Stage 1: CIA -> NCCH0
    let cia = CiaArchive::parse(data)?;
    let ncch0 = cia.content_slice(0)?;

    // Stage 2: NCCH0 -> RomFS
    let (_ncch_hdr, romfs_bytes) = extract_romfs(ncch0)?;
    let romfs = RomFs::parse(&romfs_bytes)?;

    // Stage 3A: hShop File Forwarder (`/config.ini` + nested payload, typically `.zip`)
    if let Ok(config_bytes) = romfs.read_file("/config.ini") {
        let cfg = ForwarderConfig::parse(config_bytes)?;
        let payload = romfs.read_file(&cfg.location)?;
        let suggested = cfg.suggested_name();

        if is_zip_magic(payload) {
            return extract_theme_zip(payload, suggested);
        }

        // Some forwarders may directly copy a single `body_LZ.bin` file.
        if cfg
            .destination
            .to_ascii_lowercase()
            .ends_with("body_lz.bin")
            && !payload.is_empty()
        {
            return Ok(UnpackedTheme {
                body_lz: payload.to_vec(),
                bgm_bcstm: romfs.read_file("/bgm.bcstm").ok().map(|b| b.to_vec()),
                info_smdh: romfs.read_file("/info.smdh").ok().map(|b| b.to_vec()),
                preview_png: romfs.read_file("/preview.png").ok().map(|b| b.to_vec()),
                suggested_name: suggested,
            });
        }

        return Err(UnpackError::InvalidFormat {
            format: "ForwarderPayload",
            detail: format!(
                "forwarder payload '{}' is neither a ZIP archive nor body_LZ.bin",
                cfg.location
            ),
        });
    }

    // Stage 3B: Direct RomFS theme (`body_LZ.bin` located directly inside RomFS)
    if let Ok(body_lz) = romfs.read_file("/body_LZ.bin") {
        if body_lz.is_empty() {
            return Err(UnpackError::MissingBodyLz);
        }
        return Ok(UnpackedTheme {
            body_lz: body_lz.to_vec(),
            bgm_bcstm: romfs
                .read_file("/bgm.bcstm")
                .ok()
                .filter(|b| !b.is_empty())
                .map(|b| b.to_vec()),
            info_smdh: romfs
                .read_file("/info.smdh")
                .ok()
                .filter(|b| !b.is_empty())
                .map(|b| b.to_vec()),
            preview_png: romfs
                .read_file("/preview.png")
                .ok()
                .filter(|b| !b.is_empty())
                .map(|b| b.to_vec()),
            suggested_name: None,
        });
    }

    // Stage 3C: Fallback — search RomFS for any nested `.zip` file.
    for entry in romfs.files() {
        if entry.path.to_ascii_lowercase().ends_with(".zip") {
            let payload = romfs.read_file(&entry.path)?;
            if is_zip_magic(payload) {
                let stem = entry
                    .path
                    .rsplit('/')
                    .next()
                    .and_then(|s| s.strip_suffix(".zip").or_else(|| s.strip_suffix(".ZIP")))
                    .map(|s| s.to_string());
                return extract_theme_zip(payload, stem);
            }
        }
    }

    Err(UnpackError::MissingBodyLz)
}

#[cfg(test)]
mod tests {
    use super::*;
    use aes::cipher::{KeyIvInit, StreamCipher};
    use ctr::Ctr128BE;
    use std::io::{Cursor, Write};
    use zip::write::SimpleFileOptions;

    type Aes128Ctr = Ctr128BE<aes::Aes128>;

    fn build_smdh(jp_title: &str, en_title: &str, zh_title: &str, author: &str) -> Vec<u8> {
        let mut buf = vec![0u8; 0x36C0];
        buf[0..4].copy_from_slice(b"SMDH");

        let write_slot = |buf: &mut [u8], slot: usize, short: &str, pub_str: &str| {
            let base = 0x08 + slot * 0x200;
            for (i, u) in short.encode_utf16().take(63).enumerate() {
                buf[base + i * 2..base + i * 2 + 2].copy_from_slice(&u.to_le_bytes());
            }
            for (i, u) in pub_str.encode_utf16().take(63).enumerate() {
                buf[base + 0x180 + i * 2..base + 0x180 + i * 2 + 2]
                    .copy_from_slice(&u.to_le_bytes());
            }
        };

        write_slot(&mut buf, smdh::LANG_JAPANESE, jp_title, author);
        write_slot(&mut buf, smdh::LANG_ENGLISH, en_title, author);
        write_slot(&mut buf, smdh::LANG_SIMPLIFIED_CHINESE, zh_title, author);
        buf
    }

    fn build_zip(entries: &[(&str, &[u8])]) -> Vec<u8> {
        let mut cursor = Cursor::new(Vec::new());
        {
            let mut writer = zip::ZipWriter::new(&mut cursor);
            let options = SimpleFileOptions::default();
            for (name, data) in entries {
                writer.start_file(*name, options).unwrap();
                writer.write_all(data).unwrap();
            }
            writer.finish().unwrap();
        }
        cursor.into_inner()
    }

    /// Builds a minimal valid IVFC + Level 3 RomFS with root files.
    fn build_romfs(files: &[(&str, &[u8])]) -> Vec<u8> {
        // Build Level 3 tables first.
        let mut file_meta = Vec::new();
        let mut data_blob = Vec::new();

        // Precompute offsets of each file metadata entry so siblings link cleanly.
        let mut entry_offsets = Vec::new();
        let mut cursor = 0usize;
        for (name, _) in files {
            entry_offsets.push(cursor as u32);
            let name_bytes = name.encode_utf16().count() * 2;
            let aligned_name = (name_bytes + 3) & !3;
            cursor += 0x20 + aligned_name;
        }

        for (idx, (name, content)) in files.iter().enumerate() {
            let data_off = data_blob.len() as u64;
            data_blob.extend_from_slice(content);
            while data_blob.len() % 16 != 0 {
                data_blob.push(0);
            }

            let sibling = entry_offsets
                .get(idx + 1)
                .copied()
                .unwrap_or(0xFFFF_FFFF);
            let name_u16: Vec<u16> = name.encode_utf16().collect();
            let name_len_bytes = (name_u16.len() * 2) as u32;

            file_meta.extend_from_slice(&0u32.to_le_bytes()); // parent = root (0)
            file_meta.extend_from_slice(&sibling.to_le_bytes());
            file_meta.extend_from_slice(&data_off.to_le_bytes());
            file_meta.extend_from_slice(&(content.len() as u64).to_le_bytes());
            file_meta.extend_from_slice(&0xFFFF_FFFFu32.to_le_bytes()); // next bucket
            file_meta.extend_from_slice(&name_len_bytes.to_le_bytes());
            for u in name_u16 {
                file_meta.extend_from_slice(&u.to_le_bytes());
            }
            while file_meta.len() % 4 != 0 {
                file_meta.push(0);
            }
        }

        // Root directory metadata entry (0x18 bytes, empty name).
        let first_file_off = if files.is_empty() { 0xFFFF_FFFF } else { 0u32 };
        let mut dir_meta = Vec::new();
        dir_meta.extend_from_slice(&0u32.to_le_bytes()); // parent
        dir_meta.extend_from_slice(&0xFFFF_FFFFu32.to_le_bytes()); // sibling
        dir_meta.extend_from_slice(&0xFFFF_FFFFu32.to_le_bytes()); // child_dir
        dir_meta.extend_from_slice(&first_file_off.to_le_bytes()); // child_file
        dir_meta.extend_from_slice(&0xFFFF_FFFFu32.to_le_bytes()); // next bucket
        dir_meta.extend_from_slice(&0u32.to_le_bytes()); // name_len = 0

        let dir_hash = vec![0xFFu8; 4];
        let file_hash = vec![0xFFu8; 4];

        let dir_hash_off = 0x28u32;
        let dir_meta_off = dir_hash_off + dir_hash.len() as u32;
        let file_hash_off = dir_meta_off + dir_meta.len() as u32;
        let file_meta_off = file_hash_off + file_hash.len() as u32;
        let data_off = ((file_meta_off + file_meta.len() as u32) + 15) & !15;

        let mut l3 = Vec::new();
        l3.extend_from_slice(&0x28u32.to_le_bytes());
        l3.extend_from_slice(&dir_hash_off.to_le_bytes());
        l3.extend_from_slice(&(dir_hash.len() as u32).to_le_bytes());
        l3.extend_from_slice(&dir_meta_off.to_le_bytes());
        l3.extend_from_slice(&(dir_meta.len() as u32).to_le_bytes());
        l3.extend_from_slice(&file_hash_off.to_le_bytes());
        l3.extend_from_slice(&(file_hash.len() as u32).to_le_bytes());
        l3.extend_from_slice(&file_meta_off.to_le_bytes());
        l3.extend_from_slice(&(file_meta.len() as u32).to_le_bytes());
        l3.extend_from_slice(&data_off.to_le_bytes());
        l3.extend_from_slice(&dir_hash);
        l3.extend_from_slice(&dir_meta);
        l3.extend_from_slice(&file_hash);
        l3.extend_from_slice(&file_meta);
        while l3.len() < data_off as usize {
            l3.push(0);
        }
        l3.extend_from_slice(&data_blob);

        // Wrap in IVFC header with block_size = 0x1000 (shift 12) and master_hash_size = 0x20.
        let mut ivfc = vec![0u8; 0x1000];
        ivfc[0..8].copy_from_slice(b"IVFC\x00\x00\x01\x00");
        ivfc[0x08..0x0C].copy_from_slice(&0x20u32.to_le_bytes());
        ivfc[0x4C..0x50].copy_from_slice(&12u32.to_le_bytes());
        ivfc.extend_from_slice(&l3);
        while ivfc.len() % 0x200 != 0 {
            ivfc.push(0);
        }
        ivfc
    }

    fn build_ncch(romfs: &[u8], flags7: u8, partition_id: u64) -> Vec<u8> {
        let mut romfs_padded = romfs.to_vec();
        while romfs_padded.len() % 0x200 != 0 {
            romfs_padded.push(0);
        }

        if (flags7 & 0x01) != 0 && (flags7 & 0x04) == 0 {
            let key = [0u8; 16];
            let mut iv = [0u8; 16];
            iv[0..8].copy_from_slice(&partition_id.to_be_bytes());
            iv[8] = 0x03;
            let mut cipher = Aes128Ctr::new(&key.into(), &iv.into());
            cipher.apply_keystream(&mut romfs_padded);
        }

        let romfs_offset_units = 1u32; // starts at 0x200
        let romfs_size_units = (romfs_padded.len() / 0x200) as u32;
        let total_units = 1 + romfs_size_units;

        let mut ncch = vec![0u8; 0x200];
        ncch[0x100..0x104].copy_from_slice(b"NCCH");
        ncch[0x104..0x108].copy_from_slice(&total_units.to_le_bytes());
        ncch[0x108..0x110].copy_from_slice(&partition_id.to_le_bytes());
        ncch[0x118..0x120].copy_from_slice(&partition_id.to_le_bytes());
        ncch[0x150..0x15B].copy_from_slice(b"CTR-N-THEME");
        ncch[0x188 + 7] = flags7;
        ncch[0x1B0..0x1B4].copy_from_slice(&romfs_offset_units.to_le_bytes());
        ncch[0x1B4..0x1B8].copy_from_slice(&romfs_size_units.to_le_bytes());
        ncch.extend_from_slice(&romfs_padded);
        ncch
    }

    fn build_cia(ncch0: &[u8], chunk_encrypted: bool) -> Vec<u8> {
        let cert_size = 0x40u32;
        let ticket_size = 0x40u32;

        // Build minimal RSA-2048 TMD with 1 content chunk.
        let hdr_start = 0x140usize;
        let chunks_start = hdr_start + 0xC4 + 64 * 0x24;
        let mut tmd = vec![0u8; chunks_start + 0x30];
        tmd[0..4].copy_from_slice(&0x0001_0004u32.to_be_bytes());
        tmd[hdr_start + 0x4C..hdr_start + 0x54]
            .copy_from_slice(&0x0004_0000_0111_1100u64.to_be_bytes());
        tmd[hdr_start + 0x9E..hdr_start + 0xA0].copy_from_slice(&1u16.to_be_bytes());

        // Chunk 0
        tmd[chunks_start..chunks_start + 4].copy_from_slice(&0u32.to_be_bytes());
        tmd[chunks_start + 4..chunks_start + 6].copy_from_slice(&0u16.to_be_bytes());
        let ctype: u16 = if chunk_encrypted { 0x0001 } else { 0x0000 };
        tmd[chunks_start + 6..chunks_start + 8].copy_from_slice(&ctype.to_be_bytes());
        tmd[chunks_start + 8..chunks_start + 16]
            .copy_from_slice(&(ncch0.len() as u64).to_be_bytes());

        let tmd_size = tmd.len() as u32;

        let mut cia = vec![0u8; 0x2040]; // 0x2020 header aligned to 64
        cia[0..4].copy_from_slice(&0x2020u32.to_le_bytes());
        cia[0x08..0x0C].copy_from_slice(&cert_size.to_le_bytes());
        cia[0x0C..0x10].copy_from_slice(&ticket_size.to_le_bytes());
        cia[0x10..0x14].copy_from_slice(&tmd_size.to_le_bytes());
        cia[0x18..0x20].copy_from_slice(&(ncch0.len() as u64).to_le_bytes());
        cia[0x20] = 0x80; // content index 0 present

        cia.extend_from_slice(&vec![0u8; cert_size as usize]);
        cia.extend_from_slice(&vec![0u8; ticket_size as usize]);
        cia.extend_from_slice(&tmd);
        while cia.len() % 64 != 0 {
            cia.push(0);
        }
        cia.extend_from_slice(ncch0);
        cia
    }

    #[test]
    fn unpacks_three_stage_hshop_forwarder_cia() {
        let body = b"\x11fake_body_lz_payload";
        let bgm = b"CSTMfake_bgm_audio";
        let smdh = build_smdh(
            "どうぶつの森 テーマ",
            "ACNL: Timmy & Tommy Nook",
            "动物森友会：豆狸与粒狸",
            "Nintendo",
        );
        let preview = b"\x89PNG\r\n\x1a\npreview";

        let inner_zip = build_zip(&[
            ("Body_LZ.bin", body),
            ("BGM.bcstm", bgm),
            ("info.smdh", &smdh),
            ("preview.png", preview),
        ]);
        let config_ini = b"destination=/Themes/ACNL_Nook.zip\nlocation=/theme.zip\n";
        let romfs = build_romfs(&[("config.ini", config_ini), ("theme.zip", &inner_zip)]);
        let ncch = build_ncch(&romfs, 0x04, 0x0004_0000_0111_1100);
        let cia = build_cia(&ncch, false);

        let unpacked = unpack_theme_bytes(&cia).expect("should unpack 3-stage forwarder CIA");
        assert_eq!(unpacked.body_lz, body);
        assert_eq!(unpacked.bgm_bcstm.as_deref(), Some(&bgm[..]));
        assert_eq!(unpacked.preview_png.as_deref(), Some(&preview[..]));
        assert_eq!(unpacked.suggested_name.as_deref(), Some("ACNL_Nook"));

        let parsed_smdh = unpacked.parsed_smdh().expect("valid SMDH");
        assert_eq!(parsed_smdh.preferred_title(), Some("动物森友会：豆狸与粒狸"));
        assert_eq!(parsed_smdh.preferred_author(), Some("Nintendo"));
    }

    #[test]
    fn unpacks_fixed_zero_key_ncch_direct_romfs() {
        let body = b"\x11direct_romfs_body";
        let romfs = build_romfs(&[("body_LZ.bin", body)]);
        let ncch = build_ncch(&romfs, 0x01, 0x0004_0000_0123_4500);
        let cia = build_cia(&ncch, false);

        let unpacked = unpack_theme_bytes(&cia).expect("should unpack FixedCryptoKey CIA");
        assert_eq!(unpacked.body_lz, body);
        assert!(!unpacked.has_bgm());
    }

    #[test]
    fn rejects_encrypted_cia_and_zip_slip() {
        let romfs = build_romfs(&[("body_LZ.bin", b"\x11x")]);
        let ncch = build_ncch(&romfs, 0x04, 0x0004_0000_0123_4500);
        let encrypted_cia = build_cia(&ncch, true);
        assert!(matches!(
            unpack_theme_bytes(&encrypted_cia),
            Err(UnpackError::EncryptedCiaContent { index: 0 })
        ));

        let evil_zip = build_zip(&[("../escape/body_LZ.bin", b"\x11evil")]);
        assert!(matches!(
            unpack_theme_bytes(&evil_zip),
            Err(UnpackError::UnsafeArchivePath(_))
        ));
    }
}
