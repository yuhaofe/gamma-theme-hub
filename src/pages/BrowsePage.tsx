import { Image, List, Text, View } from "nsh";
import { Input } from "nsh/base";
import {
  browseError,
  browseHasMore,
  browseItems,
  browseLoading,
  focusBrowseTheme,
  focusedBrowseTheme,
  installedThemes,
  loadBrowsePage,
  openThemeDetail,
  openWebViewDownload,
  region,
  searchQuery,
  sortBy,
  submittedQuery,
} from "../state";
import type { RegionSlug, SortField, ThemeSummary } from "../types";

const REGIONS: { slug: RegionSlug; label: string }[] = [
  { slug: "north-america", label: "美版 USA" },
  { slug: "europe", label: "欧版 EUR" },
  { slug: "japan", label: "日版 JPN" },
];

const SORTS: { value: SortField; label: string }[] = [
  { value: "downloads", label: "热门" },
  { value: "added_date", label: "最新" },
  { value: "name", label: "名称" },
  { value: "size", label: "体积" },
];

function isLikelyInstalled(item: ThemeSummary): boolean {
  const target = item.title.toLowerCase();
  return installedThemes().some(
    (t) =>
      t.displayName.toLowerCase().includes(target) ||
      t.folderName.toLowerCase().includes(target),
  );
}

