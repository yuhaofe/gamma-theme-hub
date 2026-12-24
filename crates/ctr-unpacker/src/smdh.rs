use serde::{Deserialize, Serialize};

use crate::error::{Result, UnpackError};

const SMDH_MAGIC: &[u8; 4] = b"SMDH";
const SMDH_MIN_LEN: usize = 0x36C0;
const TITLES_OFFSET: usize = 0x08;
const TITLE_ENTRY_SIZE: usize = 0x200;
const TITLE_SLOTS: usize = 16;

/// Standard Nintendo 3DS SMDH language indices.
pub const LANG_JAPANESE: usize = 0;
pub const LANG_ENGLISH: usize = 1;
pub const LANG_SIMPLIFIED_CHINESE: usize = 6;
pub const LANG_KOREAN: usize = 7;
pub const LANG_TRADITIONAL_CHINESE: usize = 11;

/// One localized title entry inside `info.smdh`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SmdhTitleEntry {
    pub short_desc: String,
    pub long_desc: String,
    pub publisher: String,
}

/// Parsed metadata from a 3DS `info.smdh` file.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SmdhInfo {
    pub titles: Vec<SmdhTitleEntry>,
}

fn decode_utf16le_nul_terminated(bytes: &[u8]) -> String {
    let mut units = Vec::with_capacity(bytes.len() / 2);
    for chunk in bytes.chunks_exact(2) {
        let u = u16::from_le_bytes([chunk[0], chunk[1]]);
        if u == 0 {
            break;
        }
        units.push(u);
    }
    String::from_utf16_lossy(&units).trim().to_string()
}

impl SmdhInfo {
    /// Parses a binary `info.smdh` buffer (minimum 14,016 bytes).
    pub fn parse(data: &[u8]) -> Result<Self> {
        if data.len() < SMDH_MIN_LEN {
            return Err(UnpackError::Truncated("SMDH (< 0x36C0 bytes)"));
        }
        if &data[0..4] != SMDH_MAGIC {
            return Err(UnpackError::InvalidFormat {
                format: "SMDH",
                detail: format!("expected 'SMDH' magic, found {:02X?}", &data[0..4]),
            });
        }

        let mut titles = Vec::with_capacity(TITLE_SLOTS);
        for slot in 0..TITLE_SLOTS {
            let base = TITLES_OFFSET + slot * TITLE_ENTRY_SIZE;
            let short_desc = decode_utf16le_nul_terminated(&data[base..base + 0x80]);
            let long_desc = decode_utf16le_nul_terminated(&data[base + 0x80..base + 0x180]);
            let publisher = decode_utf16le_nul_terminated(&data[base + 0x180..base + 0x200]);
            titles.push(SmdhTitleEntry {
                short_desc,
                long_desc,
                publisher,
            });
        }

        Ok(Self { titles })
    }

    /// Picks the best non-empty display title, preserving CJK Unicode:
    /// Simplified Chinese -> Traditional Chinese -> English -> Japanese -> any non-empty slot.
    pub fn preferred_title(&self) -> Option<&str> {
        let order = [
            LANG_SIMPLIFIED_CHINESE,
            LANG_TRADITIONAL_CHINESE,
            LANG_ENGLISH,
            LANG_JAPANESE,
            LANG_KOREAN,
        ];
        for idx in order {
            if let Some(entry) = self.titles.get(idx) {
                if !entry.short_desc.is_empty() {
                    return Some(&entry.short_desc);
                }
                if !entry.long_desc.is_empty() {
                    return Some(&entry.long_desc);
                }
            }
        }
        for entry in &self.titles {
            if !entry.short_desc.is_empty() {
                return Some(&entry.short_desc);
            }
            if !entry.long_desc.is_empty() {
                return Some(&entry.long_desc);
            }
        }
        None
    }

    /// Picks the best non-empty author/publisher string.
    pub fn preferred_author(&self) -> Option<&str> {
        for idx in [
            LANG_SIMPLIFIED_CHINESE,
            LANG_ENGLISH,
            LANG_JAPANESE,
            LANG_TRADITIONAL_CHINESE,
        ] {
            if let Some(entry) = self.titles.get(idx)
                && !entry.publisher.is_empty()
            {
                return Some(&entry.publisher);
            }
        }
        self.titles
            .iter()
            .find(|e| !e.publisher.is_empty())
            .map(|e| e.publisher.as_str())
    }
}
