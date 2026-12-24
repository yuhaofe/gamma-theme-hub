import { mount, Text, View } from "nsh";
import { Window } from "nsh/desktop";
import { ConflictModal } from "./src/components/ConflictModal";
import { DualPreviewPane } from "./src/components/DualPreviewPane";
import { TaskBanner } from "./src/components/TaskBanner";
import { WebViewDownloadSheet } from "./src/components/WebViewDownloadSheet";
import { BrowsePage } from "./src/pages/BrowsePage";
import { DetailPage } from "./src/pages/DetailPage";
import { InstalledPage } from "./src/pages/InstalledPage";
import { SettingsPage } from "./src/pages/SettingsPage";
import {
  activeTab,
  loadBrowsePage,
  loadPersistedSettings,
  refreshDisplayInfo,
  refreshInstalledThemes,
  resolveDisplayMode,
  selectedTheme,
  selectTab,
  settings,
  toastMessage,
  toggleSwapScreens,
} from "./src/state";
import type { AppTab } from "./src/types";

const TABS: { id: AppTab; label: string }[] = [
  { id: "browse", label: "hShop 主题" },
  { id: "installed", label: "已安装" },
  { id: "settings", label: "设置" },
];

let bootstrapped = false;
function bootstrapOnce() {
  if (bootstrapped) return;
  bootstrapped = true;
  void loadPersistedSettings().then(() => {
    refreshDisplayInfo();
    void refreshInstalledThemes();
    void loadBrowsePage(true);
  });
}

function ControlScreenPane(props: { isDualStack: boolean; isHardwareDual: boolean }) {
  const dualActive = () => props.isDualStack || props.isHardwareDual;
  const swapped = () => settings().swapScreens;
  const controlLabel = () => {
    if (props.isHardwareDual) return "双物理屏 · 触控操作";
    return swapped() ? "上屏 · 触控操作" : "下屏 · 触控操作";
  };

  return (
    <View class="relative flex-1 bg-zinc-950 overflow-hidden">
      {/* Compact control header */}
      {dualActive() ? (
        <View class="flex-row items-center justify-between border-b border-zinc-800 bg-zinc-900 px-3 py-1.5 gap-2">
          <View class="flex-row items-center gap-2 flex-1">
            <Text class="text-xs font-bold text-zinc-100 line-clamp-1">
              Gamma Theme Hub
            </Text>
            <View class="rounded-full bg-zinc-800 px-2 py-0.5">
              <Text class="text-xs font-medium text-emerald-400">
                {controlLabel()}
              </Text>
            </View>
          </View>
          <View
            class="rounded-lg border border-zinc-700 bg-zinc-800 px-2.5 py-1"
            onPress={() => {
              void toggleSwapScreens();
            }}
          >
            <Text class="text-xs font-semibold text-zinc-200">⇄ 交换</Text>
          </View>
        </View>
      ) : (
        <View class="flex-row items-center justify-between border-b border-zinc-800 bg-zinc-900 px-4 py-3 gap-2">
          <View class="gap-0.5 flex-1">
            <Text class="text-base font-bold text-zinc-100">Gamma Theme Hub</Text>
            <Text class="text-xs text-zinc-400">
              GammaOS 3DS 主题下载与解包工具
            </Text>
          </View>
          <View class="flex-row items-center gap-1.5">
            <View
              class="rounded-full border border-zinc-700 bg-zinc-800 px-2.5 py-1"
              onPress={() => {
                void toggleSwapScreens();
              }}
            >
              <Text class="text-xs font-semibold text-zinc-200">双屏模式</Text>
            </View>
            <View class="rounded-full bg-emerald-950 border border-emerald-800 px-2.5 py-1">
              <Text class="text-xs font-semibold text-emerald-400">hShop</Text>
            </View>
          </View>
        </View>
      )}

      {/* Tab content */}
      <View class="flex-1">
        {activeTab() === "browse" ? <BrowsePage dualScreen={dualActive()} /> : null}
        {activeTab() === "installed" ? <InstalledPage dualScreen={dualActive()} /> : null}
        {activeTab() === "settings" ? <SettingsPage dualScreen={dualActive()} /> : null}
      </View>

      <TaskBanner />

      {/* Bottom navigation bar */}
      <View
        class={
          dualActive()
            ? "flex-row border-t border-zinc-800 bg-zinc-900 px-2 py-1.5 gap-1.5"
            : "flex-row border-t border-zinc-800 bg-zinc-900 px-2 py-2 gap-2"
        }
      >
        {TABS.map((tab) => (
          <View
            class={
              activeTab() === tab.id
                ? dualActive()
                  ? "flex-1 items-center rounded-xl bg-emerald-600/20 border border-emerald-600/50 py-1.5"
                  : "flex-1 items-center rounded-xl bg-emerald-600/20 border border-emerald-600/50 py-2.5"
                : dualActive()
                  ? "flex-1 items-center rounded-xl py-1.5"
                  : "flex-1 items-center rounded-xl py-2.5"
            }
            onPress={() => selectTab(tab.id)}
          >
            <Text
              class={
                activeTab() === tab.id
                  ? "text-xs font-bold text-emerald-400"
                  : "text-xs font-medium text-zinc-400"
              }
            >
              {tab.label}
            </Text>
          </View>
        ))}
      </View>

      {/* In DualStack mode, keep WebView Turnstile and Conflict dialogs inside the Control Screen half */}
      {props.isDualStack ? (
        <>
          <WebViewDownloadSheet inlinePane={true} />
          <ConflictModal compact={true} />
        </>
      ) : null}
    </View>
  );
}

