use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;

use futures_util::StreamExt;
use reqwest::Client;
use tokio::io::AsyncWriteExt;

use crate::{Result, SourceError};

/// Streams a URL to `dest_path` with progress reporting and cooperative cancellation.
pub async fn download_to_file<F>(
    client: &Client,
    url: &str,
    dest_path: &Path,
    cancel_flag: &Arc<AtomicBool>,
    mut on_progress: F,
) -> Result<u64>
where
    F: FnMut(u64, Option<u64>),
{
    if cancel_flag.load(Ordering::Relaxed) {
        return Err(SourceError::Cancelled);
    }

    if let Some(parent) = dest_path.parent() {
        tokio::fs::create_dir_all(parent).await?;
    }

    let resp = client.get(url).send().await?;
    let status = resp.status();
    if !status.is_success() {
        return Err(SourceError::HttpStatus {
            status: status.as_u16(),
            url: url.to_string(),
        });
    }

    let total = resp.content_length();
    let mut file = tokio::fs::File::create(dest_path).await?;
    let mut stream = resp.bytes_stream();
    let mut downloaded: u64 = 0;

    on_progress(0, total);

    while let Some(chunk_res) = stream.next().await {
        if cancel_flag.load(Ordering::Relaxed) {
            drop(file);
            let _ = tokio::fs::remove_file(dest_path).await;
            return Err(SourceError::Cancelled);
        }
        let chunk = chunk_res?;
        file.write_all(&chunk).await?;
        downloaded += chunk.len() as u64;
        on_progress(downloaded, total);
    }

    file.flush().await?;
    Ok(downloaded)
}
