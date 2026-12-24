import { mount, Text, View } from "nsh";
import { Window } from "nsh/desktop";
import { ConflictModal } from "./src/components/ConflictModal";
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
  refreshInstalledThemes,
  selectedTheme,
  toastMessage,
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
    void refreshInstalledThemes();
    void loadBrowsePage(true);
  });
}

export function App() {
  bootstrapOnce();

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
      {/* Main view or Detail view */}
      {selectedTheme() !== null ? (
        <View class="flex-1">
          <DetailPage />
          <TaskBanner />
        </View>
      ) : (
        <View class="flex-1">
          {/* App top bar */}
          <View class="flex-row items-center justify-between border-b border-zinc-800 bg-zinc-900 px-4 py-3">
            <View class="gap-0.5">
              <Text class="text-base font-bold text-zinc-100">
                Gamma Theme Hub
              </Text>
              <Text class="text-xs text-zinc-400">
                GammaOS 3DS 主题下载与解包工具
              </Text>
            </View>
            <View class="rounded-full bg-emerald-950 border border-emerald-800 px-2.5 py-1">
              <Text class="text-xs font-semibold text-emerald-400">hShop</Text>
            </View>
          </View>

          {/* Tab content */}
          <View class="flex-1">
            {activeTab() === "browse" ? <BrowsePage /> : null}
            {activeTab() === "installed" ? <InstalledPage /> : null}
            {activeTab() === "settings" ? <SettingsPage /> : null}
          </View>

          <TaskBanner />

          {/* Bottom navigation bar */}
          <View class="flex-row border-t border-zinc-800 bg-zinc-900 px-2 py-2 gap-2">
            {TABS.map((tab) => (
              <View
                class={
                  activeTab() === tab.id
                    ? "flex-1 items-center rounded-xl bg-emerald-600/20 border border-emerald-600/50 py-2.5"
                    : "flex-1 items-center rounded-xl py-2.5"
                }
                onPress={() => {
                  activeTab.set(tab.id);
                  if (tab.id === "installed") {
                    void refreshInstalledThemes();
                  }
                }}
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
        </View>
      )}

      {/* Global Toast */}
      {toastMessage() !== null ? (
        <View class="absolute left-4 right-4 bottom-20 items-center">
          <View class="rounded-xl border border-zinc-700 bg-zinc-900 px-4 py-2.5">
            <Text class="text-xs font-medium text-zinc-100">{toastMessage()}</Text>
          </View>
        </View>
      ) : null}

      {/* Embedded WebView Turnstile Sheet & Conflict Resolution Dialog */}
      <WebViewDownloadSheet />
      <ConflictModal />
    </View>
  );
}

mount(() => (
  <Window id="main" title="Gamma Theme Hub">
    {App}
  </Window>
));
