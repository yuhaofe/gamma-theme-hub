use std::path::Path;

/// Maximum folder name length in Unicode scalar values (safe across ext4/FAT32/exFAT).
const MAX_FOLDER_CHARS: usize = 96;

/// Sanitizes a theme display name into a valid Android / FAT32 / exFAT directory name
/// while **preserving CJK (Chinese / Japanese / Korean) and other Unicode characters**.
pub fn sanitize_folder_name(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    for ch in raw.chars() {
        if ch.is_control() {
            continue;
        }
        match ch {
            ':' => out.push_str(" - "),
            '/' | '\\' | '*' | '?' | '"' | '<' | '>' | '|' => out.push(' '),
            _ => out.push(ch),
        }
    }

    // Collapse repeated whitespace and trim dots/spaces (invalid trailing dots on FAT32/exFAT).
    let collapsed: String = out.split_whitespace().collect::<Vec<_>>().join(" ");
    let trimmed = collapsed.trim_matches(|c: char| c == '.' || c.is_whitespace());

    let mut truncated: String = trimmed.chars().take(MAX_FOLDER_CHARS).collect();
    truncated = truncated
        .trim_matches(|c: char| c == '.' || c.is_whitespace())
        .to_string();

    if truncated.is_empty() {
        "Unnamed Theme".to_string()
    } else {
        truncated
    }
}

/// Builds the recommended GammaOS theme folder name:
/// 1. Prefers `smdh_title` (localized Unicode title from `info.smdh`), falling back to
///    `catalog_title` (hShop title), then `forwarder_name` (`config.ini`), then `Theme <id>`.
/// 2. Optionally appends `[USA]` / `[EUR]` / `[JPN]` if `append_region_tag` is enabled and
///    not already present in the name.
pub fn build_theme_folder_name(
    smdh_title: Option<&str>,
    catalog_title: Option<&str>,
    forwarder_name: Option<&str>,
    fallback_id: Option<u32>,
    region_tag: Option<&str>,
    append_region_tag: bool,
) -> String {
    let base = smdh_title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .or_else(|| catalog_title.map(str::trim).filter(|s| !s.is_empty()))
        .or_else(|| forwarder_name.map(str::trim).filter(|s| !s.is_empty()))
        .map(|s| s.to_string())
        .unwrap_or_else(|| match fallback_id {
            Some(id) => format!("Theme {id}"),
            None => "3DS Theme".to_string(),
        });

    let sanitized_base = sanitize_folder_name(&base);

    if append_region_tag
        && let Some(tag) = region_tag.map(str::trim).filter(|t| !t.is_empty())
    {
        let bracket = format!("[{tag}]");
        if !sanitized_base
            .to_ascii_uppercase()
            .contains(&bracket.to_ascii_uppercase())
        {
            return sanitize_folder_name(&format!("{sanitized_base} {bracket}"));
        }
    }

    sanitized_base
}

/// Computes a non-colliding alternative folder name (`Name (2)`, `Name (3)`, ...) inside `base_dir`.
pub fn unique_alternative_name(base_dir: &Path, desired: &str) -> String {
    let clean = sanitize_folder_name(desired);
    if !base_dir.join(&clean).exists() {
        return clean;
    }
    for n in 2..1000 {
        let candidate = sanitize_folder_name(&format!("{clean} ({n})"));
        if !base_dir.join(&candidate).exists() {
            return candidate;
        }
    }
    format!("{clean} (copy)")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn preserves_cjk_unicode_and_strips_illegal_chars() {
        assert_eq!(
            sanitize_folder_name("动物森友会: 豆狸/粒狸?*"),
            "动物森友会 - 豆狸 粒狸"
        );
        assert_eq!(
            sanitize_folder_name("ポケットモンスター：ピカチュウ..."),
            "ポケットモンスター：ピカチュウ"
        );
    }

    #[test]
    fn builds_recommended_folder_name_with_region_tag() {
        let name = build_theme_folder_name(
            Some("どうぶつの森：まめきち＆つぶきち"),
            Some("ACNL: Timmy & Tommy Nook"),
            Some("ACNL_Nook"),
            Some(15493),
            Some("JPN"),
            true,
        );
        assert_eq!(name, "どうぶつの森：まめきち＆つぶきち [JPN]");

        // Falls back to catalog title when SMDH is absent.
        let fallback = build_theme_folder_name(
            None,
            Some("ACNL: Timmy & Tommy Nook"),
            None,
            Some(15493),
            Some("USA"),
            true,
        );
        assert_eq!(fallback, "ACNL - Timmy & Tommy Nook [USA]");
    }
}
