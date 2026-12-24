import { expect, open, test } from "nsh/test";

test("renders Gamma Theme Hub tabs, dual-screen mode, and top/bottom swap", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("Gamma Theme Hub");
  expect(app.texts()).toContain("hShop 主题");
  expect(app.texts()).toContain("已安装");
  expect(app.texts()).toContain("设置");

  // Switch to Settings and verify dual-screen controls
  await app.press("设置");
  expect(app.texts()).toContain("GammaOS 双屏与上下屏交换");
  expect(app.texts()).toContain("GammaOS 主题安装目录");
  expect(app.texts()).toContain("命名与覆盖策略");
  expect(app.texts()).toContain("每次询问（推荐）");

  // Enable DualStack top/bottom dual-screen mode and verify both panes render
  await app.press("强制上下双屏（DualStack）");
  expect(app.texts()).toContain("上屏 · 预览展示");
  expect(app.texts()).toContain("下屏 · 触控操作");

  // Swap top and bottom screens
  await app.press("⇄ 交换上下屏 >> nth=0");
  expect(app.texts()).toContain("下屏 · 预览展示");
  expect(app.texts()).toContain("上屏 · 触控操作");

  // Switch to Installed tab in dual-screen mode
  await app.press("已安装");
  expect(app.texts()).toContain("导入本地 CIA/ZIP");
  expect(app.texts()).toContain("本地已安装主题预览");
});
