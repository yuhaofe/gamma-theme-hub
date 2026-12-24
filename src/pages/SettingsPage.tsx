import { Scroll, signal, Text, View, windowSize } from "nsh";
import { Input } from "nsh/base";
import { openStorageSettings } from "../bridge";
import {
  displayInfo,
  refreshDisplayInfo,
  refreshStorageInfo,
  resolveDisplayMode,
  settings,
  showToast,
  storageInfo,
  toggleSwapScreens,
  updateSettings,
} from "../state";
import type { ConflictPolicy, LayoutModePreference } from "../types";

const customDirDraft = signal("");

const LAYOUT_OPTIONS: { value: LayoutModePreference; label: string; desc: string }[] = [
  {
    value: "auto",
    label: "自动适配（推荐）",
    desc: "双物理屏自动启用副屏预览；RG DS DualStack 纵向长屏自动上下分屏",
  },
  {
    value: "dual",
    label: "强制上下双屏（DualStack）",
    desc: "将当前窗口上下 50/50 分割为「预览展示屏」与「触控操作屏」",
  },
  {
    value: "single",
    label: "单屏模式",
    desc: "传统单屏浏览 → 详情页切换布局，关闭副屏预览",
  },
];

const GAP_OPTIONS = [0, 8, 16, 24];

const CONFLICT_OPTIONS: { value: ConflictPolicy; label: string; desc: string }[] = [
  { value: "ask", label: "每次询问（推荐）", desc: "遇到同名目录时弹窗选择覆盖或保留两者" },
  { value: "overwrite", label: "自动覆盖", desc: "直接替换已存在的同名主题目录" },
  { value: "keep_both", label: "自动保留两者", desc: "自动追加 (2) 后缀避免覆盖原主题" },
];

