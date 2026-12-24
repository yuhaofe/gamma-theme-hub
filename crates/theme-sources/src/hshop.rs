use reqwest::Client;
use scraper::{ElementRef, Html, Selector};
use url::Url;

use crate::{Region, Result, SortBy, SortOrder, SourceError, ThemeDetail, ThemePage, ThemeSummary};

pub const HSHOP_BASE: &str = "https://hshop.erista.me";

/// Client for browsing, searching, and inspecting hShop's public 3DS themes pages.
///
/// Uses only public HTML listings and public icon/theme-preview image endpoints;
/// actual `.cia` downloads are authorized interactively by the user inside an embedded WebView.
#[derive(Clone)]
pub struct HShopClient {
    http: Client,
    base_url: String,
}

impl Default for HShopClient {
    fn default() -> Self {
        Self::new()
    }
}

impl HShopClient {
    pub fn new() -> Self {
        let http = Client::builder()
            .user_agent("GammaThemeHub/0.1 (Android; NativeShell)")
            .gzip(true)
            .build()
            .expect("failed to build reqwest client");
        Self {
            http,
            base_url: HSHOP_BASE.to_string(),
        }
    }

    pub fn http(&self) -> &Client {
        &self.http
    }

    /// Lists official 3DS themes from a regional subcategory on hShop.
    pub async fn list_themes(
        &self,
        region: Region,
        offset: usize,
        count: usize,
        sort_by: SortBy,
        sort_order: SortOrder,
    ) -> Result<ThemePage> {
        let slug = match region {
            Region::All => Region::NorthAmerica.as_slug(),
            other => other.as_slug(),
        };
        let mut url = Url::parse(&format!("{}/c/themes/s/{slug}", self.base_url))?;
        {
            let mut q = url.query_pairs_mut();
            q.append_pair("count", &count.to_string());
            q.append_pair("offset", &offset.to_string());
            if sort_by != SortBy::None {
                q.append_pair("sb", sort_by.as_param());
                q.append_pair("sd", sort_order.as_param());
            }
        }
        let html = self.fetch_text(url.as_str()).await?;
        Ok(parse_listing_html(&html, offset, count, Some(slug)))
    }

    /// Searches hShop's `themes` category using the public web search endpoint.
    pub async fn search_themes(
        &self,
        query: &str,
        region: Region,
        offset: usize,
        count: usize,
    ) -> Result<ThemePage> {
        let trimmed = query.trim();
        if trimmed.is_empty() {
            return self
                .list_themes(region, offset, count, SortBy::Downloads, SortOrder::Descending)
                .await;
        }

        let include_filter = match region {
            Region::All => "themes.*".to_string(),
            r => format!("themes.{}", r.as_slug()),
        };

        let mut url = Url::parse(&format!("{}/search/results", self.base_url))?;
        {
            let mut q = url.query_pairs_mut();
            q.append_pair("q", trimmed);
            q.append_pair("qt", "Text");
            q.append_pair("l", &count.to_string());
            q.append_pair("a", &offset.to_string());
            q.append_pair("i", &include_filter);
        }

        let html = self.fetch_text(url.as_str()).await?;
        let default_region = match region {
            Region::All => None,
            r => Some(r.as_slug()),
        };
        Ok(parse_listing_html(&html, offset, count, default_region))
    }

    /// Fetches detailed metadata for a single hShop theme page `/t/{id}`.
    pub async fn get_theme_detail(&self, id: u32) -> Result<ThemeDetail> {
        let url = format!("{}/t/{id}", self.base_url);
        let html = self.fetch_text(&url).await?;
        parse_detail_html(id, &html)
    }

    async fn fetch_text(&self, url: &str) -> Result<String> {
        let resp = self.http.get(url).send().await?;
        let status = resp.status();
        if !status.is_success() {
            return Err(SourceError::HttpStatus {
                status: status.as_u16(),
                url: url.to_string(),
            });
        }
        Ok(resp.text().await?)
    }
}

/// Validates that a download URL returned from the embedded WebView points to `https://*.erista.me`.
pub fn validate_hshop_download_url(raw: &str) -> Result<Url> {
    let url = Url::parse(raw.trim())?;
    if url.scheme() != "https" {
        return Err(SourceError::UntrustedHost(raw.to_string()));
    }
    let host = url
        .host_str()
        .ok_or_else(|| SourceError::UntrustedHost(raw.to_string()))?
        .to_ascii_lowercase();
    if host == "erista.me" || host.ends_with(".erista.me") {
        Ok(url)
    } else {
        Err(SourceError::UntrustedHost(host))
    }
}

pub fn icon_url(id: u32) -> String {
    format!("{HSHOP_BASE}/api/title/{id}/icon")
}

