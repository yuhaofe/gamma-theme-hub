package com.yuhaofe.gammathemehub.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.yuhaofe.gammathemehub.model.TaskProgress
import com.yuhaofe.gammathemehub.model.formatBytes
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

/**
 * Observes `#landing-box` AFTER the user completes Cloudflare Turnstile themselves on
 * `hshop.erista.me/t/{id}` and hands the authorized direct `.cia` link to the Rust engine.
 * Does not automate or bypass any verification challenge.
 */
private const val HSHOP_LINK_OBSERVER_JS = """
(function() {
  if (window.__gammaThemeHubHooked) return;
  window.__gammaThemeHubHooked = true;
  var posted = false;

  function findDirectLink() {
    var links = document.querySelectorAll('#landing-box a[href], a[href*="download"]');
    for (var i = 0; i < links.length; i++) {
      var href = links[i].href || '';
      if (/^https:\/\/[^/]*erista\.me\/(content|nbcontent)\//i.test(href)) {
        return href;
      }
    }
    return null;
  }

  function notifyIfReady() {
    if (posted) return;
    var url = findDirectLink();
    if (url && window.GammaBridge && window.GammaBridge.onDirectDownload) {
      posted = true;
      window.GammaBridge.onDirectDownload(url);
    }
  }

  document.addEventListener('click', function(ev) {
    var el = ev.target;
    while (el && el.tagName !== 'A') el = el.parentElement;
    if (el && el.href && /^https:\/\/[^/]*erista\.me\/(content|nbcontent)\//i.test(el.href)) {
      ev.preventDefault();
      if (window.GammaBridge && window.GammaBridge.onDirectDownload) {
        posted = true;
        window.GammaBridge.onDirectDownload(el.href);
      }
    }
  }, true);

  var observer = new MutationObserver(function() { notifyIfReady(); });
  observer.observe(document.documentElement || document.body, {
    childList: true,
    subtree: true,
    attributes: true
  });
  notifyIfReady();
})();
"""

private fun isAllowedWebViewHost(host: String?): Boolean {
    val h = host?.lowercase() ?: return false
    return h == "hshop.erista.me" ||
        h.endsWith(".erista.me") ||
        h == "challenges.cloudflare.com" ||
        h.endsWith(".cloudflare.com")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewDownloadOverlay(
    store: ThemeHubStore,
    state: ThemeHubUiState,
) {
    val theme = state.webViewTarget ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HubColors.Zinc900)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "完成人机验证后自动下载并三级解包",
                    color = HubColors.Zinc100,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = theme.title,
                    color = HubColors.Zinc400,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = HubColors.Zinc800,
                modifier = Modifier.clickable { store.closeWebViewDownload() },
            ) {
                Text(
                    text = "关闭",
                    color = HubColors.Zinc100,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HubColors.Zinc800)
        )

        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onDirectDownload(url: String) {
                                post { store.startDownloadFromVerifiedUrl(theme, url) }
                            }
                        },
                        "GammaBridge",
                    )

                    setDownloadListener { url, _, _, _, _ ->
                        if (url.startsWith("https://")) {
                            store.startDownloadFromVerifiedUrl(theme, url)
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val uri: Uri = request?.url ?: return false
                            val urlStr = uri.toString()
                            if (Regex("^https://[^/]*erista\\.me/(content|nbcontent)/", RegexOption.IGNORE_CASE).containsMatchIn(urlStr)) {
                                store.startDownloadFromVerifiedUrl(theme, urlStr)
                                return true
                            }
                            return !isAllowedWebViewHost(uri.host)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            view?.evaluateJavascript(HSHOP_LINK_OBSERVER_JS, null)
                        }
                    }

                    loadUrl(theme.pageUrl)
                }
            },
        )
    }
}

@Composable
fun ConflictDialogOverlay(
    store: ThemeHubStore,
    state: ThemeHubUiState,
) {
    val prompt = state.conflictPrompt ?: return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = HubColors.Zinc900,
            border = BorderStroke(1.dp, HubColors.Zinc700),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "主题目录已存在",
                    color = HubColors.Zinc100,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = HubColors.Zinc800,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Themes/${prompt.existingFolderName}",
                        color = HubColors.Emerald300,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
                Text(
                    text = "新主题已完成解包并暂存，请选择覆盖原主题或自动重命名保留两者：",
                    color = HubColors.Zinc400,
                    fontSize = 12.sp,
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Amber600,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { store.confirmConflictResolution("overwrite") },
                ) {
                    Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("覆盖原主题", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Emerald600,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { store.confirmConflictResolution("keep_both") },
                ) {
                    Box(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "保留两者（${prompt.suggestedAltName}）",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubColors.Zinc800,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { store.confirmConflictResolution("cancel") },
                ) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("取消", color = HubColors.Zinc300, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun TaskBanner(
    store: ThemeHubStore,
    progress: TaskProgress,
) {
    if (!progress.active && progress.stage != "error") return

    val fraction = when {
        progress.stage == "downloading" && progress.totalBytes != null && progress.totalBytes > 0 ->
            (progress.downloadedBytes.toFloat() / progress.totalBytes.toFloat()).coerceIn(0.05f, 1f)
        progress.stage == "unpacking" -> 0.85f
        progress.stage == "installing" -> 0.95f
        else -> 0.1f
    }

    val detail = if (progress.stage == "downloading") {
        if (progress.totalBytes != null && progress.totalBytes > 0) {
            val pct = ((progress.downloadedBytes * 100) / progress.totalBytes).coerceIn(0, 100)
            "${formatBytes(progress.downloadedBytes)} / ${formatBytes(progress.totalBytes)} ($pct%)"
        } else {
            formatBytes(progress.downloadedBytes)
        }
    } else {
        progress.message
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = HubColors.Zinc900,
        border = BorderStroke(1.dp, HubColors.Zinc700),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.themeTitle.ifEmpty { "正在处理主题" },
                        color = HubColors.Zinc100,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = detail,
                        color = if (progress.stage == "error") HubColors.Red300 else HubColors.Emerald400,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (progress.active && progress.stage == "downloading") {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Zinc800,
                        modifier = Modifier.clickable { store.cancelActiveTask() },
                    ) {
                        Text(
                            text = "取消",
                            color = HubColors.Zinc100,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                } else if (progress.stage == "error") {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HubColors.Zinc800,
                        modifier = Modifier.clickable { store.clearTaskError() },
                    ) {
                        Text(
                            text = "关闭",
                            color = HubColors.Zinc100,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (progress.active) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = HubColors.Emerald500,
                    trackColor = HubColors.Zinc800,
                )
            }
        }
    }
}
