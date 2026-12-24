import { Image, List, Text, View } from "nsh";
import { Input } from "nsh/base";
import {
  browseError,
  browseHasMore,
  browseItems,
  browseLoading,
  installedThemes,
  loadBrowsePage,
  openThemeDetail,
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
  { value: "downloads", label: "热门下载" },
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

export function BrowsePage() {
  const triggerSearch = () => {
    submittedQuery.set(searchQuery().trim());
    void loadBrowsePage(true);
  };

  return (
    <View class="flex-1 bg-zinc-950">
      {/* Search bar */}
      <View class="px-3 pt-3 pb-2 gap-2">
        <View class="flex-row items-center gap-2">
          <View class="flex-1 rounded-xl border border-zinc-800 bg-zinc-900 px-3 py-2">
            <Input
              value={searchQuery()}
              placeholder="搜索 hShop 3DS 主题（支持英文/日文关键词）…"
              returnKeyType="search"
              onChange={(e) => searchQuery.set(e.value)}
              onSubmit={() => triggerSearch()}
              style={{ color: "#f4f4f5", fontSize: 14 }}
            />
          </View>
          <View
            class="rounded-xl bg-emerald-600 px-4 py-2.5"
            onPress={() => triggerSearch()}
          >
            <Text class="text-sm font-semibold text-white">搜索</Text>
          </View>
          {submittedQuery().length > 0 ? (
            <View
              class="rounded-xl bg-zinc-800 px-3 py-2.5"
              onPress={() => {
                searchQuery.set("");
                submittedQuery.set("");
                void loadBrowsePage(true);
              }}
            >
              <Text class="text-sm text-zinc-300">重置</Text>
            </View>
          ) : null}
        </View>

        {/* Region pills */}
        <View class="flex-row items-center justify-between gap-2">
          <View class="flex-row items-center gap-1.5">
            {REGIONS.map((r) => (
              <View
                class={
                  region() === r.slug
                    ? "rounded-full bg-emerald-600 px-3 py-1.5"
                    : "rounded-full bg-zinc-900 border border-zinc-800 px-3 py-1.5"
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

          {/* Sort chips (only active when not searching) */}
          {submittedQuery().length === 0 ? (
            <View class="flex-row items-center gap-1">
              {SORTS.map((s) => (
                <View
                  class={
                    sortBy() === s.value
                      ? "rounded-lg bg-zinc-800 px-2 py-1"
                      : "rounded-lg px-2 py-1"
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
        <View class="mx-3 mb-2 rounded-xl border border-red-900 bg-red-950/60 p-3 flex-row items-center justify-between gap-2">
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
        contentStyle={{ paddingLeft: 12, paddingRight: 12, paddingBottom: 20, gap: 8 }}
        empty={
          <View class="items-center justify-center py-16 gap-2">
            <Text class="text-sm text-zinc-400">
              {browseLoading() ? "正在从 hShop 加载主题列表…" : "暂无匹配的 3DS 主题"}
            </Text>
          </View>
        }
        footer={
          <View class="py-3 items-center">
            {browseHasMore() ? (
              <View
                class="rounded-xl border border-zinc-700 bg-zinc-900 px-5 py-2.5"
                onPress={() => {
                  void loadBrowsePage(false);
                }}
              >
                <Text class="text-sm font-medium text-emerald-400">
                  {browseLoading() ? "正在加载更多…" : "加载下一页"}
                </Text>
              </View>
            ) : null}
          </View>
        }
      >
        {(item) => (
          <View
            class="flex-row items-center rounded-xl border border-zinc-800 bg-zinc-900 p-3 gap-3"
            onPress={() => {
              void openThemeDetail(item());
            }}
          >
            <Image
              src={item().iconUrl}
              style={{
                width: 48,
                height: 48,
                borderRadius: 10,
                backgroundColor: "#27272a",
              }}
            />
            <View class="flex-1 gap-1">
              <Text class="text-sm font-semibold text-zinc-100 line-clamp-1">
                {item().title}
              </Text>
              <View class="flex-row items-center gap-2">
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
            <Text class="text-zinc-500 text-base">›</Text>
          </View>
        )}
      </List>
    </View>
  );
}
