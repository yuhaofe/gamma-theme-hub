# Gamma Theme Hub — 开发进展、实战经验与避坑指南

> 维护日期：2026-12-25  
> 当前开发分支：`feat/compose-dual-screen`（`v0.3.0-beta.1`，正式发版前不合并入 `main`）  
> 仓库地址：https://github.com/yuhaofe/gamma-theme-hub

---

## 一、项目开发进展总览

| 阶段 | 内容 | 状态 | 说明 |
| --- | --- | --- | --- |
| 阶段 0：方案调研与规划 | GammaOS Wiki 规范、hShop/`3hs` 源码分析、Project_CTR CIA 结构、双屏技术方案对比 | 已完成 | 规划与调研备忘已同步归档至 Google Drive `01_Planning/` 与 `02_References/` |
| 阶段 1：纯 Rust 解包引擎 | `crates/ctr-unpacker`：CIA → NCCH0 → IVFC/RomFS → Forwarder/ZIP → SMDH | 已完成 | 3 项核心单元测试通过（覆盖 3 级 Forwarder CIA、FixedCryptoKey、加密/Zip-Slip 拦截） |
| 阶段 2：主题源与存储层 | `crates/theme-sources` & `crates/gamma-storage`：hShop 公开列表/搜索解析、流式下载、Unicode 命名、原子安装与冲突询问 | 已完成 | 6 项核心单元测试通过，完全与 UI 框架解耦 |
| 阶段 3：Native Shell 原型 (`v0.1.0`–`v0.2.0`) | 验证了 TSX + Rust 混合架构、DualStack 分屏及副屏 `Presentation` | 已完成（保留在 `main`） | 实测发现双物理屏要实现双向完整触摸 + 低内存占用 + 手柄导航，原生 Compose 更优 |
| 阶段 4：迁移至 Kotlin + Compose + 纯 Rust JNI (`v0.3.0-beta.1`) | 新增 `crates/gamma-android-jni`（4.7 MB `libgamma_theme_hub.so`）+ `android-app/` 双 `Activity` 共享 `StateFlow` 双向触控 + 手柄快捷键 | 进行中（`feat/compose-dual-screen`） | 10 项 Rust 单测通过，支持双物理屏双向触控与零重启上下屏交换 |
| 阶段 5：真机实测与正式合入 `main` | GammaOS 双屏真机验证、Theme Plaza 二期接入、正式 Keystore 签名发版 | 待进行 | 在特性分支实测通过后再合并至 `main` |

---

## 二、3DS 主题格式与 hShop 接入经验

### 1. hShop 接口边界与合规下载方案
- **坑点**：`3hs` 源码包（`3hs.tar.gz`）中的 `httpclient.cc` 虽然调用了 `nbapi` 二进制接口，但实际发送了 `X-Auth-User` / `X-Auth-Password` 请求头，凭据源文件 `hsapi_auth.c` 并未随开源包发布；无认证直接访问 `/api/title/...` 会返回 `HTTP 403 Unauthorized`。同时 hShop 网页端下载按钮启用了 Cloudflare Turnstile 人机验证。
- **经验与做法**：
  - **公开直取**：分类列表（`/c/themes/s/{region}?count=25&offset=...&sb=...&sd=...`）、搜索页（`/search/results?q=...&qt=Text&i=themes.*`）、48×48 图标（`/api/title/{id}/icon`）与上下屏主题预览图（`/api/title/{id}/theme-preview`）均无需鉴权且稳定返回 `HTTP 200`，直接用 Rust 原生请求与解析。
  - **合规交互下载**：不尝试绕过任何验证；用户点击下载时弹出内嵌 `<WebView>` 打开官方 `/t/{id}` 页面，由用户自行完成 Turnstile 验证后，通过 `injectedJavaScript` 监听 `#landing-box` 中出现的 `https://*.erista.me/content/...` 直链并经 `window.nsh.postMessage` 回传给 Rust（同时挂接 `<WebView onDownload>` 作为双重兜底），交由 Rust 流式下载并解包。
  - **安全校验**：Rust 侧通过 `validate_hshop_download_url` 严格校验协议为 `https` 且域名属于 `*.erista.me`，防止 WebView 消息被恶意链接利用。