pub fn preview_url(id: u32) -> String {
    format!("{HSHOP_BASE}/api/title/{id}/theme-preview")
}

pub fn page_url(id: u32) -> String {
    format!("{HSHOP_BASE}/t/{id}")
}

fn region_tag_from_slug(slug: &str) -> String {
    Region::from_slug(slug)
        .region_tag()
        .unwrap_or("3DS")
        .to_string()
}

fn clean_text(el: ElementRef<'_>) -> String {
    el.text()
        .collect::<Vec<_>>()
        .join(" ")
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// Parses hShop category or search results HTML into a `ThemePage`.
pub fn parse_listing_html(
    html: &str,
    offset: usize,
    count: usize,
    fallback_region: Option<&str>,
) -> ThemePage {
    let doc = Html::parse_document(html);
    let entry_sel = Selector::parse("a.list-entry").unwrap();
    let title_sel = Selector::parse(".title-name h3").unwrap();
    let subcat_sel = Selector::parse(".title-name h4 span").unwrap();
    let meta_sel = Selector::parse(".meta-content").unwrap();
    let span_sel = Selector::parse("span").unwrap();
    let next_sel = Selector::parse(".next a[href*=\"offset=\"], a.next-page").unwrap();

    let mut items = Vec::new();
    let mut seen_ids = std::collections::HashSet::new();

    for entry in doc.select(&entry_sel) {
        let Some(href) = entry.value().attr("href") else {
            continue;
        };
        let Some(id_str) = href.strip_prefix("/t/") else {
            continue;
        };
        let Ok(id) = id_str.trim().parse::<u32>() else {
            continue;
        };
        // Skip "Top 50" sidebar entries that don't have `.title-name h3`.
        let Some(title_el) = entry.select(&title_sel).next() else {
            continue;
        };
        let title = clean_text(title_el);
        if title.is_empty() || !seen_ids.insert(id) {
            continue;
        }

        // Category / subcategory spans: e.g. ["themes", "north-america"].
        let subcat_spans: Vec<String> = entry.select(&subcat_sel).map(clean_text).collect();
        let region = subcat_spans
            .get(1)
            .cloned()
            .or_else(|| fallback_region.map(|s| s.to_string()))
            .unwrap_or_else(|| "north-america".to_string());

        let mut title_id = String::new();
        let mut size_display = String::new();
        let mut product_code = String::new();
        let mut is_installer = false;

        for meta in entry.select(&meta_sel) {
            let spans: Vec<String> = meta.select(&span_sel).map(clean_text).collect();
            if spans.is_empty() {
                continue;
            }
            if spans.len() == 1 {
                if spans[0].to_ascii_lowercase().contains("installer") {
                    is_installer = true;
                }
                continue;
            }
            let label = spans.last().map(|s| s.as_str()).unwrap_or("");
            let value = spans.first().cloned().unwrap_or_default();
            match label {
                "Title ID" => title_id = value,
                "Size" => size_display = value,
                "Product Code" => product_code = value,
                _ => {}
            }
        }

        items.push(ThemeSummary {
            id,
            source: "hshop".to_string(),
            title,
            region_tag: region_tag_from_slug(&region),
            region,
            title_id,
            size_display,
            product_code,
            is_installer,
            icon_url: icon_url(id),
            preview_url: preview_url(id),
            page_url: page_url(id),
        });
    }

    let has_more = doc.select(&next_sel).next().is_some()
        || (!items.is_empty() && items.len() >= count);

    ThemePage {
        items,
        offset,
        count,
        has_more,
    }
}

/// Parses an individual hShop theme landing page (`/t/{id}`).
pub fn parse_detail_html(id: u32, html: &str) -> Result<ThemeDetail> {
    let doc = Html::parse_document(html);
    let h2_sel = Selector::parse(".title-name h2").unwrap();
    let subcat_link_sel = Selector::parse("a[href^=\"/c/themes/s/\"]").unwrap();
    let p_sel = Selector::parse("p").unwrap();
    let span_sel = Selector::parse("span").unwrap();

    let title = doc
        .select(&h2_sel)
        .next()
        .map(clean_text)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| SourceError::Parse(format!("missing theme title on /t/{id}")))?;

    let region = doc
        .select(&subcat_link_sel)
        .next()
        .and_then(|el| el.value().attr("href"))
        .and_then(|href| href.strip_prefix("/c/themes/s/"))
        .unwrap_or("north-america")
        .to_string();

    let mut title_id = String::new();
    let mut size_display = String::new();
    let mut product_code = String::new();
    let mut downloads = None;
    let mut version = None;

    for p in doc.select(&p_sel) {
        let full = clean_text(p);
        let val = p.select(&span_sel).next().map(clean_text).unwrap_or_default();
        if full.starts_with("Title ID:") {
            title_id = val;
        } else if full.starts_with("Size:") {
            size_display = val.split(',').next().unwrap_or(&val).trim().to_string();
        } else if full.starts_with("Product Code:") {
            product_code = val;
        } else if full.starts_with("Downloads:") {
            downloads = val.replace(',', "").parse::<u64>().ok();
        } else if full.starts_with("Version:") {
            version = Some(val);
        }
    }

    let summary = ThemeSummary {
        id,
        source: "hshop".to_string(),
        title,
        region_tag: region_tag_from_slug(&region),
        region,
        title_id,
        size_display,
        product_code,
        is_installer: html.contains("Installer application") || html.contains("CTR-N-THEME"),
        icon_url: icon_url(id),
        preview_url: preview_url(id),
        page_url: page_url(id),
    };

    Ok(ThemeDetail {
        summary,
        downloads,
        version,
        description: None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    const SAMPLE_LIST_HTML: &str = r#"
    <div class="next-container">
      <div class="next">
        <a class="green bold" href="/c/themes/s/north-america?count=25&amp;offset=25">show next 25</a>
      </div>
    </div>
    <div class="elements">
      <a href="/t/15493" class="list-entry block-link">
        <div class="base-info">
          <div class="title-identifiers inlist">
            <div class="title-name">
              <h3 class="green bold nospace">ACNL: Timmy &amp; Tommy Nook</h3>
              <h4>content in <span class="green bold">themes</span> ➞ <span class="green bold">north-america</span></h4>
            </div>
          </div>
          <div class="meta"><div class="meta-content"><span class="yellow bold">Installer application</span></div></div>
        </div>
        <div class="meta">
          <div class="meta-content"><span class="green bold">15493</span><span>ID</span></div>
          <div class="meta-content"><span class="blue bold">0004000001111100</span><span>Title ID</span></div>
          <div class="meta-content hover-meta"><span class="yellow bold hover-default">2.60 MiB</span><span class="yellow bold hover-on">20 ⊡</span><span>Size</span></div>
          <div class="meta-content"><span class="pink bold">CTR-N-THEME</span><span>Product Code</span></div>
        </div>
      </a>
      <a href="/t/15646" class="list-entry block-link">
        <div class="base-info"><h3>49. <span class="green bold">Top 50 Sidebar Entry</span></h3></div>
      </a>
    </div>
    "#;

    const SAMPLE_DETAIL_HTML: &str = r#"
    <div class="title-name"><h2 class="green bold nospace">どうぶつの森：まめきち＆つぶきち</h2></div>
    <h3>content in <a href="/c/themes">themes</a> ➞ <a href="/c/themes/s/japan">japan</a></h3>
    <p>Title ID: <span class="blue">0004000001111100</span></p>
    <p>Size: <span class="yellow">2.60 MiB, 20 ⊡</span></p>
    <p>Product Code: <span class="pink">CTR-N-THEME</span></p>
    <p>Downloads: <span class="yellow">12751</span></p>
    "#;

    #[test]
    fn parses_listing_html_and_skips_sidebar() {
        let page = parse_listing_html(SAMPLE_LIST_HTML, 0, 25, Some("north-america"));
        assert_eq!(page.items.len(), 1);
        assert!(page.has_more);
        let item = &page.items[0];
        assert_eq!(item.id, 15493);
        assert_eq!(item.title, "ACNL: Timmy & Tommy Nook");
        assert_eq!(item.region, "north-america");
        assert_eq!(item.region_tag, "USA");
        assert_eq!(item.title_id, "0004000001111100");
        assert_eq!(item.size_display, "2.60 MiB");
        assert_eq!(item.product_code, "CTR-N-THEME");
        assert!(item.is_installer);
    }

    #[test]
    fn parses_detail_html_with_unicode_title() {
        let detail = parse_detail_html(15493, SAMPLE_DETAIL_HTML).expect("detail parse");
        assert_eq!(detail.summary.title, "どうぶつの森：まめきち＆つぶきち");
        assert_eq!(detail.summary.region, "japan");
        assert_eq!(detail.summary.region_tag, "JPN");
        assert_eq!(detail.summary.size_display, "2.60 MiB");
        assert_eq!(detail.downloads, Some(12751));
    }

    #[test]
    fn validates_download_hosts_strictly() {
        assert!(validate_hshop_download_url("https://download2.erista.me/content/15493?token=abc").is_ok());
        assert!(validate_hshop_download_url("http://download2.erista.me/content/15493").is_err());
        assert!(validate_hshop_download_url("https://evil.example.com/15493.cia").is_err());
    }
}
