import { expect, open, test } from "nsh/test";

test("renders Gamma Theme Hub tabs and switches to settings", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("Gamma Theme Hub");
  expect(app.texts()).toContain("hShop 主题");
  expect(app.texts()).toContain("已安装");
  expect(app.texts()).toContain("设置");

  await app.press("设置");
  expect(app.texts()).toContain("GammaOS 主题安装目录");
  expect(app.texts()).toContain("命名与覆盖策略");
  expect(app.texts()).toContain("每次询问（推荐）");

  await app.press("已安装");
  expect(app.texts()).toContain("导入本地 CIA/ZIP");
});
