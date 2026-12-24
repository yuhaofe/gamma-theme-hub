use std::collections::HashSet;

use crate::cia::align_up;
use crate::error::{Result, UnpackError};

const ROMFS_INVALID_OFFSET: u32 = 0xFFFF_FFFF;
const IVFC_MAGIC: &[u8; 8] = b"IVFC\x00\x00\x01\x00";
const L3_HEADER_SIZE: u32 = 0x28;

/// A file entry discovered inside a 3DS RomFS image.
#[derive(Debug, Clone)]
pub struct RomFsFile {
    /// Absolute RomFS path starting with `/`, e.g. `/config.ini`.
    pub path: String,
    pub data_offset: usize,
    pub data_size: usize,
}

/// Parsed RomFS Level 3 container.
#[derive(Debug)]
pub struct RomFs<'a> {
    data: &'a [u8],
    files: Vec<RomFsFile>,
}

#[inline]
fn read_le_u32(buf: &[u8], off: usize) -> u32 {
    u32::from_le_bytes([buf[off], buf[off + 1], buf[off + 2], buf[off + 3]])
}

#[inline]
fn read_le_u64(buf: &[u8], off: usize) -> u64 {
    u64::from_le_bytes([
        buf[off],
        buf[off + 1],
        buf[off + 2],
        buf[off + 3],
        buf[off + 4],
        buf[off + 5],
        buf[off + 6],
        buf[off + 7],
    ])
}

fn decode_utf16le(bytes: &[u8]) -> Result<String> {
    if bytes.len() % 2 != 0 {
        return Err(UnpackError::InvalidFormat {
            format: "RomFS",
            detail: "odd UTF-16LE filename byte length".to_string(),
        });
    }
    let units: Vec<u16> = bytes
        .chunks_exact(2)
        .map(|c| u16::from_le_bytes([c[0], c[1]]))
        .collect();
    Ok(String::from_utf16_lossy(&units))
}