export function SettingsPage(props: { dualScreen?: boolean }) {
  const modeBadgeText = () => {
    const m = resolveDisplayMode();
    if (m === "dual_hardware") return "双物理屏联动";
    if (m === "dual_stack") return "DualStack 上下双屏";
    return "单屏模式";
  };

  return (
    <Scroll
      style={{ flex: 1, backgroundColor: "#09090b" }}
      contentStyle={{ padding: props.dualScreen ? 10 : 14, gap: props.dualScreen ? 10 : 14 }}
    >
      {/* GammaOS Dual-Screen & Swap Card */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-3">
        <View class="flex-row items-center justify-between gap-2">
          <Text class="text-sm font-bold text-zinc-100">GammaOS 双屏与上下屏交换</Text>
          <View class="rounded-full bg-emerald-950 border border-emerald-800 px-2.5 py-0.5">
            <Text class="text-xs font-semibold text-emerald-300">{modeBadgeText()}</Text>
          </View>
        </View>

        <View class="rounded-xl bg-zinc-950 border border-zinc-800 p-2.5 gap-1">
          <Text class="text-xs text-zinc-300">
            检测到 {displayInfo().displayCount} 块屏幕 · 窗口 {Math.round(windowSize().width)}×
            {Math.round(windowSize().height)}
            {displayInfo().hasSecondaryDisplay
              ? ` · 副屏 ${displayInfo().secondaryWidth}×${displayInfo().secondaryHeight}`
              : ""}
          </Text>
          <Text class="text-xs text-zinc-500">
            当前布局：
            {settings().swapScreens
              ? "上屏操作 · 下屏预览（已交换）"
              : "上屏预览 · 下屏操作（3DS 默认）"}
          </Text>
        </View>

        {/* Swap & refresh buttons */}
        <View class="flex-row items-center gap-2">
          <View
            class="flex-1 items-center rounded-xl bg-emerald-600 px-3 py-2.5"
            onPress={() => {
              void toggleSwapScreens();
            }}
          >
            <Text class="text-xs font-bold text-white">⇄ 交换上下屏</Text>
          </View>
          <View
            class="rounded-xl bg-zinc-800 px-3 py-2.5"
            onPress={() => {
              refreshDisplayInfo();
              showToast("已重新检测屏幕拓扑");
            }}
          >
            <Text class="text-xs font-medium text-zinc-200">刷新屏幕</Text>
          </View>
        </View>

        {/* Layout mode options */}
        <View class="gap-1.5">
          <Text class="text-xs font-medium text-zinc-300">显示模式</Text>
          {LAYOUT_OPTIONS.map((opt) => (
            <View
              class={
                settings().layoutMode === opt.value
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/30 p-2.5 gap-0.5"
                  : "rounded-xl border border-zinc-800 bg-zinc-950 p-2.5 gap-0.5"
              }
              onPress={() => {
                void updateSettings({ layoutMode: opt.value });
                showToast(`已切换显示模式：${opt.label}`);
              }}
            >
              <Text class="text-xs font-semibold text-zinc-100">{opt.label}</Text>
              <Text class="text-xs text-zinc-400">{opt.desc}</Text>
            </View>
          ))}
        </View>

        {/* Hinge gap selector for DualStack split */}
        <View class="flex-row items-center justify-between gap-2 pt-0.5">
          <Text class="text-xs text-zinc-400">DualStack 中缝留白</Text>
          <View class="flex-row items-center gap-1.5">
            {GAP_OPTIONS.map((gap) => (
              <View
                class={
                  settings().screenGapPx === gap
                    ? "rounded-lg bg-emerald-600 px-2.5 py-1"
                    : "rounded-lg bg-zinc-800 px-2.5 py-1"
                }
                onPress={() => {
                  void updateSettings({ screenGapPx: gap });
                }}
              >
                <Text
                  class={
                    settings().screenGapPx === gap
                      ? "text-xs font-semibold text-white"
                      : "text-xs text-zinc-300"
                  }
                >
                  {gap}px
                </Text>
              </View>
            ))}
          </View>
        </View>

        <Text class="text-xs text-zinc-500">
          提示：在 RG DS / RG DS Plus 的 GammaOS 菜单中开启本应用的 DualStack 或 Run on Primary Screen，即可横跨上下两块屏幕原生运行。
        </Text>
      </View>

      {/* Storage Permission Card */}
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-2.5">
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
              class="rounded-xl bg-emerald-600 px-3.5 py-2"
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
            class="rounded-xl bg-zinc-800 px-3.5 py-2"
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
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-2.5">
        <Text class="text-sm font-bold text-zinc-100">GammaOS 主题安装目录</Text>
        <Text class="text-xs text-zinc-400">
          GammaOS 3DS Menu 扫描存储根目录下的 Themes/&lt;名称&gt;/body_LZ.bin。请选择内置存储或外置 SD 卡：
        </Text>

        <View class="gap-2">
          {storageInfo().candidates.map((cand) => (
            <View
              class={
                settings().themesDir === cand.path
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/30 p-2.5 gap-0.5"
                  : "rounded-xl border border-zinc-800 bg-zinc-950 p-2.5 gap-0.5"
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
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-2.5">
        <Text class="text-sm font-bold text-zinc-100">命名与覆盖策略</Text>

        <View
          class="flex-row items-center justify-between rounded-xl border border-zinc-800 bg-zinc-950 p-2.5 gap-3"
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

        <View class="gap-1.5">
          <Text class="text-xs font-medium text-zinc-300">同名目录冲突处理</Text>
          {CONFLICT_OPTIONS.map((opt) => (
            <View
              class={
                settings().conflictPolicy === opt.value
                  ? "rounded-xl border border-emerald-500 bg-emerald-950/30 p-2.5 gap-0.5"
                  : "rounded-xl border border-zinc-800 bg-zinc-950 p-2.5 gap-0.5"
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
      <View class="rounded-2xl border border-zinc-800 bg-zinc-900 p-3.5 gap-1">
        <Text class="text-sm font-bold text-zinc-100">关于 Gamma Theme Hub v0.2.0</Text>
        <Text class="text-xs text-zinc-400">
          包名：com.yuhaofe.gammathemehub · 基于 Native Shell (TSX + Rust) 构建，适配 GammaOS 双屏上下展示与交换，支持 hShop 主题浏览与纯 Rust 三级 CIA/NCCH/RomFS/ZIP 解包。
        </Text>
      </View>
    </Scroll>
  );
}
