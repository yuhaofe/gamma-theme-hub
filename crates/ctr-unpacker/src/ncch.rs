use std::borrow::Cow;

use aes::cipher::{KeyIvInit, StreamCipher};
use ctr::Ctr128BE;

use crate::error::{Result, UnpackError};

type Aes128Ctr = Ctr128BE<aes::Aes128>;

const NCCH_HEADER_SIZE: usize = 0x200;
const NCCH_FLAG_FIXED_KEY: u8 = 0x01;
const NCCH_FLAG_NO_CRYPTO: u8 = 0x04;

/// Parsed NCCH partition header.
#[derive(Debug, Clone)]
pub struct NcchHeader {
    pub content_size_units: u32,
    pub partition_id: u64,
    pub program_id: u64,
    pub product_code: String,
    pub flags: [u8; 8],
    pub media_unit_size: usize,
    pub romfs_offset_units: u32,
    pub romfs_size_units: u32,
}

impl NcchHeader {
    pub fn parse(data: &[u8]) -> Result<Self> {
        if data.len() < NCCH_HEADER_SIZE {
            return Err(UnpackError::Truncated("NCCH header (< 0x200 bytes)"));
        }
        if &data[0x100..0x104] != b"NCCH" {
            return Err(UnpackError::InvalidFormat {
                format: "NCCH",
                detail: format!(
                    "expected 'NCCH' at 0x100, found {:02X?}",
                    &data[0x100..0x104]
                ),
            });
        }

        let content_size_units = u32::from_le_bytes(data[0x104..0x108].try_into().unwrap());
        let partition_id = u64::from_le_bytes(data[0x108..0x110].try_into().unwrap());
        let program_id = u64::from_le_bytes(data[0x118..0x120].try_into().unwrap());

        let product_code_raw = &data[0x150..0x160];
        let product_code = String::from_utf8_lossy(
            product_code_raw
                .split(|&b| b == 0)
                .next()
                .unwrap_or_default(),
        )
        .to_string();

        let mut flags = [0u8; 8];
        flags.copy_from_slice(&data[0x188..0x190]);

        let unit_shift = flags[6];
        if unit_shift > 16 {
            return Err(UnpackError::InvalidFormat {
                format: "NCCH",
                detail: format!("invalid media unit shift flags[6]={unit_shift}"),
            });
        }
        let media_unit_size = 0x200usize << unit_shift;

        let romfs_offset_units = u32::from_le_bytes(data[0x1B0..0x1B4].try_into().unwrap());
        let romfs_size_units = u32::from_le_bytes(data[0x1B4..0x1B8].try_into().unwrap());

        Ok(Self {
            content_size_units,
            partition_id,
            program_id,
            product_code,
            flags,
            media_unit_size,
            romfs_offset_units,
            romfs_size_units,
        })
    }

    pub fn is_no_crypto(&self) -> bool {
        (self.flags[7] & NCCH_FLAG_NO_CRYPTO) != 0
    }

    pub fn is_fixed_key(&self) -> bool {
        (self.flags[7] & NCCH_FLAG_FIXED_KEY) != 0
    }

    pub fn is_system_fixed_key(&self) -> bool {
        ((self.program_id >> 32) & 0x10) != 0
    }
}

/// Extracts the RomFS byte buffer from an NCCH partition.
///
/// Supports `NoCrypto` partitions directly (zero copy) and non-system `FixedCryptoKey`
/// partitions (all-zero 128-bit key, AES-128-CTR). Retail-encrypted NCCH partitions return
/// `UnpackError::EncryptedNcch`.
pub fn extract_romfs<'a>(ncch_data: &'a [u8]) -> Result<(NcchHeader, Cow<'a, [u8]>)> {
    let header = NcchHeader::parse(ncch_data)?;

    if header.romfs_offset_units == 0 || header.romfs_size_units == 0 {
        return Err(UnpackError::MissingRomFs);
    }

    let offset = (header.romfs_offset_units as usize)
        .checked_mul(header.media_unit_size)
        .ok_or(UnpackError::Truncated("NCCH RomFS offset overflow"))?;
    let size = (header.romfs_size_units as usize)
        .checked_mul(header.media_unit_size)
        .ok_or(UnpackError::Truncated("NCCH RomFS size overflow"))?;
    let end = offset
        .checked_add(size)
        .ok_or(UnpackError::Truncated("NCCH RomFS end overflow"))?;
    if end > ncch_data.len() {
        return Err(UnpackError::Truncated("NCCH RomFS section"));
    }

    let raw_romfs = &ncch_data[offset..end];

    if header.is_no_crypto() {
        return Ok((header, Cow::Borrowed(raw_romfs)));
    }

    if header.is_fixed_key() && !header.is_system_fixed_key() {
        // Non-system FixedCryptoKey uses the public all-zero 128-bit key.
        // NCCH version 0/2 RomFS CTR IV: big-endian partition_id (8 bytes) || 0x03 || 0x00*7.
        let key = [0u8; 16];
        let mut iv = [0u8; 16];
        iv[0..8].copy_from_slice(&header.partition_id.to_be_bytes());
        iv[8] = 0x03; // RomFS section type

        let mut decrypted = raw_romfs.to_vec();
        let mut cipher = Aes128Ctr::new(&key.into(), &iv.into());
        cipher.apply_keystream(&mut decrypted);
        return Ok((header, Cow::Owned(decrypted)));
    }

    Err(UnpackError::EncryptedNcch {
        flags: header.flags[7],
    })
}