impl<'a> RomFs<'a> {
    /// Parses a RomFS section (either IVFC-wrapped or raw Level 3 header).
    pub fn parse(data: &'a [u8]) -> Result<Self> {
        let l3_offset = if data.len() >= 0x60 && &data[0..8] == IVFC_MAGIC {
            let master_hash_size = read_le_u32(data, 0x08) as usize;
            let block_shift = read_le_u32(data, 0x4C);
            if block_shift > 24 {
                return Err(UnpackError::InvalidFormat {
                    format: "IVFC",
                    detail: format!("invalid level-3 block size shift {block_shift}"),
                });
            }
            let block_size = 1usize << block_shift;
            let raw_after_hashes = 0x60usize
                .checked_add(master_hash_size)
                .ok_or(UnpackError::Truncated("IVFC master hash overflow"))?;
            align_up(raw_after_hashes, block_size)
        } else if data.len() >= L3_HEADER_SIZE as usize && read_le_u32(data, 0) == L3_HEADER_SIZE {
            0
        } else {
            return Err(UnpackError::InvalidFormat {
                format: "RomFS",
                detail: "missing IVFC magic and Level 3 header".to_string(),
            });
        };

        if l3_offset
            .checked_add(L3_HEADER_SIZE as usize)
            .is_none_or(|end| end > data.len())
        {
            return Err(UnpackError::Truncated("RomFS Level 3 header"));
        }

        let hdr = &data[l3_offset..l3_offset + L3_HEADER_SIZE as usize];
        let hdr_size = read_le_u32(hdr, 0x00);
        if hdr_size != L3_HEADER_SIZE {
            return Err(UnpackError::InvalidFormat {
                format: "RomFS",
                detail: format!("unexpected Level 3 header size 0x{hdr_size:08X}"),
            });
        }

        let dir_meta_off = l3_offset + read_le_u32(hdr, 0x0C) as usize;
        let dir_meta_len = read_le_u32(hdr, 0x10) as usize;
        let file_meta_off = l3_offset + read_le_u32(hdr, 0x1C) as usize;
        let file_meta_len = read_le_u32(hdr, 0x20) as usize;
        let data_base_off = l3_offset + read_le_u32(hdr, 0x24) as usize;

        let dir_meta = data
            .get(dir_meta_off..dir_meta_off.saturating_add(dir_meta_len))
            .ok_or(UnpackError::Truncated("RomFS dir metadata table"))?;
        let file_meta = data
            .get(file_meta_off..file_meta_off.saturating_add(file_meta_len))
            .ok_or(UnpackError::Truncated("RomFS file metadata table"))?;

        let mut files = Vec::new();
        let mut visited_dirs = HashSet::new();
        let mut visited_files = HashSet::new();

        // Iterative DFS starting at root directory (offset 0).
        let mut stack: Vec<(u32, String)> = vec![(0, String::new())];
        while let Some((dir_off, parent_path)) = stack.pop() {
            if !visited_dirs.insert(dir_off) {
                return Err(UnpackError::InvalidFormat {
                    format: "RomFS",
                    detail: format!("cycle detected in directory metadata at 0x{dir_off:X}"),
                });
            }
            let d = dir_off as usize;
            if d + 0x18 > dir_meta.len() {
                return Err(UnpackError::Truncated("RomFS directory entry"));
            }
            let sibling = read_le_u32(dir_meta, d + 0x04);
            let child_dir = read_le_u32(dir_meta, d + 0x08);
            let child_file = read_le_u32(dir_meta, d + 0x0C);
            let name_len = read_le_u32(dir_meta, d + 0x14) as usize;
            let name_end = d
                .checked_add(0x18)
                .and_then(|v| v.checked_add(name_len))
                .ok_or(UnpackError::Truncated("RomFS dir name overflow"))?;
            if name_end > dir_meta.len() {
                return Err(UnpackError::Truncated("RomFS directory name"));
            }

            let dir_name = decode_utf16le(&dir_meta[d + 0x18..name_end])?;
            let current_path = if dir_off == 0 && dir_name.is_empty() {
                String::new()
            } else {
                format!("{parent_path}/{dir_name}")
            };

            // Queue sibling directory with same parent path.
            if sibling != ROMFS_INVALID_OFFSET && dir_off != 0 {
                stack.push((sibling, parent_path.clone()));
            }
            // Queue first child directory.
            if child_dir != ROMFS_INVALID_OFFSET {
                stack.push((child_dir, current_path.clone()));
            }

            // Walk linked list of child files in this directory.
            let mut file_cursor = child_file;
            while file_cursor != ROMFS_INVALID_OFFSET {
                if !visited_files.insert(file_cursor) {
                    return Err(UnpackError::InvalidFormat {
                        format: "RomFS",
                        detail: format!("cycle detected in file metadata at 0x{file_cursor:X}"),
                    });
                }
                let f = file_cursor as usize;
                if f + 0x20 > file_meta.len() {
                    return Err(UnpackError::Truncated("RomFS file entry"));
                }
                let next_file = read_le_u32(file_meta, f + 0x04);
                let rel_offset = read_le_u64(file_meta, f + 0x08);
                let size = read_le_u64(file_meta, f + 0x10);
                let fname_len = read_le_u32(file_meta, f + 0x1C) as usize;
                let fname_end = f
                    .checked_add(0x20)
                    .and_then(|v| v.checked_add(fname_len))
                    .ok_or(UnpackError::Truncated("RomFS file name overflow"))?;
                if fname_end > file_meta.len() {
                    return Err(UnpackError::Truncated("RomFS file name"));
                }
                let file_name = decode_utf16le(&file_meta[f + 0x20..fname_end])?;

                let abs_offset = data_base_off
                    .checked_add(
                        usize::try_from(rel_offset)
                            .map_err(|_| UnpackError::Truncated("RomFS file offset overflow"))?,
                    )
                    .ok_or(UnpackError::Truncated("RomFS file offset overflow"))?;
                let file_size = usize::try_from(size)
                    .map_err(|_| UnpackError::Truncated("RomFS file size overflow"))?;
                let abs_end = abs_offset
                    .checked_add(file_size)
                    .ok_or(UnpackError::Truncated("RomFS file end overflow"))?;
                if abs_end > data.len() {
                    return Err(UnpackError::Truncated("RomFS file payload"));
                }

                let full_path = format!("{current_path}/{file_name}");
                files.push(RomFsFile {
                    path: full_path,
                    data_offset: abs_offset,
                    data_size: file_size,
                });

                file_cursor = next_file;
            }
        }

        Ok(Self { data, files })
    }

    /// Lists all files inside the RomFS.
    pub fn files(&self) -> &[RomFsFile] {
        &self.files
    }

    /// Reads a file by RomFS path (exact match first, then case-insensitive fallback).
    pub fn read_file(&self, path: &str) -> Result<&'a [u8]> {
        let normalized = if path.starts_with('/') {
            path.to_string()
        } else {
            format!("/{path}")
        };
        if let Some(entry) = self.files.iter().find(|f| f.path == normalized) {
            return Ok(&self.data[entry.data_offset..entry.data_offset + entry.data_size]);
        }
        let lower = normalized.to_ascii_lowercase();
        if let Some(entry) = self
            .files
            .iter()
            .find(|f| f.path.to_ascii_lowercase() == lower)
        {
            return Ok(&self.data[entry.data_offset..entry.data_offset + entry.data_size]);
        }
        Err(UnpackError::RomFsFileNotFound(normalized))
    }
}
