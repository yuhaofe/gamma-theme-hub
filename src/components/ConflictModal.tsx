import { Text, View } from "nsh";
import { confirmConflictResolution, conflictPrompt } from "../state";

export function ConflictModal(props: { compact?: boolean }) {
  return (
    <>
      {conflictPrompt() !== null
        ? (() => {
            const prompt = conflictPrompt()!;
            return (
              <View
                class={
                  props.compact
                    ? "absolute inset-0 items-center justify-center p-3"
                    : "absolute inset-0 items-center justify-center p-5"
                }
                style={{ backgroundColor: "rgba(0, 0, 0, 0.78)" }}
              >
                <View class="w-full max-w-md rounded-2xl border border-zinc-700 bg-zinc-900 p-4 gap-3">
                  <View class="gap-1">
                    <Text class="text-sm font-bold text-zinc-100">
                      主题目录已存在
                    </Text>
                    <View class="rounded-lg bg-zinc-800 px-3 py-1.5">
                      <Text class="text-xs font-medium text-emerald-300 line-clamp-1">
                        Themes/{prompt.existingFolderName}
                      </Text>
                    </View>
                    <Text class="text-xs text-zinc-400">
                      新主题已完成解包并暂存，请选择覆盖或另存保留两者：
                    </Text>
                  </View>

                  <View class="gap-2">
                    <View
                      class="items-center rounded-xl bg-amber-600 py-2.5"
                      onPress={() => {
                        void confirmConflictResolution("overwrite");
                      }}
                    >
                      <Text class="text-xs font-semibold text-white">
                        覆盖原主题
                      </Text>
                    </View>

                    <View
                      class="items-center rounded-xl bg-emerald-600 py-2.5"
                      onPress={() => {
                        void confirmConflictResolution("keep_both");
                      }}
                    >
                      <Text class="text-xs font-semibold text-white line-clamp-1">
                        保留两者（{prompt.suggestedAltName}）
                      </Text>
                    </View>

                    <View
                      class="items-center rounded-xl bg-zinc-800 py-2"
                      onPress={() => {
                        void confirmConflictResolution("cancel");
                      }}
                    >
                      <Text class="text-xs font-medium text-zinc-300">取消</Text>
                    </View>
                  </View>
                </View>
              </View>
            );
          })()
        : null}
    </>
  );
}