### 2. hShop 主题 CIA 实为 File Forwarder（三级解包链路）
- **调研结论**：参考 `3hs/source/file_fwd.cc` 与 `Project_CTR`，hShop Themes 分类的 `.cia` 并非直接将 `body_LZ.bin` 放在 RomFS，而是 Anemone3DS 兼容的 **File Forwarder CIA**，因此需要三级解包：
  1. **CIA → NCCH0**：按 64 字节对齐跳过 Header (`0x2020`)、Cert、Ticket、TMD，读取 TMD Content Chunk Record #0（注意 TMD 字段为大端序 Big-Endian，而 CIA Header / NCCH / RomFS 为小端序 Little-Endian）。
  2. **NCCH0 → IVFC / RomFS**：校验 `NCCH` 魔数，区分 `flags[7]` 的 `NoCrypto (0x04)` 与非系统 `FixedCryptoKey (0x01)`（全零 128-bit 密钥，不内置任何任天堂零售密钥），定位并遍历 IVFC Level 3 的 UTF-16LE 文件树。
  3. **Forwarder `/config.ini` → 内嵌 `.zip` → GammaOS 文件**：解析 `config.ini` 中的 `location=` 与 `destination=`，流式解压内嵌 `.zip`，做 Zip-Slip 路径穿越防护与 32 MiB 单文件上限检查，归一化输出 `body_LZ.bin`、`bgm.bcstm`、`info.smdh`、`preview.png`。
- **兼容扩展**：解包器同时自动探测“直接 RomFS 含 `body_LZ.bin`”以及“本地直接导入 `.zip`”，避免格式细微差异导致解包失败。

### 3. GammaOS 目录、Unicode 命名与无损冲突询问
- **GammaOS 规范**：扫描内置存储 `/storage/emulated/0/Themes/<name>/body_LZ.bin` 与外置 SD 卡 `/storage/<UUID>/Themes/<name>/body_LZ.bin`，并支持同级 `bgm.bcstm` 与 `info.smdh`。
- **命名细节**：优先读取 `info.smdh` 内 UTF-16LE 本地化标题（按简中 → 繁中 → 英文 → 日文回退），保留中日文 Unicode 字符，仅替换/清理 FAT32/exFAT 非法字符（如 `:` 替换为 ` - `，剔除 `/\*?"<>|` 与末尾 `.`），并默认附带 `[USA]` / `[EUR]` / `[JPN]` 标签避免多区同名冲突。
- **体验优化（`.staging_*` 暂存机制）**：解包先写入 `Themes/.staging_<timestamp>/`。如果目标目录已存在且策略为「询问」，直接保留暂存目录并弹窗让用户选择「覆盖 / 保留两者 / 取消」，用户确认后毫秒级原子 `rename` 完成，无需重新下载或二次解包。

---

## 三、Native Shell (`nsh` v0.11.0) TSX + Rust 混合开发实战坑点

### 1. Cargo Workspace 隔离
- **坑点**：`nsh init --template mixed` 会在 `ext/<crate>/Cargo.toml` 中写入独立的 `[workspace]`，若根 `Cargo.toml` 将 `ext/` 纳入同一 workspace，会导致 `nsh check` 与 `cargo test` 冲突。
- **解法**：根 `Cargo.toml` 仅管理纯 Rust 核心库（`crates/*`）并显式设置 `exclude = ["ext/gamma-theme-hub-native"]`；`ext/gamma-theme-hub-native` 保留独立 `[workspace]` 并通过相对路径引用 `../../crates/*`。这样既能秒级运行 `cargo test --workspace`，又不干扰 `nsh` 的独立构建缓存。

### 2. `nsh_core::blocking` 返回值与异步运行时隔离
- **坑点 1**：`nsh_core::prelude::blocking(...)` 返回的是 `Result<T, JoinError>`，当闭包本身返回 `Result<String, String>` 时会嵌套为两层 `Result`，直接返回会报 `E0308`。
- **坑点 2**：`reqwest` 依赖 `tokio` reactor，直接放到 `nsh_core` 的默认 executor 上存在运行时不兼容风险。
- **解法**：在 `ext/gamma-theme-hub-native` 内封装统一辅助函数 `run_blocking` 展平 `JoinError`，并通过 `OnceLock<tokio::runtime::Runtime>` 维护专用后台 Tokio 运行时执行网络与磁盘 I/O，彻底避免阻塞 UI 线程。

### 3. Android 端 `reqwest` TLS 根证书
- **坑点**：Linux 上 `reqwest` 常用的系统 CA 探测在 Android 交叉编译后容易因缺少系统证书绑定失败。
- **解法**：在 `Cargo.toml` 中显式指定 `reqwest = { default-features = false, features = ["rustls-tls-webpki-roots", "stream", "gzip"] }`，将 Mozilla WebPKI 根证书直接编入二进制，零平台配置即可在 Android 端稳定访问 HTTPS。