export function BrowsePage(props: { dualScreen?: boolean }) {
  const triggerSearch = () => {
    submittedQuery.set(searchQuery().trim());
    void loadBrowsePage(true);
  };

  return (
    <View class="flex-1 bg-zinc-950">
      {/* Search bar & filters */}
      <View class={props.dualScreen ? "px-2.5 pt-2 pb-1.5 gap-1.5" : "px-3 pt-3 pb-2 gap-2"}>
        <View class="flex-row items-center gap-1.5">
          <View
            class={
              props.dualScreen
                ? "flex-1 rounded-xl border border-zinc-800 bg-zinc-900 px-2.5 py-1.5"
                : "flex-1 rounded-xl border border-zinc-800 bg-zinc-900 px-3 py-2"
            }
          >
            <Input
              value={searchQuery()}
              placeholder="搜索 hShop 3DS 主题（英文/日文）…"
              returnKeyType="search"
              onChange={(e) => searchQuery.set(e.value)}
              onSubmit={() => triggerSearch()}
              style={{ color: "#f4f4f5", fontSize: props.dualScreen ? 13 : 14 }}
            />
          </View>
          <View
            class={
              props.dualScreen
                ? "rounded-xl bg-emerald-600 px-3 py-2"
                : "rounded-xl bg-emerald-600 px-4 py-2.5"
            }
            onPress={() => triggerSearch()}
          >
            <Text class="text-xs font-semibold text-white">搜索</Text>
          </View>
          {submittedQuery().length > 0 ? (
            <View
              class={
                props.dualScreen
                  ? "rounded-xl bg-zinc-800 px-2.5 py-2"
                  : "rounded-xl bg-zinc-800 px-3 py-2.5"
              }
              onPress={() => {
                searchQuery.set("");
                submittedQuery.set("");
                void loadBrowsePage(true);
              }}
            >
              <Text class="text-xs text-zinc-300">重置</Text>
            </View>
          ) : null}
        </View>

        {/* Region pills + sort chips */}
        <View class="flex-row items-center justify-between gap-1.5">
          <View class="flex-row items-center gap-1">
            {REGIONS.map((r) => (
              <View
                class={
                  region() === r.slug
                    ? "rounded-full bg-emerald-600 px-2.5 py-1"
                    : "rounded-full bg-zinc-900 border border-zinc-800 px-2.5 py-1"
                }
                onPress={() => {
                  if (region() !== r.slug) {
                    region.set(r.slug);
                    void loadBrowsePage(true);
                  }
                }}
              >
                <Text
                  class={
                    region() === r.slug
                      ? "text-xs font-semibold text-white"
                      : "text-xs text-zinc-300"
                  }
                >
                  {r.label}
                </Text>
              </View>
            ))}
          </View>

          {submittedQuery().length === 0 ? (
            <View class="flex-row items-center gap-0.5">
              {SORTS.map((s) => (
                <View
                  class={
                    sortBy() === s.value
                      ? "rounded-lg bg-zinc-800 px-2 py-1"
                      : "rounded-lg px-1.5 py-1"
                  }
                  onPress={() => {
                    if (sortBy() !== s.value) {
                      sortBy.set(s.value);
                      void loadBrowsePage(true);
                    }
                  }}
                >
                  <Text
                    class={
                      sortBy() === s.value
                        ? "text-xs font-medium text-emerald-400"
                        : "text-xs text-zinc-500"
                    }
                  >
                    {s.label}
                  </Text>
                </View>
              ))}
            </View>
          ) : null}
        </View>
      </View>

      {/* Error banner */}
      {browseError() !== null ? (
        <View class="mx-2.5 mb-1.5 rounded-xl border border-red-900 bg-red-950/60 p-2.5 flex-row items-center justify-between gap-2">
          <Text class="flex-1 text-xs text-red-300 line-clamp-2">
            加载失败：{browseError()}
          </Text>
          <View
            class="rounded-lg bg-red-800 px-3 py-1.5"
            onPress={() => {
              void loadBrowsePage(true);
            }}
          >
            <Text class="text-xs font-semibold text-white">重试</Text>
          </View>
        </View>
      ) : null}

      {/* Theme list */}
      <List
        each={browseItems()}
        keyExtractor={(item) => String(item.id)}
        style={{ flex: 1 }}
        contentStyle={{
          paddingLeft: props.dualScreen ? 10 : 12,
          paddingRight: props.dualScreen ? 10 : 12,
          paddingBottom: 16,
          gap: props.dualScreen ? 6 : 8,
        }}
        empty={
          <View class="items-center justify-center py-12 gap-2">
            <Text class="text-sm text-zinc-400">
              {browseLoading() ? "正在从 hShop 加载主题列表…" : "暂无匹配的 3DS 主题"}
            </Text>
          </View>
        }
        footer={
          <View class="py-2.5 items-center">
            {browseHasMore() ? (
              <View
                class="rounded-xl border border-zinc-700 bg-zinc-900 px-5 py-2"
                onPress={() => {
                  void loadBrowsePage(false);
                }}
              >
                <Text class="text-xs font-medium text-emerald-400">
                  {browseLoading() ? "正在加载更多…" : "加载下一页"}
                </Text>
              </View>
            ) : null}
          </View>
        }
      >
        {(item) => {
          const isFocused = () =>
            Boolean(props.dualScreen && focusedBrowseTheme()?.id === item().id);

          return (
            <View
              class={
                isFocused()
                  ? "flex-row items-center rounded-xl border border-emerald-500 bg-emerald-950/25 p-2.5 gap-2.5"
                  : props.dualScreen
                    ? "flex-row items-center rounded-xl border border-zinc-800 bg-zinc-900 p-2.5 gap-2.5"
                    : "flex-row items-center rounded-xl border border-zinc-800 bg-zinc-900 p-3 gap-3"
              }
              onPress={() => {
                const current = item();
                if (props.dualScreen) {
                  void focusBrowseTheme(current);
                } else {
                  void openThemeDetail(current);
                }
              }}
            >
              <Image
                src={item().iconUrl}
                style={{
                  width: props.dualScreen ? 42 : 48,
                  height: props.dualScreen ? 42 : 48,
                  borderRadius: 9,
                  backgroundColor: "#27272a",
                }}
              />
              <View class="flex-1 gap-0.5">
                <Text
                  class={
                    isFocused()
                      ? "text-sm font-bold text-emerald-200 line-clamp-1"
                      : "text-sm font-semibold text-zinc-100 line-clamp-1"
                  }
                >
                  {item().title}
                </Text>
                <View class="flex-row items-center gap-1.5">
                  <View class="rounded bg-zinc-800 px-1.5 py-0.5">
                    <Text class="text-xs font-medium text-emerald-400">
                      {item().regionTag}
                    </Text>
                  </View>
                  <Text class="text-xs text-zinc-400">{item().sizeDisplay || "CIA"}</Text>
                  <Text class="text-xs text-zinc-500">#{item().id}</Text>
                  {isLikelyInstalled(item()) ? (
                    <View class="rounded bg-emerald-900/70 px-1.5 py-0.5">
                      <Text class="text-xs font-medium text-emerald-300">已安装</Text>
                    </View>
                  ) : null}
                </View>
              </View>

              {props.dualScreen ? (
                <View
                  class={
                    isFocused()
                      ? "rounded-lg bg-emerald-600 px-3 py-1.5"
                      : "rounded-lg bg-zinc-800 px-2.5 py-1.5"
                  }
                  onPress={() => {
                    openWebViewDownload(item());
                  }}
                >
                  <Text
                    class={
                      isFocused()
                        ? "text-xs font-bold text-white"
                        : "text-xs font-medium text-zinc-200"
                    }
                  >
                    下载
                  </Text>
                </View>
              ) : (
                <Text class="text-zinc-500 text-base">›</Text>
              )}
            </View>
          );
        }}
      </List>
    </View>
  );
}
