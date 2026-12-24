use crate::error::{Result, UnpackError};

const CIA_HEADER_SIZE: u32 = 0x2020;
const CIA_ALIGN: usize = 64;

/// Parsed CIA header fields (all sizes in bytes).
#[derive(Debug, Clone)]
pub struct CiaHeader {
    pub cia_type: u16,
    pub version: u16,
    pub cert_chain_size: u32,
    pub ticket_size: u32,
    pub tmd_size: u32,
    pub meta_size: u32,
    pub content_size: u64,
    pub content_index_bitmap: [u8; 0x2000],
}

/// Parsed TMD content chunk record.
#[derive(Debug, Clone)]
pub struct TmdChunkRecord {
    pub content_id: u32,
    pub content_index: u16,
    pub content_type: u16,
    pub content_size: u64,
}

impl TmdChunkRecord {
    pub fn is_encrypted(&self) -> bool {
        (self.content_type & 0x0001) != 0
    }
}

/// Parsed CIA metadata and content 0 slice.
#[derive(Debug, Clone)]
pub struct CiaArchive<'a> {
    pub header: CiaHeader,
    pub title_id: u64,
    pub chunks: Vec<TmdChunkRecord>,
    data: &'a [u8],
    content_base_offset: usize,
}

#[inline]
pub(crate) fn align_up(value: usize, align: usize) -> usize {
    debug_assert!(align.is_power_of_two());
    (value + (align - 1)) & !(align - 1)
}