### 4. Native Shell TSX 语法与 React 的关键差异（实测踩坑）
- **无 `<If>` 组件**：`"nsh"` 不导出 `If`，条件渲染直接写标准 JSX 三元表达式 `{cond() ? <A /> : null}`，由 NSH JSX 编译器自动转换为细粒度响应式节点。
- **`<List>` 行渲染参数是 Signal 访问器**：`<List each={items()}>{(item) => ...}</List>` 中 `item` 的类型是 `() => T` 而非 `T`，必须通过 `item().title` 读取，以便 Native Shell 原生回收复用行视图。
- **`<Text>` 行数截断写法**：`TextProps` 没有 `numberOfLines` prop，应使用 Tailwind 的 `line-clamp-1` / `line-clamp-2` 类名。
- **`<WebView>` 下载双保险**：NSH v0.11.0 的 `<WebView>` 原生提供 `onDownload` 事件，文件会自动落盘并回报 `dl.path`，配合 `injectedJavaScript` + `onMessage` 形成双通道兜底。

### 5. Android 存储权限桥接
- Android 11+（API 30+）直接向 `/storage/emulated/0/Themes` 或外置 SD 卡写文件需 `MANAGE_EXTERNAL_STORAGE`。
- 在 `nsh.json` 的 `android.permissions` 中声明权限后，Rust 侧直接复用 Native Shell 已初始化的 `ndk_context::android_context()` + `jni` 调用 `Environment.isExternalStorageManager()` 与 `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`（带 `FLAG_ACTIVITY_NEW_TASK`），无需额外编写 Java/Kotlin 胶水库即可在纯 Rust 内完成检测与跳转。

### 6. GammaOS 桌面看不到 App 图标入口（真机实测踩坑）
- **现象**：安装 `v0.1.0` APK 后通过 MiXplorer 可以正常启动，但在 GammaOS Nano 的 `Games > Applications` 列表中看不到图标。
- **原因**：
  1. `v0.1.0` 使用了 `com.gammaos.themehub` 包名，撞上了 GammaOS Nano 的系统应用默认排除规则（`com.gammaos.*` 被视作内部系统组件隐藏，除非手动开启 **Show All Apps**）；
  2. `v0.1.0` 未在 `nsh.json` 中配置 `"icon"`，导致生成的 `AndroidManifest.xml` 缺少 `android:icon` 属性。
- **解法**：`v0.2.0` 将包名正式定为 `com.yuhaofe.gammathemehub` 并添加 `assets/icon.svg` 图标；此外在 GammaOS 中侧载安装新 APK 后，如未即时刷新，可在 `Applications` 按 **X / Start › Refresh Applications List** 立即重新扫描。

### 7. GammaOS 双屏掌机双架构适配（DualStack + 双物理屏 `Presentation`）
- **调研结论**：GammaOS 在不同双屏掌机上存在两种截然不同的双屏呈现机制：
  1. **DualStack 纵向单逻辑屏**（如 Anbernic RG DS `640×960` / RG DS Plus `1024×1536`）：GammaOS 将物理上下屏合并为一个纵向长窗口（高宽比约 `1.05~1.78`），上半区为上屏，下半区为下触控屏。
  2. **独立双 Android `Display`**（如 Retroid Pocket Duo / Duo Lite `1920×1080 + 1280×960`、AYN Thor、或未启用 DualStack 的 RG DS）：`DisplayManager.getDisplays()` 暴露 2 块独立屏幕。
- **工程解法**：
  - **零依赖 Java 辅助库 (`android/java/.../DualScreenHelper.java` → `android/libs/dual-screen.jar`)**：通过 `nsh.json` 的 `android.libraries` 与早期 `ContentProvider` (`DualScreenInitProvider`) 在 `AppActivity` 启动前注册 `ActivityLifecycleCallbacks`；Rust 侧经由 `app_ctx.getClassLoader().loadClass(...)`（避开 Rust 线程直接 `FindClass` 找不到应用类的 JNI 坑）安全调用。
  - **DualStack 模式**：TSX 自动识别或手动切换为 50%/50% 上下分屏（支持 `0 / 8 / 16 / 24 px` 中缝留白），默认**上屏为 3DS 大图预览展示屏、下屏为触控列表与操作屏**；在浏览/已安装列表点选主题即实时同步预览，点击「下载」直接在下屏弹出内嵌 WebView 验证，上屏保持主题预览与操作提示不遮挡；点击 **⇄ 交换上下屏** 毫秒级互换上下屏分工。
  - **双物理屏模式**：主屏承载交互操作界面，副屏自动拉起 `ThemePreviewPresentation`（带 `FLAG_NOT_FOCUSABLE` 防止抢占手柄/按键焦点），由 Rust 异步下载并缓存预览图到本地后传给副屏无 OOM 渲染；点击 **⇄ 交换上下屏** 通过 `ActivityOptions.setLaunchDisplayId(otherDisplayId)` 将主 Activity 与副屏 Presentation 互换屏幕。

