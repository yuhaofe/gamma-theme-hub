use thiserror::Error;

/// Errors produced while parsing or unpacking 3DS theme packages (`.cia` / `.zip`).
#[derive(Debug, Error)]
pub enum UnpackError {
    #[error("input file is too small or truncated: {0}")]
    Truncated(&'static str),

    #[error("invalid {format} header magic or structure: {detail}")]
    InvalidFormat {
        format: &'static str,
        detail: String,
    },

    #[error("CIA content #{index} is retail-encrypted; this tool does not bundle proprietary console keys")]
    EncryptedCiaContent { index: u16 },

    #[error("NCCH partition is encrypted with console retail keys (flags=0x{flags:02X}); only unencrypted (NoCrypto) or zero-key FixedCryptoKey theme packages are supported")]
    EncryptedNcch { flags: u8 },

    #[error("NCCH partition does not contain a RomFS section")]
    MissingRomFs,

    #[error("expected file not found inside RomFS: {0}")]
    RomFsFileNotFound(String),

    #[error("invalid file-forwarder config.ini: {0}")]
    InvalidForwarderConfig(String),

    #[error("theme archive does not contain required body_LZ.bin")]
    MissingBodyLz,

    #[error("archive entry exceeds safety size limit ({limit} bytes): {entry}")]
    EntryTooLarge { entry: String, limit: u64 },

    #[error("unsafe path in archive: {0}")]
    UnsafeArchivePath(String),

    #[error("ZIP archive error: {0}")]
    Zip(#[from] zip::result::ZipError),

    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
}

pub type Result<T> = std::result::Result<T, UnpackError>;
