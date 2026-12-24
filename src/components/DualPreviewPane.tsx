import { Image, Text, View } from "nsh";
import { formatBytes } from "../bridge";
import {
  activeTab,
  displayInfo,
  focusedBrowseDetail,
  focusedBrowseTheme,
  focusedInstalledTheme,
  installedThemes,
  openWebViewDownload,
  settings,
  storageInfo,
  taskProgress,
  toggleSwapScreens,
  webViewTarget,
} from "../state";
import type { ThemeSummary } from "../types";

function isInstalledMatch(item: ThemeSummary): boolean {
  const target = item.title.toLowerCase();
  return installedThemes().some(
    (t) =>
      t.displayName.toLowerCase().includes(target) ||
      t.folderName.toLowerCase().includes(target),
  );
}

/**
 * Dedicated 3DS-style Display Screen pane for GammaOS DualStack mode.
 * Renders on the top screen by default (or bottom screen when `swapScreens` is enabled),
 * syncing live with the user's focused item on the Control Screen.
 */
export function DualPreviewPane() {
  const swapped = () => settings().swapScreens;
  const screenPositionLabel = () => (swapped() ? "下屏 · 预览展示" : "上屏 · 预览展示");
  const controlSideLabel = () => (swapped() ? "上屏" : "下屏");

  return (
    <View class="flex-1 bg-zinc-950 overflow-hidden">
      {/* Slim 3DS-style top HUD */}
      <View class="flex-row items-center justify-between border-b border-zinc-800/90 bg-zinc-900/95 px-3 py-1.5 gap-2">
        <View class="flex-row items-center gap-2 flex-1">
          <View class="h-2 w-2 rounded-full bg-emerald-400" />
          <Text class="text-xs font-bold text-emerald-400 line-clamp-1">
            {screenPositionLabel()}
          </Text>
          <Text class="text-xs text-zinc-500 line-clamp-1">
            {activeTab() === "browse"
              ? "· hShop 3DS 预览"
              : activeTab() === "installed"
                ? "· 本地主题预览"
                : "· 双屏布局状态"}
          </Text>
        </View>
        <View
          class="rounded-lg border border-zinc-700 bg-zinc-800 px-2.5 py-1"
          onPress={() => {
            void toggleSwapScreens();
          }}
        >
          <Text class="text-xs font-semibold text-zinc-200">⇄ 交换上下屏</Text>
        </View>
      </View>

      {/* Main preview content */}
      {webViewTarget() !== null ? (
        (() => {
          const theme = webViewTarget()!;
          return (
            <View class="flex-1 p-2.5 gap-2">
              <View class="flex-1 overflow-hidden rounded-2xl border border-emerald-800/70 bg-zinc-900 p-2 items-center justify-center">
                <Image
                  src={theme.previewUrl}
                  style={{
                    width: "100%",
                    height: "100%",
                    borderRadius: 10,
                    backgroundColor: "#18181b",
                    objectFit: "contain",
                  }}
                />
              </View>
              <View class="rounded-xl border border-emerald-800/60 bg-emerald-950/35 px-3 py-2 gap-0.5">
                <Text class="text-xs font-bold text-emerald-300 line-clamp-1">
                  正在验证下载：{theme.title}
                </Text>
                <Text class="text-xs text-zinc-300 line-clamp-2">
                  请在{controlSideLabel()}完成 Cloudflare 人机验证，通过后将自动流式下载并执行 CIA → NCCH → RomFS → ZIP 三级解包。
                </Text>
              </View>
            </View>
          );
        })()
      ) : activeTab() === "browse" ? (
        focusedBrowseTheme() !== null ? (
          (() => {
            const item = focusedBrowseTheme()!;
            const detail = focusedBrowseDetail();
            const display = detail?.summary ?? item;
            const prog = taskProgress();
            const isThisDownloading = prog.active && prog.themeId === display.id;
            const percent =
              prog.stage === "downloading" && prog.totalBytes && prog.totalBytes > 0
                ? Math.min(100, Math.round((prog.downloadedBytes / prog.totalBytes) * 100))
                : prog.stage === "unpacking"
                  ? 85
                  : prog.stage === "installing"
                    ? 95
                    : 15;

            return (
              <View class="flex-1 p-2.5 gap-2">
                {/* Large 3DS top+bottom theme artwork */}
                <View class="flex-1 overflow-hidden rounded-2xl border border-zinc-800 bg-zinc-900 p-2 items-center justify-center">
                  <Image
                    src={display.previewUrl}
                    style={{
                      width: "100%",
                      height: "100%",
                      borderRadius: 10,
                      backgroundColor: "#18181b",
                      objectFit: "contain",
                    }}
                  />
                </View>

                {/* Metadata + direct download bar */}
                <View class="rounded-xl border border-zinc-800 bg-zinc-900 px-3 py-2 gap-1.5">
                  <View class="flex-row items-center gap-2.5">
                    <Image
                      src={display.iconUrl}
                      style={{
                        width: 36,
                        height: 36,
                        borderRadius: 8,
                        backgroundColor: "#27272a",
                      }}
                    />
                    <View class="flex-1 gap-0.5">
                      <Text class="text-sm font-bold text-zinc-100 line-clamp-1">
                        {display.title}
                      </Text>
                      <View class="flex-row items-center gap-1.5">
                        <View class="rounded bg-emerald-900/70 px-1.5 py-0.5">
                          <Text class="text-xs font-semibold text-emerald-300">
                            {display.regionTag}
                          </Text>
                        </View>
                        <Text class="text-xs text-zinc-400">
                          {display.sizeDisplay || "CIA"}
                        </Text>
                        <Text class="text-xs text-zinc-500">#{display.id}</Text>
                        {detail?.downloads !== null && detail?.downloads !== undefined ? (
                          <Text class="text-xs text-zinc-400">
                            · {detail.downloads.toLocaleString()} 下载
                          </Text>
                        ) : null}
                        {isInstalledMatch(display) ? (
                          <View class="rounded bg-emerald-950 border border-emerald-800 px-1.5 py-0.5">
                            <Text class="text-xs text-emerald-300">已安装</Text>
                          </View>
                        ) : null}
                      </View>
                    </View>
                    <View
                      class="rounded-xl bg-emerald-600 px-3 py-2"
                      onPress={() => openWebViewDownload(display)}
                    >
                      <Text class="text-xs font-bold text-white">下载安装</Text>
                    </View>
                  </View>

                  {isThisDownloading ? (
                    <View class="gap-1 pt-0.5">
                      <Text class="text-xs text-emerald-400 line-clamp-1">
                        {prog.stage === "downloading" && prog.totalBytes
                          ? `下载中 ${formatBytes(prog.downloadedBytes)} / ${formatBytes(prog.totalBytes)} (${percent}%)`
                          : prog.message}
                      </Text>
                      <View class="h-1.5 w-full overflow-hidden rounded-full bg-zinc-800">
                        <View
                          class="h-full rounded-full bg-emerald-500"
                          style={{ width: `${Math.max(8, percent)}%` }}
                        />
                      </View>
                    </View>
                  ) : null}
                </View>
              </View>
            );
          })()
        ) : (
          <View class="flex-1 items-center justify-center p-4 gap-2">
            <Text class="text-base font-bold text-zinc-200">Gamma Theme Hub</Text>
            <Text class="text-xs text-zinc-400 text-center">
              在{controlSideLabel()}点选任意 hShop 3DS 主题，即可在此实时查看大图预览与元数据
            </Text>
          </View>
        )
      ) : activeTab() === "installed" ? (
        focusedInstalledTheme() !== null ? (
          (() => {
            const inst = focusedInstalledTheme()!;
            return (
              <View class="flex-1 p-2.5 gap-2">
                <View class="flex-1 overflow-hidden rounded-2xl border border-zinc-800 bg-zinc-900 p-2 items-center justify-center">
                  {inst.hasPreview && inst.previewPath !== null ? (
                    <Image
                      src={`file://${inst.previewPath}`}
                      style={{
                        width: "100%",
                        height: "100%",
                        borderRadius: 10,
                        backgroundColor: "#18181b",
                        objectFit: "contain",
                      }}
                    />
                  ) : (
                    <View class="items-center gap-1.5 px-4">
                      <Text class="text-sm font-bold text-zinc-200 line-clamp-1">
                        {inst.displayName}
                      </Text>
                      <Text class="text-xs text-zinc-500 text-center">
                        该本地主题目录未包含 preview.png，但已包含 GammaOS 所需的 body_LZ.bin
                      </Text>
                    </View>
                  )}
                </View>

                <View class="rounded-xl border border-zinc-800 bg-zinc-900 px-3 py-2 gap-1">
                  <View class="flex-row items-center justify-between gap-2">
                    <Text class="flex-1 text-sm font-bold text-zinc-100 line-clamp-1">
                      {inst.displayName}
                    </Text>
                    <View class="flex-row items-center gap-1.5">
                      <View class="rounded bg-zinc-800 px-1.5 py-0.5">
                        <Text class="text-xs text-zinc-300">
                          {formatBytes(inst.totalBytes)}
                        </Text>
                      </View>
                      {inst.hasBgm ? (
                        <View class="rounded bg-indigo-950 px-1.5 py-0.5">
                          <Text class="text-xs text-indigo-300">BGM</Text>
                        </View>
                      ) : null}
                      {inst.hasSmdh ? (
                        <View class="rounded bg-emerald-950 px-1.5 py-0.5">
                          <Text class="text-xs text-emerald-300">SMDH</Text>
                        </View>
                      ) : null}
                    </View>
                  </View>
                  <Text class="text-xs text-zinc-400 line-clamp-1">
                    目录：Themes/{inst.folderName}
                    {inst.author ? ` · 作者：${inst.author}` : ""}
                  </Text>
                </View>
              </View>
            );
          })()
        ) : (
          <View class="flex-1 items-center justify-center p-4 gap-2">
            <Text class="text-sm font-bold text-zinc-200">本地已安装主题预览</Text>
            <Text class="text-xs text-zinc-400 text-center">
              目标目录：{settings().themesDir}
            </Text>
          </View>
        )
      ) : (
        /* Settings tab preview: live dual-screen schematic & device diagnostics */
        <View class="flex-1 p-3 justify-center gap-2.5">
          <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-2.5">
            <View class="flex-row items-center justify-between">
              <Text class="text-sm font-bold text-zinc-100">
                GammaOS 双屏拓扑示意
              </Text>
              <View class="rounded-full bg-emerald-950 border border-emerald-800 px-2 py-0.5">
                <Text class="text-xs font-semibold text-emerald-300">
                  {displayInfo().displayCount} 块屏幕
                </Text>
              </View>
            </View>

            {/* Visual Top / Bottom screen cards */}
            <View class="gap-1.5">
              <View
                class={
                  swapped()
                    ? "rounded-xl border border-zinc-700 bg-zinc-950 px-3 py-2 flex-row items-center justify-between"
                    : "rounded-xl border border-emerald-600/70 bg-emerald-950/30 px-3 py-2 flex-row items-center justify-between"
                }
              >
                <Text class="text-xs font-semibold text-zinc-200">上屏（Top）</Text>
                <Text
                  class={
                    swapped()
                      ? "text-xs font-semibold text-zinc-300"
                      : "text-xs font-bold text-emerald-300"
                  }
                >
                  {swapped() ? "触控操作与列表" : "3DS 主题大图预览"}
                </Text>
              </View>
              <View
                class={
                  swapped()
                    ? "rounded-xl border border-emerald-600/70 bg-emerald-950/30 px-3 py-2 flex-row items-center justify-between"
                    : "rounded-xl border border-zinc-700 bg-zinc-950 px-3 py-2 flex-row items-center justify-between"
                }
              >
                <Text class="text-xs font-semibold text-zinc-200">下屏（Bottom）</Text>
                <Text
                  class={
                    swapped()
                      ? "text-xs font-bold text-emerald-300"
                      : "text-xs font-semibold text-zinc-300"
                  }
                >
                  {swapped() ? "3DS 主题大图预览" : "触控操作与列表"}
                </Text>
              </View>
            </View>

            <View class="gap-0.5">
              <Text class="text-xs text-zinc-400 line-clamp-1">
                包名：com.yuhaofe.gammathemehub · 设备：{displayInfo().deviceModel || "GammaOS"}
              </Text>
              <Text class="text-xs text-zinc-400 line-clamp-1">
                存储权限：{storageInfo().permission.granted ? "已授权" : "未授权"} · 目录：{settings().themesDir}
              </Text>
            </View>
          </View>
        </View>
      )}
    </View>
  );
}
