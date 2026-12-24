# 发财猫视频 · Android IPTV 播放器

[English](README.en.md) | 中文

[![Build APK](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml/badge.svg)](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

一个轻量的 Android IPTV 播放器，支持 **M3U 订阅**与 **XMLTV 节目单（EPG）**，为电视盒子 / 平板 / 手机设计，遥控器与触屏都能用。release 包约 **2.8 MB**。

> ⚠️ **本仓库不含任何订阅源、频道列表或节目单地址。** 首次启动请在「设置」里填入**你自己的** M3U 地址。本项目只是播放器，不提供、不托管、不分发任何内容。

**下载**：[最新版本 APK](https://github.com/finebear-lang/iptv-player-android/releases/latest) · 需要 Android 6.0 及以上

## 功能

- **M3U 订阅**：支持标准 M3U / M3U8 播放列表，自动按 `group-title` 分组；兼容 GBK/GB18030 编码和 gzip 压缩，读取 `#EXTVLCOPT` 的 User-Agent / Referer
- **EPG 节目单**：解析 XMLTV，按 +0800/UTC 时区换算成本地时间，频道列表与节目单视图联动，可切换日期
- **广播电台**：识别 M3U 里的 `radio="true"`；广播频道使用专用播放页（声波/频谱可视化、台名与状态），自动判定 HLS 或连续音频流，断线或卡缓冲自动重连
- **搜索过滤**：按频道名 / 分组名实时筛选；搜索时跨分组，结果显示所属分组
- **播放器**：基于 Media3 (ExoPlayer)，支持 HLS；失败自动重试、可切线路；每个源按清单里的 UA / Referer 发请求
- **横竖屏自适应**：手机竖屏两列、平板/电视三列，播放器可全屏；广播页横竖屏切换会重新排版，退出全屏恢复进入前的方向
- **遥控器友好**：焦点高亮、方向键操作
- **坏源过滤**：自动跳过明显的无效条目，避免列表被垃圾源污染
- **本地缓存**：启动先显示缓存，后台用 ETag/Last-Modified 条件刷新，5 分钟内不重复拉取；刷新成功才原子覆盖缓存；缓存按订阅地址区分，下载与解析都在后台线程
- **多源频道**：同一 `tvg-id` 的多个地址合并成一个频道，播放页可「换源」，失败两次自动切换；每个源保留自己的请求头
- **节目信息条**：播放页底部显示当前节目与下一档节目（来自 EPG），每 30 秒刷新，跨午夜也能对上
- **AI 节目摘要**（可选）：长按节目，用 Grok API 把节目简介压成一句中文
- **隐私默认收紧**：关闭系统备份、Grok Key 用 Android Keystore 加密、密钥域名强制 TLS 并在请求前校验 endpoint、内部页面不对外导出（详见下文）
- **小体积**：1.35 起启用 R8 + 资源压缩，release 包约 2.8 MB

## 截图

| 频道列表 | 播放 |
|---|---|
| ![list](screenshots/app1.png) | ![player](screenshots/app3.png) |

## 系统要求

**Android 6.0（API 23）及以上。** 低于此版本装不上，安装时会直接提示「应用未安装」，没有任何其他解释。

卡在 6.0 的原因不是界面，是播放内核：Media3 / ExoPlayer 1.11 本身的最低要求就是 API 23。

**Android 4.x 的老电视不在支持范围内**，不只是装不上，就算强行移植也大概率播不动：

- 4.x 时代普遍没有 HEVC 硬解，H.265 频道会黑屏或只有声音
- 4.4 及以下默认不开 TLS 1.2，HTTPS 源握手直接失败
- 老芯片解 1080p HLS 容易掉帧

如果手头是 4.x 电视，换一台 Android 9 以上的盒子（几十到两百块，且带 HEVC 硬解）比改代码划算得多。

## AI 节目摘要（Grok API）

节目单里的简介经常是一长串宣传文案，或者干脆是空的。长按任意节目，App 会把标题和原简介发给 Grok，返回一句 40 字以内的中文概括，按节目缓存，同一个节目只调用一次。

连续长按多个节目时，请求会**排队串行执行**；同一个节目正在生成时再点一次，只会提示「正在生成中」，不会重复发请求、也不会重复计费。

<img src="screenshots/ai-summary.png" width="300" alt="长按节目触发 AI 摘要">

配置方式：

1. 在 [console.x.ai](https://console.x.ai) 生成 API Key（`xai-` 开头）
2. App 内「设置」→ 填入 `Grok API Key` → 保存
3. 节目单里长按节目

实现说明：走 xAI 的 **Responses API**（`https://api.x.ai/v1/responses`），模型 `grok-4.20-non-reasoning`（非推理型，摘要这类短任务没必要等思维链，输入 $1.25 / 输出 $2.50 每百万 token）。Key 用 Android Keystore 的 AES/GCM 密钥加密后保存在本机，请求前还会校验 endpoint 必须是 `https://api.x.ai/...`，只发往 `api.x.ai`，不经过任何中转。留空则该功能完全不启用，其余功能不受影响。

## 隐私与安全

| 项目 | 做法 | 为什么 |
|---|---|---|
| 系统备份 | `android:allowBackup="false"` | 否则 API Key、订阅地址、节目单缓存会随自动备份上传到 Google Drive，或经 `adb backup` 导出 |
| 传输 | 播放源放行 http，`api.x.ai` 通过 `network_security_config` 钉死为仅 TLS；`GrokClient` 请求前再校验 endpoint 必须是 `https://api.x.ai` | IPTV 源大量是 http，必须放行；Android 的网络安全配置只在域名匹配时生效，所以代码里再校验一次 host 和 scheme，避免以后改错 endpoint 时把密钥发到明文地址或其他域名 |
| 密钥 | 用 Android Keystore 的 AES/GCM 密钥加密后存本机，用户自带 | 不打包、不中转、不上传；旧版明文 `SharedPreferences` 里的 Key 读取时会自动迁移并删除明文 |
| 服务端留存 | 请求体带 `"store": false` | 不让摘要内容留在服务端 |
| 组件暴露 | 除入口外全部 `exported="false"` | 外部应用无法直接拉起节目单、播放页或设置页 |

## 构建

需要 **JDK 17** 与 **Android SDK**（compileSdk 36）。release 构建已启用 R8 混淆与资源压缩。

```bash
git clone https://github.com/finebear-lang/iptv-player-android.git
cd iptv-player-android

# 生成 local.properties，指向你的 SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleRelease
# 产物（未签名）：app/build/outputs/apk/release/FatCat-IPTV-<版本>.apk
```

- Java 17 / AGP 8.10.0 / Gradle 8.11.1（wrapper 已带）
- minSdk 23（Android 6.0），targetSdk 35，compileSdk 36

### 签名

仓库**不包含**签名文件，所以 `assembleRelease` 产出的是未签名包。发布前需要用自己的证书签名：

```bash
zipalign -p -f 4 app/build/outputs/apk/release/FatCat-IPTV-<版本>.apk aligned.apk
apksigner sign --ks 你的.jks --ks-key-alias <别名> \
  --out FatCat-IPTV-<版本>.apk aligned.apk
apksigner verify --print-certs FatCat-IPTV-<版本>.apk
```

> 1.35 起使用正式发布证书。**1.34 及更早的版本是 debug 证书签的**，与现在的签名不兼容，从旧版升级到 1.35 需要先卸载一次。

### CI

`.github/workflows/build.yml` 在每次 push / PR 时运行 `testDebugUnitTest` 单测，构建 debug 与 release 两个包，打印体积并按实际签名类型改名；纯文档提交会自动跳过。

## 使用

1. 打开 App → 自动进入「设置」
2. 填入 M3U 订阅地址（形如 `https://example.com/playlist.m3u`）
3. 可选：填入 EPG 地址（XMLTV 格式，如 `https://example.com/epg.xml`）
4. 保存，返回列表即可

地址只保存在本机 `SharedPreferences` 中，不会上传到任何地方。

## 项目结构

```
app/src/main/java/com/iptv/player/
├── MainActivity.java     频道列表 + 分组 + 跨分组搜索
├── PlayerActivity.java   播放器（Media3，视频/广播双模式）
├── EpgActivity.java      节目单
├── SettingsActivity.java 订阅地址设置
├── AboutActivity.java    关于页
├── M3uParser.java        M3U 解析 + 广播标记 + 坏源过滤
├── EpgParser.java        XMLTV 解析 + 时区换算
├── Loader.java           网络抓取 + 条件刷新 + 本地缓存
├── ContentCodec.java     gzip 解压 + 编码识别
├── Source.java           播放源与其请求头
├── RadioVisualizerView.java 广播播放页可视化
├── GrokClient.java       Grok API 调用（节目摘要）
├── Store.java            偏好设置存储
└── *Adapter.java         列表适配器
```

## 设计参考

按 Apple HIG 八原则做过一轮评审，结论与检查清单见 [docs/design.md](docs/design.md)。

## 技术栈

- Java 17 / AndroidX
- Media3 ExoPlayer 1.11.1（含 HLS、渐进音频）
- Gson 2.11（解析 Grok API 响应）
- AppCompat + Material + RecyclerView
- R8（release 混淆 + 资源压缩）
- minSdk 23（Android 6.0）/ targetSdk 35

## 许可证

[MIT](LICENSE)，可用、可改、可再分发，保留版权声明即可。

## 边界（说清楚，免得误会）

- 只播不供：不提供、不托管、不分发任何频道或节目单；源由使用者自己准备并自负合规责任。
- AI 摘要只是摘要：模型可能读错、也可能编。它只负责把已有的节目简介压缩，不负责告诉你节目"实际上会播什么"。
- 多源换源是尽力而为：播放器只使用清单里 `#EXTVLCOPT` 声明的 UA / Referer，不伪造、不绕过 IP 区域或其他访问限制。
- 播放依赖设备解码能力：H.265、4K、高码率源在低端盒子上仍可能卡顿。

## 已验证 / 未验证

**已验证**：31 个 JVM 单测通过（M3U 请求头/合并/坏源与引号属性、广播标记与台名清理、GBK/UTF-8 编码与大小上限、EPG 时区/当前节目定位/display-name 兜底匹配、缓存名不含订阅 URL、Grok endpoint 校验）；`assembleRelease`、R8 混淆与 APK 签名通过；清单核对（`allowBackup=false`、`api.x.ai` 强制 TLS、内部组件不导出）；CI 运行单测并构建 debug + release 通过。

**真机验证**（Xiaomi M332BF / Android 17，2026-12-20，纯净版 1.43）：竖屏正常启动、频道列表 884 个；主界面跨分组搜索 `CCTV` 返回 33 个频道并显示所属分组；节目单显示「正在播出 13:35-13:50 味解乡愁」（与北京时间一致），节目单内搜索 `CNR` 显示带分组的频道；节目单「辽宁广播 → 大连交通广播 → 文艺大连」进入广播页显示「正在播放 · 广播」与声波/频谱可视化；从主界面搜索进入 CNR-1 中国之声也正常起播。

**真机验证**（Xiaomi Pad 25079RPDCC / Android 17，2026-12-20，纯净版 1.52）：横屏主界面（左侧分组 + 三列频道）、节目单和广播页布局正常；广播页竖屏转横屏后台名/状态重新摆到中部，不再压住频谱。

**未验证**：广播断线/卡缓冲自动重连、HLS/连续音频流探测的边界场景、GBK/gzip 订阅与 `#EXTVLCOPT` UA/Referer 源、缓存优先与后台条件刷新的细节未逐项真机回归；Grok 摘要没有用真实 Key 跑过完整请求；1.37 界面视觉未单独复核。**1.53 的修改（音频焦点、隐藏栏不可点击、全屏退出方向、EPG 实时刷新、Grok Key 加密与旧 Key 迁移、缓存/重试回调生命周期等）还未在真机上回归。**

## 更新日志

| 时间 | 版本 | 变更 |
|---|---|---|
| 2026-12-24 | **1.53** | 全面修复审查问题：M3U 数字路径误过滤与引号属性解析；设置页保留 Grok Key、允许开源版清空地址；播放失败/换源回调按生命周期与序号失效；广播源连续失败自动换源；订阅/EPG 共享仓库、后台解析与按 URL 缓存、5 分钟节流持久化、清空 EPG 同步清空内存；EPG 按 display-name 兜底匹配与频道/日期索引；下载/解压大小上限；全屏退出方向、音频焦点、隐藏栏不可点击；主界面/节目单“正在播出”每 30 秒刷新；Grok 摘要先写缓存、用户关闭后不再弹窗、缓存上限 200 条；关于页发布日期由构建注入；修复 UTF-8/GBK 错标乱码；VIP 强制内置订阅；Grok Key 改用 Android Keystore AES/GCM 加密并校验 endpoint；三版补单测、统一 LF、增加三版同步检查脚本 |
| 2026-12-20 | **1.52** | 版本号统一为 1.52（versionCode 26）；修复广播播放页竖屏转横屏后台名/状态位置不重算、与频谱和底部节目信息重叠；横屏有节目条时频谱柱自动避让；README 修正构建工具版本、CI 单测说明、项目结构与真机验证状态 |
| 2026-12-20 | **1.43** | 新增广播电台支持：解析 `radio="true"`、清理台名中的私用区字符、广播源改写为代理地址、探测 HLS/连续音频流、断线或卡缓冲自动重连；广播专用播放页（声波/频谱可视化）；修复从节目单打开广播频道未传 `radio` 标记；构建工具升级 AGP 8.10.0 / Gradle 8.11.1 |
| 2026-12-17 | **1.40** | **修复 1.39 竖屏必崩**：`layout-port/item_channel.xml` 漏加 `channelGroup`，`ChannelAdapter` 绑定数据时 `TextView.setText` 空指针（横屏电视不受影响）。已补齐竖屏布局，并在 `ChannelAdapter` 给三个绑定控件加判空防护 |
| 2026-12-17 | **1.39** | 订阅/EPG 启动先显示缓存、后台 ETag/Last-Modified 条件刷新（5 分钟节流、原子写）；跨分组搜索并显示分组；M3U 支持 GBK/GB18030、gzip 与 `#EXTVLCOPT` User-Agent/Referer；XMLTV 时区换算与跨午夜；播放页节目条定时刷新、换源重试改进 |
| 2026-12-12 | **1.38** | 节目单打开时自动定位到正在播出的节目并高亮（左闭右开；不在时段内落到下一档）；定位逻辑抽成 `EpgParser.indexOfNow` 并加 7 个单测 |
| 2026-12-11 | **1.37** | 设计评审：只留一个主按钮；按钮对比度 3.94 → 5.51；分组焦点改描边、最小高度 48dp；修掉 Android 6 上会崩溃的两处 API |
| 2026-12-10 19:45 | **1.36** | 发布签名接入构建流程：打包时从本机 `~/.gradle/gradle.properties` 读取密钥与口令，**不随仓库分发**；`*.jks` / `*.keystore` 已加入 `.gitignore`。本机没有密钥时自动退回调试签名；CI 产物按实际签名类型改名（`-UNSIGNED` / `-DEBUG-SIGNED`），避免被误当正式包 |
| 2026-12-10 | **1.35** | 隐私加固：关闭系统备份、`api.x.ai` 强制 TLS、内部页面不再对外导出；启用 R8 + 资源压缩，release 包 9.5 MB → 2.8 MB；Grok 请求改为单线程串行并按节目去重；改用正式发布证书（旧版需卸载重装） |
| 2026-12-06 16:22 | **1.34** | 多源频道合并与换源；播放页节目信息条（当前 / 下一档）；播放器字号放大；关闭 Media3 自带控制条 |
| 2026-12-05 19:26 | 1.33 | 产物固定命名 `FatCat-IPTV-<版本>.apk`，避免与私人版同名误传 |
| 2026-12-05 19:14 | 1.33 | README 与关于页写明系统要求（Android 6.0+）；新增英文版说明 |
| 2026-12-05 18:33 | 1.32 | 摘要模型修正为 `grok-4.20-non-reasoning`（原候选模型并未在官方列表发布） |
| 2026-12-05 18:28 | 1.32 | 节目单 AI 摘要：长按节目调用 Grok Responses API，结果按节目缓存 |
| 2026-12-05 18:18 | 1.31 | CI 只对代码改动构建，纯文档提交跳过 |
| 2026-12-05 18:06 | 1.0 | 首个版本：M3U 订阅、XMLTV 节目单、Media3 播放、坏源过滤 |

## 致谢

- [akiralereal/iptv](https://github.com/akiralereal/iptv) (GPL-3.0) —— 本项目的 M3U 与 XMLTV 解析、分组字段命名参考了这类自托管分发系统的输出格式。本项目为独立实现的客户端，不包含其任何代码。如需自建服务端产出订阅地址，请另行部署。

## 免责声明

本项目仅是一个**播放器客户端**，不包含、不存储、不分发任何音视频内容或订阅源。使用者需自行准备合法的播放源，并自行承担遵守当地法律法规的责任。作者不对任何第三方内容负责。

---

同作者的其他项目：[明察 MingCha · Android 应用行为观察](https://github.com/finebear-lang/mingcha)
