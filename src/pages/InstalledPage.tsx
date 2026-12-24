import { Image, List, signal, Text, View } from "nsh";
import { Input } from "nsh/base";
import { deleteInstalled, formatBytes, renameInstalled } from "../bridge";
import {
  focusInstalledTheme,
  focusedInstalledTheme,
  importLocalThemeFile,
  installedLoading,
  installedThemes,
  refreshInstalledThemes,
  settings,
  showToast,
} from "../state";
import type { InstalledTheme } from "../types";

const localPathInput = signal("");
const showImportPanel = signal(false);
const pendingDelete = signal<InstalledTheme | null>(null);
const renamingTheme = signal<InstalledTheme | null>(null);
const renameDraft = signal("");

export function InstalledPage(props: { dualScreen?: boolean }) {
  return (
    <View class="flex-1 bg-zinc-950">
      {/* Header bar */}
      <View class={props.dualScreen ? "px-2.5 pt-2 pb-1.5 gap-1.5" : "px-3 pt-3 pb-2 gap-2"}>
        <View class="flex-row items-center justify-between gap-2">
          <View class="flex-1 gap-0.5">
            <Text class="text-sm font-bold text-zinc-100">
              已安装主题（{installedThemes().length}）
            </Text>
            <Text class="text-xs text-zinc-400 line-clamp-1">
              {settings().themesDir}
            </Text>
          </View>
          <View class="flex-row items-center gap-1.5">
            <View
              class="rounded-xl bg-zinc-800 px-2.5 py-1.5"
              onPress={() => showImportPanel.set(!showImportPanel())}
            >
              <Text class="text-xs font-semibold text-emerald-400">
                导入本地 CIA/ZIP
              </Text>
            </View>
            <View
              class="rounded-xl bg-zinc-800 px-2.5 py-1.5"
              onPress={() => {
                void refreshInstalledThemes();
              }}
            >
              <Text class="text-xs font-medium text-zinc-200">刷新</Text>
            </View>
          </View>
        </View>

        {/* Optional local CIA/ZIP import panel */}
        {showImportPanel() ? (
          <View class="rounded-xl border border-zinc-800 bg-zinc-900 p-2.5 gap-2">
            <Text class="text-xs font-medium text-zinc-300">
              输入设备上的 .cia 或 .zip 主题包路径，自动三级解包到 GammaOS Themes 目录：
            </Text>
            <View class="flex-row items-center gap-2">
              <View class="flex-1 rounded-lg border border-zinc-700 bg-zinc-950 px-2.5 py-1.5">
                <Input
                  value={localPathInput()}
                  placeholder="/storage/emulated/0/Download/theme.cia"
                  onChange={(e) => localPathInput.set(e.value)}
                  style={{ color: "#f4f4f5", fontSize: 13 }}
                />
              </View>
              <View
                class="rounded-lg bg-emerald-600 px-3 py-1.5"
                onPress={() => {
                  const p = localPathInput();
                  void importLocalThemeFile(p);
                }}
              >
                <Text class="text-xs font-semibold text-white">解包安装</Text>
              </View>
            </View>
          </View>
        ) : null}
      </View>

      {/* Installed list */}
      <List
        each={installedThemes()}
        keyExtractor={(t) => t.folderName}
        style={{ flex: 1 }}
        contentStyle={{
          paddingLeft: props.dualScreen ? 10 : 12,
          paddingRight: props.dualScreen ? 10 : 12,
          paddingBottom: 16,
          gap: props.dualScreen ? 6 : 8,
        }}
        empty={
          <View class="items-center justify-center py-12 gap-2 px-6">
            <Text class="text-sm font-medium text-zinc-300">
              {installedLoading() ? "正在扫描本地 Themes 目录…" : "还没有已安装的 3DS 主题"}
            </Text>
            <Text class="text-xs text-zinc-500 text-center">
              在「hShop 主题」页下载主题，或点击右上角导入本地 .cia / .zip 主题包。
            </Text>
          </View>
        }
      >
        {(item) => {
          const isFocused = () =>
            Boolean(
              props.dualScreen &&
                focusedInstalledTheme()?.folderName === item().folderName,
            );

          return (
            <View
              class={
                isFocused()
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/25 p-2.5 gap-2"
                  : "rounded-xl border border-zinc-800 bg-zinc-900 p-3 gap-2"
              }
              onPress={() => {
                if (props.dualScreen) {
                  focusInstalledTheme(item());
                }
              }}
            >
              <View class="flex-row items-center gap-2.5">
                {item().hasPreview && item().previewPath !== null ? (
                  <Image
                    src={`file://${item().previewPath}`}
                    style={{
                      width: props.dualScreen ? 46 : 56,
                      height: props.dualScreen ? 46 : 56,
                      borderRadius: 9,
                      backgroundColor: "#27272a",
                      objectFit: "cover",
                    }}
                  />
                ) : null}
                <View class="flex-1 gap-0.5">
                  <Text
                    class={
                      isFocused()
                        ? "text-sm font-bold text-emerald-200 line-clamp-1"
                        : "text-sm font-semibold text-zinc-100 line-clamp-1"
                    }
                  >
                    {item().displayName}
                  </Text>
                  <Text class="text-xs text-zinc-400 line-clamp-1">
                    目录：{item().folderName}
                  </Text>
                  <View class="flex-row items-center gap-1.5">
                    <View class="rounded bg-zinc-800 px-1.5 py-0.5">
                      <Text class="text-xs text-zinc-300">
                        {formatBytes(item().totalBytes)}
                      </Text>
                    </View>
                    {item().hasBgm ? (
                      <View class="rounded bg-indigo-950 px-1.5 py-0.5">
                        <Text class="text-xs text-indigo-300">BGM</Text>
                      </View>
                    ) : null}
                    {item().hasSmdh ? (
                      <View class="rounded bg-emerald-950 px-1.5 py-0.5">
                        <Text class="text-xs text-emerald-300">SMDH</Text>
                      </View>
                    ) : null}
                  </View>
                </View>

                <View class="flex-row items-center gap-1.5">
                  <View
                    class="rounded-lg bg-zinc-800 px-2.5 py-1.5"
                    onPress={() => {
                      const current = item();
                      renamingTheme.set(current);
                      renameDraft.set(current.folderName);
                    }}
                  >
                    <Text class="text-xs font-medium text-zinc-200">重命名</Text>
                  </View>
                  <View
                    class="rounded-lg bg-red-950 px-2.5 py-1.5"
                    onPress={() => pendingDelete.set(item())}
                  >
                    <Text class="text-xs font-medium text-red-300">删除</Text>
                  </View>
                </View>
              </View>
            </View>
          );
        }}
      </List>

      {/* Delete confirmation modal */}
      {pendingDelete() !== null
        ? (() => {
            const t = pendingDelete()!;
            return (
              <View
                class="absolute inset-0 items-center justify-center p-4"
                style={{ backgroundColor: "rgba(0, 0, 0, 0.76)" }}
              >
                <View class="w-full max-w-sm rounded-2xl border border-zinc-700 bg-zinc-900 p-4 gap-3.5">
                  <Text class="text-base font-bold text-zinc-100">确认删除主题？</Text>
                  <Text class="text-xs text-zinc-300">
                    将永久删除目录 Themes/{t.folderName} 及其内部主题文件。
                  </Text>
                  <View class="flex-row justify-end gap-2">
                    <View
                      class="rounded-xl bg-zinc-800 px-4 py-2"
                      onPress={() => pendingDelete.set(null)}
                    >
                      <Text class="text-xs text-zinc-300">取消</Text>
                    </View>
                    <View
                      class="rounded-xl bg-red-600 px-4 py-2"
                      onPress={() => {
                        const folder = t.folderName;
                        pendingDelete.set(null);
                        void deleteInstalled(settings().themesDir, folder)
                          .then(() => {
                            showToast(`已删除 ${folder}`);
                            return refreshInstalledThemes();
                          })
                          .catch((err) => showToast(`删除失败: ${String(err)}`));
                      }}
                    >
                      <Text class="text-xs font-semibold text-white">删除</Text>
                    </View>
                  </View>
                </View>
              </View>
            );
          })()
        : null}

      {/* Rename modal */}
      {renamingTheme() !== null
        ? (() => {
            const t = renamingTheme()!;
            return (
              <View
                class="absolute inset-0 items-center justify-center p-4"
                style={{ backgroundColor: "rgba(0, 0, 0, 0.76)" }}
              >
                <View class="w-full max-w-sm rounded-2xl border border-zinc-700 bg-zinc-900 p-4 gap-3.5">
                  <Text class="text-base font-bold text-zinc-100">重命名主题目录</Text>
                  <View class="rounded-xl border border-zinc-700 bg-zinc-950 px-3 py-2">
                    <Input
                      value={renameDraft()}
                      placeholder="输入新名称（支持中日文）"
                      onChange={(e) => renameDraft.set(e.value)}
                      style={{ color: "#f4f4f5", fontSize: 14 }}
                    />
                  </View>
                  <View class="flex-row justify-end gap-2">
                    <View
                      class="rounded-xl bg-zinc-800 px-4 py-2"
                      onPress={() => renamingTheme.set(null)}
                    >
                      <Text class="text-xs text-zinc-300">取消</Text>
                    </View>
                    <View
                      class="rounded-xl bg-emerald-600 px-4 py-2"
                      onPress={() => {
                        const oldName = t.folderName;
                        const nextName = renameDraft();
                        renamingTheme.set(null);
                        void renameInstalled(settings().themesDir, oldName, nextName)
                          .then((finalName) => {
                            showToast(`已重命名为 ${finalName}`);
                            return refreshInstalledThemes();
                          })
                          .catch((err) => showToast(`重命名失败: ${String(err)}`));
                      }}
                    >
                      <Text class="text-xs font-semibold text-white">确认</Text>
                    </View>
                  </View>
                </View>
              </View>
            );
          })()
        : null}
    </View>
  );
}
