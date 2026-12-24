//! Theme source abstraction, hShop public web catalog parser, streaming downloader,
//! and Unicode-safe folder naming for GammaOS 3DS themes.

pub mod downloader;
pub mod hshop;
pub mod naming;

use serde::{Deserialize, Serialize};
use thiserror::Error;

/// Supported hShop theme regional subcategories.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "kebab-case")]
pub enum Region {
    NorthAmerica,
    Europe,
    Japan,
    All,
}

impl Region {
    pub fn as_slug(self) -> &'static str {
        match self {
            Region::NorthAmerica => "north-america",
            Region::Europe => "europe",
            Region::Japan => "japan",
            Region::All => "all",
        }
    }

    pub fn region_tag(self) -> Option<&'static str> {
        match self {
            Region::NorthAmerica => Some("USA"),
            Region::Europe => Some("EUR"),
            Region::Japan => Some("JPN"),
            Region::All => None,
        }
    }

    pub fn from_slug(slug: &str) -> Self {
        match slug.trim().to_ascii_lowercase().as_str() {
            "north-america" | "usa" | "na" => Region::NorthAmerica,
            "europe" | "eur" | "eu" => Region::Europe,
            "japan" | "jpn" | "jp" => Region::Japan,
            _ => Region::All,
        }
    }
}

/// Sort fields supported by hShop subcategory listings.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SortBy {
    Downloads,
    Name,
    AddedDate,
    Size,
    None,
}

impl SortBy {
    pub fn as_param(self) -> &'static str {
        match self {
            SortBy::Downloads => "downloads",
            SortBy::Name => "name",
            SortBy::AddedDate => "added_date",
            SortBy::Size => "size",
            SortBy::None => "none",
        }
    }

    pub fn from_str_opt(s: &str) -> Self {
        match s.trim().to_ascii_lowercase().as_str() {
            "downloads" => SortBy::Downloads,
            "name" => SortBy::Name,
            "added_date" | "date" => SortBy::AddedDate,
            "size" => SortBy::Size,
            _ => SortBy::None,
        }
    }
}

/// Sort direction supported by hShop subcategory listings.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SortOrder {
    Descending,
    Ascending,
}

impl SortOrder {
    pub fn as_param(self) -> &'static str {
        match self {
            SortOrder::Descending => "descending",
            SortOrder::Ascending => "ascending",
        }
    }

    pub fn from_str_opt(s: &str) -> Self {
        match s.trim().to_ascii_lowercase().as_str() {
            "ascending" | "asc" => SortOrder::Ascending,
            _ => SortOrder::Descending,
        }
    }
}

/// Summary card for a 3DS theme in browse/search results.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ThemeSummary {
    pub id: u32,
    pub source: String,
    pub title: String,
    pub region: String,
    pub region_tag: String,
    pub title_id: String,
    pub size_display: String,
    pub product_code: String,
    pub is_installer: bool,
    pub icon_url: String,
    pub preview_url: String,
    pub page_url: String,
}

/// Paginated browse/search response.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ThemePage {
    pub items: Vec<ThemeSummary>,
    pub offset: usize,
    pub count: usize,
    pub has_more: bool,
}

/// Detailed theme metadata parsed from a theme's landing page.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ThemeDetail {
    pub summary: ThemeSummary,
    pub downloads: Option<u64>,
    pub version: Option<String>,
    pub description: Option<String>,
}

/// Errors produced by theme source clients and downloaders.
#[derive(Debug, Error)]
pub enum SourceError {
    #[error("network request failed: {0}")]
    Http(#[from] reqwest::Error),

    #[error("invalid URL: {0}")]
    Url(#[from] url::ParseError),

    #[error("untrusted download host (expected *.erista.me): {0}")]
    UntrustedHost(String),

    #[error("unexpected HTTP status {status} from {url}")]
    HttpStatus { status: u16, url: String },

    #[error("failed to parse catalog response: {0}")]
    Parse(String),

    #[error("download cancelled by user")]
    Cancelled,

    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
}

pub type Result<T> = std::result::Result<T, SourceError>;
