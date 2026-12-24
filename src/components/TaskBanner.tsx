import { Text, View } from "nsh";
import { cancelActiveTask, formatBytes } from "../bridge";
import { taskProgress } from "../state";

export function TaskBanner() {
  return (
    <>
      {taskProgress().active || taskProgress().stage === "error"
        ? (() => {
            const p = taskProgress();
            const percent =
              p.stage === "downloading" && p.totalBytes && p.totalBytes > 0
                ? Math.min(100, Math.round((p.downloadedBytes / p.totalBytes) * 100))
                : p.stage === "unpacking"
                  ? 85
                  : p.stage === "installing"
                    ? 95
                    : 0;

            const detailText =
              p.stage === "downloading"
                ? p.totalBytes
                  ? `${formatBytes(p.downloadedBytes)} / ${formatBytes(p.totalBytes)} (${percent}%)`
                  : `${formatBytes(p.downloadedBytes)}`
                : p.message;

            return (
              <View class="mx-3 mb-2 rounded-xl border border-zinc-700 bg-zinc-900 p-3 gap-2">
                <View class="flex-row items-center justify-between gap-2">
                  <View class="flex-1 gap-0.5">
                    <Text class="text-sm font-semibold text-zinc-100 line-clamp-1">
                      {p.themeTitle || "正在处理主题"}
                    </Text>
                    <Text
                      class={
                        p.stage === "error"
                          ? "text-xs text-red-400 line-clamp-2"
                          : "text-xs text-emerald-400 line-clamp-2"
                      }
                    >
                      {detailText}
                    </Text>
                  </View>
                  {p.active && p.stage === "downloading" ? (
                    <View
                      class="rounded-lg bg-zinc-800 px-3 py-1.5"
                      onPress={() => cancelActiveTask()}
                    >
                      <Text class="text-xs font-medium text-zinc-200">取消</Text>
                    </View>
                  ) : null}
                  {p.stage === "error" ? (
                    <View
                      class="rounded-lg bg-zinc-800 px-3 py-1.5"
                      onPress={() =>
                        taskProgress.set({
                          active: false,
                          stage: "idle",
                          themeId: null,
                          themeTitle: "",
                          downloadedBytes: 0,
                          totalBytes: null,
                          message: "",
                        })
                      }
                    >
                      <Text class="text-xs font-medium text-zinc-200">关闭</Text>
                    </View>
                  ) : null}
                </View>
                {p.active ? (
                  <View class="h-1.5 w-full overflow-hidden rounded-full bg-zinc-800">
                    <View
                      class="h-full rounded-full bg-emerald-500"
                      style={{ width: `${Math.max(8, percent)}%` }}
                    />
                  </View>
                ) : null}
              </View>
            );
          })()
        : null}
    </>
  );
}
