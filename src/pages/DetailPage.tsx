import { Image, Scroll, Text, View } from "nsh";
import {
  closeThemeDetail,
  detailLoading,
  openWebViewDownload,
  selectedDetail,
  selectedTheme,
  settings,
  storageInfo,
} from "../state";

export function DetailPage() {
  return (
    <>
      {selectedTheme() !== null
        ? (() => {
            const item = selectedTheme()!;
            const detail = selectedDetail();
            const display = detail?.summary ?? item;

            return (
              <View class="flex-1 bg-zinc-950">
                {/* Top header */}
                <View class="flex-row items-center border-b border-zinc-800 bg-zinc-900 px-3 py-3 gap-3">
                  <View
                    class="rounded-lg bg-zinc-800 px-3 py-1.5"
                    onPress={() => closeThemeDetail()}
                  >
                    <Text class="text-sm font-medium text-zinc-100">← 返回</Text>
                  </View>
                  <Text class="flex-1 text-base font-bold text-zinc-100 line-clamp-1">
                    {display.title}
                  </Text>
                </View>

                <Scroll style={{ flex: 1 }} contentStyle={{ padding: 14, gap: 14 }}>
                  {/* Theme Preview card (3DS top & bottom screen preview PNG) */}
                  <View class="overflow-hidden rounded-2xl border border-zinc-800 bg-zinc-900 p-3 items-center gap-2">
                    <Text class="self-start text-xs font-semibold text-zinc-400">
                      3DS 上下屏主题预览
                    </Text>
                    <Image
                      src={display.previewUrl}
                      style={{
                        width: "100%",
                        height: 260,
                        borderRadius: 12,
                        backgroundColor: "#18181b",
                        objectFit: "contain",
                      }}
                    />
                  </View>

                  {/* Metadata */}
                  <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-4 gap-2.5">
                    <View class="flex-row items-center gap-3">
                      <Image
                        src={display.iconUrl}
                        style={{
                          width: 48,
                          height: 48,
                          borderRadius: 10,
                          backgroundColor: "#27272a",
                        }}
                      />
                      <View class="flex-1 gap-1">
                        <Text class="text-base font-bold text-zinc-100">{display.title}</Text>
                        <View class="flex-row items-center gap-2">
                          <View class="rounded bg-emerald-900/70 px-2 py-0.5">
                            <Text class="text-xs font-semibold text-emerald-300">
                              {display.regionTag}
                            </Text>
                          </View>
                          <Text class="text-xs text-zinc-400">
                            hShop ID #{display.id}
                          </Text>
                          {detail?.downloads !== null && detail?.downloads !== undefined ? (
                            <Text class="text-xs text-zinc-400">
                              · {detail.downloads.toLocaleString()} 次下载
                            </Text>
                          ) : null}
                        </View>
                      </View>
                    </View>

                    <View class="h-px bg-zinc-800 my-1" />

                    <View class="gap-1.5">
                      <View class="flex-row justify-between">
                        <Text class="text-xs text-zinc-400">体积</Text>
                        <Text class="text-xs font-medium text-zinc-200">
                          {display.sizeDisplay || (detailLoading() ? "加载中…" : "未知")}
                        </Text>
                      </View>
                      <View class="flex-row justify-between">
                        <Text class="text-xs text-zinc-400">Title ID</Text>
                        <Text class="text-xs font-medium text-zinc-200">
                          {display.titleId || "—"}
                        </Text>
                      </View>
                      <View class="flex-row justify-between">
                        <Text class="text-xs text-zinc-400">Product Code</Text>
                        <Text class="text-xs font-medium text-zinc-200">
                          {display.productCode || "CTR-N-THEME"}
                        </Text>
                      </View>
                      <View class="flex-row justify-between gap-2">
                        <Text class="text-xs text-zinc-400">目标安装目录</Text>
                        <Text class="flex-1 text-right text-xs font-medium text-emerald-400 line-clamp-1">
                          {settings().themesDir}
                        </Text>
                      </View>
                    </View>
                  </View>

                  {/* Permission reminder if not yet granted on Android */}
                  {!storageInfo().permission.granted ? (
                    <View class="rounded-xl border border-amber-800 bg-amber-950/60 p-3">
                      <Text class="text-xs text-amber-300">
                        提示：尚未授予「所有文件访问权限」，安装写入 Themes 目录前请先在「设置」页开启权限。
                      </Text>
                    </View>
                  ) : null}

                  {/* Download & unpack CTA */}
                  <View
                    class="items-center rounded-2xl bg-emerald-600 py-3.5"
                    onPress={() => openWebViewDownload(display)}
                  >
                    <Text class="text-base font-bold text-white">
                      下载并自动解包安装
                    </Text>
                  </View>

                  <Text class="text-xs text-zinc-500 text-center">
                    将弹出 hShop 官方页面完成验证，验证后自动流式下载并执行 CIA → NCCH → RomFS → ZIP 三级解包。安装完成后请在 GammaOS「Settings › Theme Settings › 3DS Theme」启用。
                  </Text>
                </Scroll>
              </View>
            );
          })()
        : null}
    </>
  );
}