export function App() {
  bootstrapOnce();

  const mode = () => resolveDisplayMode();
  const isDualStack = () => mode() === "dual_stack";
  const isHardwareDual = () => mode() === "dual_hardware";
  const swapped = () => settings().swapScreens;
  const gapHeight = () => Math.max(2, settings().screenGapPx);

  return (
    <View
      class="flex-1 bg-zinc-950"
      style={{
        paddingTop: "env(safe-area-inset-top)",
        paddingBottom: "env(safe-area-inset-bottom)",
        paddingLeft: "env(safe-area-inset-left)",
        paddingRight: "env(safe-area-inset-right)",
      }}
    >
      {isDualStack() ? (
        /* GammaOS DualStack top/bottom 50/50 layout (swappable!) */
        <View class="flex-1">
          {swapped() ? (
            <>
              <ControlScreenPane isDualStack={true} isHardwareDual={false} />
              <View
                class="w-full bg-black border-t border-b border-zinc-800"
                style={{ height: gapHeight() }}
              />
              <DualPreviewPane />
            </>
          ) : (
            <>
              <DualPreviewPane />
              <View
                class="w-full bg-black border-t border-b border-zinc-800"
                style={{ height: gapHeight() }}
              />
              <ControlScreenPane isDualStack={true} isHardwareDual={false} />
            </>
          )}
        </View>
      ) : isHardwareDual() ? (
        /* True 2-display hardware mode: full Activity is Control Screen, other Display shows native Presentation */
        <View class="flex-1">
          <ControlScreenPane isDualStack={false} isHardwareDual={true} />
          <WebViewDownloadSheet />
          <ConflictModal />
        </View>
      ) : selectedTheme() !== null ? (
        /* Single-screen Detail view */
        <View class="flex-1">
          <DetailPage />
          <TaskBanner />
          <WebViewDownloadSheet />
          <ConflictModal />
        </View>
      ) : (
        /* Single-screen Main view */
        <View class="flex-1">
          <ControlScreenPane isDualStack={false} isHardwareDual={false} />
          <WebViewDownloadSheet />
          <ConflictModal />
        </View>
      )}

      {/* Global Toast */}
      {toastMessage() !== null ? (
        <View class="absolute left-4 right-4 bottom-16 items-center">
          <View class="rounded-xl border border-zinc-700 bg-zinc-900 px-4 py-2">
            <Text class="text-xs font-medium text-zinc-100">{toastMessage()}</Text>
          </View>
        </View>
      ) : null}
    </View>
  );
}

mount(() => (
  <Window id="main" title="Gamma Theme Hub">
    {App}
  </Window>
));