### 8. 架构升级：从 NSH 迁移至 Kotlin + Jetpack Compose 双 Activity + 纯 Rust JNI (`feat/compose-dual-screen`)
- **迁移背景**：
  - 在双物理屏（Retroid Pocket Duo / Duo Lite、AYN Thor、RG DS 等）上，`Presentation` 对 WebView/软键盘/焦点交互支持有限；若在 NSH 中开两个 `NshView`，则会常驻双 QuickJS VM 与双渲染引擎，对 1~3GB RAM 掌机内存压力大，且跨屏状态需要跨 VM 同步。
  - 得益于前期已将核心解包、hShop 解析和 GammaOS 存储完全隔离为纯 Rust Workspace，仅新增薄 JNI 桥 `crates/gamma-android-jni`（生成 4.7 MB、16KB 页对齐的 `libgamma_theme_hub.so`）即可 100% 复用所有核心逻辑。
- **核心收益**：
  1. **双物理屏双向完整触摸**：`MainActivity` 与 `SecondaryActivity` 同进程共享单一 `ThemeHubStore`（`StateFlow`），两块屏幕都是完整 Compose Activity，均可直接触摸、切主题、点下载、唤键盘、跑 WebView。
  2. **零重启上下屏交换**：翻转 `swapScreens` 布尔状态即可在单帧 Compose 重组中互换主/副屏内容，无需重启或迁移 Activity。
  3. **原生手柄快捷键**：内置 `D-Pad` 上下切预览、`A` 下载、`X` 交换上下屏、`L1/R1` 切区、`B` 返回。
  4. **分支规范与构建提速**：开发期统一在 `feat/*` 分支迭代与 CI 出包，真机验证通过后再合入 `main`；移除 NSH/QuickJS 后，CI 构建耗时从 ~11 分钟降至 ~2–3 分钟，APK 体积大幅缩减。

---

## 四、构建与 GitHub Actions CI 排坑记录

1. **`nsh test` 首次编译耗时很长是正常现象**
   - 带 Rust `nshm` 扩展的项目首次运行 `nsh test` 时，Native Shell 会从源码全量编译整个无界面运行宿主（含 `nsh-engine`、`nsh-base`、`quickjs-jit`、`resvg`、`naga` 等 400+ 个 crate），首次耗时可能达 5~10 分钟；缓存建立后再次运行仅需数秒。
   - **注意**：若中途强杀 `nsh test` 进程，Cargo 可能短暂持有 build directory 文件锁（`Blocking waiting for file lock on build directory`），确认后台 `cargo`/`nsh` 进程退出后再重跑即可。
2. **GitHub Actions 弃用 `android-actions/setup-android@v3`**
   - **坑点**：该 action 内部会执行 `sdkmanager tools`，而 Google 已下线旧版 `tools` 包，导致 CI 直接报错退出。
   - **解法**：`ubuntu-24.04` 镜像已自带 Android SDK（`/usr/local/lib/android/sdk`）与 `cmdline-tools`，直接用 `$ANDROID_HOME/cmdline-tools/*/bin/sdkmanager` 安装 `platforms;android-36`、`build-tools;35.0.1` 与 NDK，并将 `ANDROID_HOME` / `ANDROID_SDK_ROOT` / `ANDROID_NDK_HOME` 写入 `$GITHUB_ENV`。
3. **混合模式 Android 打包必须安装 `clang` 与 `libclang-dev`**
   - **坑点**：参考 `longbridge/nsh` 官方 `android.yml` 确认，混合模式会链接 `quickjs-jit-sys`，其 `bindgen` 步骤依赖主机 `libclang`。
   - **解法**：在 CI 中先执行 `sudo apt-get install -y clang libclang-dev`，再执行 `nsh package --target android --abi arm64-v8a`，并配合 `Swatinem/rust-cache@v2` 缓存大幅缩短后续构建耗时。

---

## 五、后续演进建议（二期）

1. **掌机实机验收清单**：
   - 在 GammaOS 掌机安装 `04_Releases/` 中的 APK，验证「前往系统设置授权」跳转与外置 SD 卡路径检测；
   - 实测美/欧/日区主题列表、上下屏预览图、WebView 验证后自动接管下载与三级解包；
   - 确认 GammaOS `Settings › Theme Settings › 3DS Theme` 正确识别目录、中文/日文名与 BGM。
2. **功能扩展方向**：
   - 接入 **Theme Plaza** 开放 JSON API（免验证码，直接下载社区 `.zip` 主题）；
   - 增加手柄 D-Pad / ABXY 快捷键焦点导航适配；
   - 配置正式 Release Keystore 签名与 GitHub Releases 自动发版。
