use crate::error::{Result, UnpackError};

/// Parsed `/config.ini` from an hShop Theme Installer ("file forwarder") CIA.
///
/// Format observed in `3hs/source/file_fwd.cc`:
/// ```ini
/// destination=/Themes/MyTheme.zip
/// location=/theme.zip
/// ```
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ForwarderConfig {
    pub destination: String,
    pub location: String,
}

impl ForwarderConfig {
    pub fn parse(bytes: &[u8]) -> Result<Self> {
        let text = String::from_utf8_lossy(bytes);
        let mut destination = None;
        let mut location = None;

        for raw_line in text.lines() {
            let line = raw_line.trim();
            if line.is_empty() || line.starts_with('#') || line.starts_with(';') {
                continue;
            }
            if let Some(val) = line.strip_prefix("destination=") {
                destination = Some(val.trim().to_string());
            } else if let Some(val) = line.strip_prefix("location=") {
                location = Some(val.trim().to_string());
            }
        }

        let destination = destination.ok_or_else(|| {
            UnpackError::InvalidForwarderConfig("missing `destination=` key".to_string())
        })?;
        let location = location.ok_or_else(|| {
            UnpackError::InvalidForwarderConfig("missing `location=` key".to_string())
        })?;

        if location.is_empty() {
            return Err(UnpackError::InvalidForwarderConfig(
                "empty `location=` value".to_string(),
            ));
        }

        Ok(Self {
            destination,
            location,
        })
    }

    /// Extracts a human-readable suggested theme name from `destination=`, stripping
    /// directory prefixes (`sdmc:/Themes/`, `/Themes/`) and `.zip` extension.
    pub fn suggested_name(&self) -> Option<String> {
        let trimmed = self
            .destination
            .trim()
            .trim_start_matches("sdmc:")
            .replace('\\', "/");
        let basename = trimmed.rsplit('/').next()?.trim();
        let stem = basename
            .strip_suffix(".zip")
            .or_else(|| basename.strip_suffix(".ZIP"))
            .unwrap_or(basename)
            .trim();
        if stem.is_empty() {
            None
        } else {
            Some(stem.to_string())
        }
    }
}