#[inline]
fn read_le_u16(buf: &[u8], off: usize) -> u16 {
    u16::from_le_bytes([buf[off], buf[off + 1]])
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

#[inline]
fn read_be_u16(buf: &[u8], off: usize) -> u16 {
    u16::from_be_bytes([buf[off], buf[off + 1]])
}

#[inline]
fn read_be_u32(buf: &[u8], off: usize) -> u32 {
    u32::from_be_bytes([buf[off], buf[off + 1], buf[off + 2], buf[off + 3]])
}

#[inline]
fn read_be_u64(buf: &[u8], off: usize) -> u64 {
    u64::from_be_bytes([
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

impl CiaHeader {
    pub fn parse(data: &[u8]) -> Result<Self> {
        if data.len() < CIA_HEADER_SIZE as usize {
            return Err(UnpackError::Truncated("CIA header (< 0x2020 bytes)"));
        }
        let header_size = read_le_u32(data, 0x00);
        if header_size != CIA_HEADER_SIZE {
            return Err(UnpackError::InvalidFormat {
                format: "CIA",
                detail: format!("unexpected header_size 0x{header_size:08X} (expected 0x2020)"),
            });
        }
        let mut bitmap = [0u8; 0x2000];
        bitmap.copy_from_slice(&data[0x20..0x2020]);

        Ok(Self {
            cia_type: read_le_u16(data, 0x04),
            version: read_le_u16(data, 0x06),
            cert_chain_size: read_le_u32(data, 0x08),
            ticket_size: read_le_u32(data, 0x0C),
            tmd_size: read_le_u32(data, 0x10),
            meta_size: read_le_u32(data, 0x14),
            content_size: read_le_u64(data, 0x18),
            content_index_bitmap: bitmap,
        })
    }

    pub fn has_content_index(&self, index: u16) -> bool {
        let byte_idx = (index as usize) / 8;
        let bit_idx = 7 - ((index as usize) % 8);
        if byte_idx >= self.content_index_bitmap.len() {
            return false;
        }
        (self.content_index_bitmap[byte_idx] & (1 << bit_idx)) != 0
    }
}

/// Returns the byte length of the TMD signature block (including type + signature + padding).
fn tmd_signature_block_size(sig_type: u32) -> Result<usize> {
    match sig_type {
        0x0001_0000 | 0x0001_0003 => Ok(4 + 0x200 + 0x3C), // RSA-4096 -> 0x240
        0x0001_0001 | 0x0001_0004 => Ok(4 + 0x100 + 0x3C), // RSA-2048 -> 0x140
        0x0001_0002 | 0x0001_0005 => Ok(4 + 0x3C + 0x40),  // ECDSA    -> 0x80
        other => Err(UnpackError::InvalidFormat {
            format: "TMD",
            detail: format!("unknown signature type 0x{other:08X}"),
        }),
    }
}

impl<'a> CiaArchive<'a> {
    /// Parses a CIA file buffer (header + TMD + chunk table).
    pub fn parse(data: &'a [u8]) -> Result<Self> {
        let header = CiaHeader::parse(data)?;

        let cert_off = align_up(CIA_HEADER_SIZE as usize, CIA_ALIGN);
        let ticket_off = cert_off
            .checked_add(align_up(header.cert_chain_size as usize, CIA_ALIGN))
            .ok_or(UnpackError::Truncated("CIA ticket offset overflow"))?;
        let tmd_off = ticket_off
            .checked_add(align_up(header.ticket_size as usize, CIA_ALIGN))
            .ok_or(UnpackError::Truncated("CIA TMD offset overflow"))?;
        let tmd_end = tmd_off
            .checked_add(header.tmd_size as usize)
            .ok_or(UnpackError::Truncated("CIA TMD end overflow"))?;
        let content_base_offset = tmd_off
            .checked_add(align_up(header.tmd_size as usize, CIA_ALIGN))
            .ok_or(UnpackError::Truncated("CIA content offset overflow"))?;

        if tmd_end > data.len() || header.tmd_size < 0x140 {
            return Err(UnpackError::Truncated("CIA TMD section"));
        }

        let tmd = &data[tmd_off..tmd_end];
        let sig_type = read_be_u32(tmd, 0);
        let hdr_start = tmd_signature_block_size(sig_type)?;

        // TMD header is 0xC4 bytes, followed by 64 Content Info Records (64 * 0x24 = 0x900 bytes).
        const TMD_HEADER_LEN: usize = 0xC4;
        const CONTENT_INFO_RECORDS_LEN: usize = 64 * 0x24;
        let chunks_start = hdr_start + TMD_HEADER_LEN + CONTENT_INFO_RECORDS_LEN;
        if tmd.len() < chunks_start {
            return Err(UnpackError::Truncated("TMD header/info records"));
        }

        let title_id = read_be_u64(tmd, hdr_start + 0x4C);
        let content_count = read_be_u16(tmd, hdr_start + 0x9E) as usize;

        const CHUNK_RECORD_LEN: usize = 0x30;
        let chunks_end = chunks_start
            .checked_add(content_count * CHUNK_RECORD_LEN)
            .ok_or(UnpackError::Truncated("TMD chunk records overflow"))?;
        if chunks_end > tmd.len() {
            return Err(UnpackError::Truncated("TMD chunk records"));
        }

        let mut chunks = Vec::with_capacity(content_count);
        for i in 0..content_count {
            let off = chunks_start + i * CHUNK_RECORD_LEN;
            chunks.push(TmdChunkRecord {
                content_id: read_be_u32(tmd, off),
                content_index: read_be_u16(tmd, off + 0x04),
                content_type: read_be_u16(tmd, off + 0x06),
                content_size: read_be_u64(tmd, off + 0x08),
            });
        }

        Ok(Self {
            header,
            title_id,
            chunks,
            data,
            content_base_offset,
        })
    }

    /// Returns the unencrypted byte slice for a given content index (typically `0` for NCCH0).
    pub fn content_slice(&self, target_index: u16) -> Result<&'a [u8]> {
        let mut cursor = self.content_base_offset;
        for chunk in &self.chunks {
            if !self.header.has_content_index(chunk.content_index) {
                continue;
            }
            let size = usize::try_from(chunk.content_size)
                .map_err(|_| UnpackError::Truncated("content size exceeds address space"))?;
            let end = cursor
                .checked_add(size)
                .ok_or(UnpackError::Truncated("content range overflow"))?;
            if end > self.data.len() {
                return Err(UnpackError::Truncated("CIA content payload"));
            }
            if chunk.content_index == target_index {
                if chunk.is_encrypted() {
                    return Err(UnpackError::EncryptedCiaContent {
                        index: target_index,
                    });
                }
                return Ok(&self.data[cursor..end]);
            }
            cursor = end;
        }
        Err(UnpackError::InvalidFormat {
            format: "CIA",
            detail: format!("content index {target_index} not present in CIA"),
        })
    }
}
