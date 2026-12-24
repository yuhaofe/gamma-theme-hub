import { Text, View, WebView } from "nsh";
import { validateDownloadUrl } from "../bridge";
import {
  closeWebViewDownload,
  importLocalThemeFile,
  showToast,
  startDownloadFromVerifiedUrl,
  webViewTarget,
} from "../state";

/**
 * Injected script that observes `#landing-box` after the user completes Cloudflare Turnstile
 * on `hshop.erista.me/t/{id}` and forwards the authorized direct download link to Native Shell.
 * Does not automate or bypass any verification challenge.
 */
const HSHOP_LINK_OBSERVER_JS = `
(function() {
  if (window.__gammaThemeHubHooked) return;
  window.__gammaThemeHubHooked = true;
  var posted = false;

  function findDirectLink() {
    var links = document.querySelectorAll('#landing-box a[href], a[href*="download"]');
    for (var i = 0; i < links.length; i++) {
      var href = links[i].href || '';
      if (/^https:\\/\\/[^/]*erista\\.me\\/(content|nbcontent)\\//i.test(href)) {
        return href;
      }
    }
    return null;
  }

  function notifyIfReady() {
    if (posted) return;
    var url = findDirectLink();
    if (url && window.nsh && window.nsh.postMessage) {
      posted = true;
      window.nsh.postMessage(JSON.stringify({ type: 'direct_download', url: url }));
    }
  }

  document.addEventListener('click', function(ev) {
    var el = ev.target;
    while (el && el.tagName !== 'A') el = el.parentElement;
    if (el && el.href && /^https:\\/\\/[^/]*erista\\.me\\/(content|nbcontent)\\//i.test(el.href)) {
      ev.preventDefault();
      if (window.nsh && window.nsh.postMessage) {
        posted = true;
        window.nsh.postMessage(JSON.stringify({ type: 'direct_download', url: el.href }));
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
`;

export function WebViewDownloadSheet(props: { inlinePane?: boolean }) {
  return (
    <>
      {webViewTarget() !== null
        ? (() => {
            const theme = webViewTarget()!;
            return (
              <View
                class="absolute inset-0 bg-zinc-950"
                style={
                  props.inlinePane
                    ? undefined
                    : {
                        paddingTop: "env(safe-area-inset-top)",
                        paddingBottom: "env(safe-area-inset-bottom)",
                      }
                }
              >
                <View class="flex-row items-center justify-between border-b border-zinc-800 bg-zinc-900 px-3 py-2.5 gap-2">
                  <View class="flex-1 gap-0.5">
                    <Text class="text-xs font-bold text-zinc-100 line-clamp-1">
                      完成验证后自动下载并解包
                    </Text>
                    <Text class="text-xs text-zinc-400 line-clamp-1">
                      {theme.title} · 请在下方完成人机验证
                    </Text>
                  </View>
                  <View
                    class="rounded-lg bg-zinc-800 px-3 py-1.5"
                    onPress={() => closeWebViewDownload()}
                  >
                    <Text class="text-xs font-medium text-zinc-200">关闭</Text>
                  </View>
                </View>

                <WebView
                  src={theme.pageUrl}
                  allowNavigation={[
                    "hshop.erista.me",
                    "*.erista.me",
                    "challenges.cloudflare.com",
                    "*.cloudflare.com",
                  ]}
                  javaScriptEnabled={true}
                  injectedJavaScript={HSHOP_LINK_OBSERVER_JS}
                  style={{ flex: 1 }}
                  onMessage={(ev) => {
                    try {
                      const payload = JSON.parse(ev.data) as {
                        type?: string;
                        url?: string;
                      };
                      if (payload.type === "direct_download" && payload.url) {
                        const safeUrl = validateDownloadUrl(payload.url);
                        void startDownloadFromVerifiedUrl(theme, safeUrl);
                      }
                    } catch (err) {
                      showToast(`下载地址校验失败: ${String(err)}`);
                    }
                  }}
                  onDownload={(dl) => {
                    if (dl.state === "finished" && dl.path) {
                      closeWebViewDownload();
                      void importLocalThemeFile(dl.path, {
                        title: theme.title,
                        regionTag: theme.regionTag,
                      });
                    } else if (dl.state === "failed") {
                      showToast(`WebView 下载失败: ${dl.message ?? "未知错误"}`);
                    }
                  }}
                  onError={(err) => {
                    showToast(`页面加载失败: ${err.message}`);
                  }}
                />
              </View>
            );
          })()
        : null}
    </>
  );
}
