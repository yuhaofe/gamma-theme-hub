import { Scroll, signal, Text, View } from "nsh";
import { Input } from "nsh/base";
import { openStorageSettings } from "../bridge";
import {
  refreshStorageInfo,
  settings,
  showToast,
  storageInfo,
  updateSettings,
} from "../state";
import type { ConflictPolicy } from "../types";

const customDirDraft = signal("");

const CONFLICT_OPTIONS: { value: ConflictPolicy; label: string; desc: string }[] = [
  { value: "ask", label: "每次询问（推荐）", desc: "遇到同名目录时弹窗选择覆盖或保留两者" },
  { value: "overwrite", label: "自动覆盖", desc: "直接替换已存在的同名主题目录" },
  { value: "keep_both", label: "自动保留两者", desc: "自动追加 (2) 后缀避免覆盖原主题" },
];

export function SettingsPage() {
  return (
    <Scroll
      style={{ flex: 1, backgroundColor: "#09090b" }}
      contentStyle={{ padding: 14, gap: 14 }}
    >
      {/* Storage Permission Card */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-4 gap-3">
        <View class="flex-row items-center justify-between">
          <Text class="text-sm font-bold text-zinc-100">Android 存储权限</Text>
          <View
            class={
              storageInfo().permission.granted
                ? "rounded-full bg-emerald-900/70 px-2.5 py-0.5"
                : "rounded-full bg-amber-900/70 px-2.5 py-0.5"
            }
          >
            <Text
              class={
                storageInfo().permission.granted
                  ? "text-xs font-semibold text-emerald-300"
                  : "text-xs font-semibold text-amber-300"
              }
            >
              {storageInfo().permission.granted ? "已授权" : "未授权"}
            </Text>
          </View>
        </View>
        <Text class="text-xs text-zinc-400">{storageInfo().permission.hint}</Text>
        <View class="flex-row gap-2">
          {!storageInfo().permission.granted ? (
            <View
              class="rounded-xl bg-emerald-600 px-4 py-2"
              onPress={() => {
                try {
                  openStorageSettings();
                } catch (err) {
                  showToast(`无法打开权限页: ${String(err)}`);
                }
              }}
            >
              <Text class="text-xs font-semibold text-white">前往系统设置授权</Text>
            </View>
          ) : null}
          <View
            class="rounded-xl bg-zinc-800 px-4 py-2"
            onPress={() => {
              refreshStorageInfo();
              showToast("已刷新存储与权限状态");
            }}
          >
            <Text class="text-xs font-medium text-zinc-200">刷新状态</Text>
          </View>
        </View>
      </View>

      {/* GammaOS Themes Target Directory */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-4 gap-3">
        <Text class="text-sm font-bold text-zinc-100">GammaOS 主题安装目录</Text>
        <Text class="text-xs text-zinc-400">
          GammaOS 3DS Menu 扫描存储根目录下的 Themes/&lt;名称&gt;/body_LZ.bin。请选择内置存储或外置 SD 卡：
        </Text>

        <View class="gap-2">
          {storageInfo().candidates.map((cand) => (
            <View
              class={
                settings().themesDir === cand.path
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/30 p-3 gap-1"
                  : "rounded-xl border border-zinc-800 bg-zinc-950 p-3 gap-1"
              }
              onPress={() => {
                void updateSettings({ themesDir: cand.path });
                showToast(`已切换安装目录到 ${cand.path}`);
              }}
            >
              <View class="flex-row items-center justify-between">
                <Text class="text-xs font-semibold text-zinc-100">{cand.label}</Text>
                <Text
                  class={
                    cand.writable
                      ? "text-xs text-emerald-400"
                      : "text-xs text-amber-400"
                  }
                >
                  {cand.writable ? "可写入" : "需授权"}
                </Text>
              </View>
              <Text class="text-xs text-zinc-400">{cand.path}</Text>
            </View>
          ))}
        </View>

        <View class="flex-row items-center gap-2 pt-1">
          <View class="flex-1 rounded-xl border border-zinc-700 bg-zinc-950 px-3 py-2">
            <Input
              value={customDirDraft()}
              placeholder={settings().themesDir}
              onChange={(e) => customDirDraft.set(e.value)}
              style={{ color: "#f4f4f5", fontSize: 13 }}
            />
          </View>
          <View
            class="rounded-xl bg-zinc-800 px-3.5 py-2"
            onPress={() => {
              const next = customDirDraft().trim();
              if (!next) {
                showToast("请输入自定义目录路径");
                return;
              }
              void updateSettings({ themesDir: next });
              customDirDraft.set("");
              showToast(`已设置自定义目录：${next}`);
            }}
          >
            <Text class="text-xs font-semibold text-zinc-200">应用</Text>
          </View>
        </View>
      </View>

      {/* Naming & Conflict Preferences */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-4 gap-3">
        <Text class="text-sm font-bold text-zinc-100">命名与覆盖策略</Text>

        <View
          class="flex-row items-center justify-between rounded-xl border border-zinc-800 bg-zinc-950 p-3 gap-3"
          onPress={() => {
            void updateSettings({ appendRegionTag: !settings().appendRegionTag });
          }}
        >
          <View class="flex-1 gap-0.5">
            <Text class="text-xs font-semibold text-zinc-100">
              目录名附带地区标签（[USA] / [EUR] / [JPN]）
            </Text>
            <Text class="text-xs text-zinc-400">
              保留中日文 Unicode 名称，自动区分多分区同名主题
            </Text>
          </View>
          <View
            class={
              settings().appendRegionTag
                ? "rounded-full bg-emerald-600 px-3 py-1"
                : "rounded-full bg-zinc-700 px-3 py-1"
            }
          >
            <Text class="text-xs font-semibold text-white">
              {settings().appendRegionTag ? "开启" : "关闭"}
            </Text>
          </View>
        </View>

        <View class="gap-2">
          <Text class="text-xs font-medium text-zinc-300">同名目录冲突处理</Text>
          {CONFLICT_OPTIONS.map((opt) => (
            <View
              class={
                settings().conflictPolicy === opt.value
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/30 p-3 gap-0.5"
                  : "rounded-xl border border-zinc-800 bg-zinc-950 p-3 gap-0.5"
              }
              onPress={() => {
                void updateSettings({ conflictPolicy: opt.value });
              }}
            >
              <Text class="text-xs font-semibold text-zinc-100">{opt.label}</Text>
              <Text class="text-xs text-zinc-400">{opt.desc}</Text>
            </View>
          ))}
        </View>
      </View>

      {/* About */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-4 gap-1">
        <Text class="text-sm font-bold text-zinc-100">关于 Gamma Theme Hub</Text>
        <Text class="text-xs text-zinc-400">
          基于 Native Shell (TSX + Rust) 构建的 GammaOS 3DS 主题下载器。支持 hShop 主题浏览与纯 Rust 三级 CIA/NCCH/RomFS/ZIP 解包。
        </Text>
      </View>
    </Scroll>
  );
}
