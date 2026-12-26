# 发财猫视频 · Android IPTV 播放器

[English](README.en.md) | 中文

[![Build APK](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml/badge.svg)](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

一个轻量的 Android IPTV 播放器：支持 **M3U 订阅**、**XMLTV 节目单（EPG）**、广播电台，以及赛事直播（WebSports）单源频道的手动选线路；面向电视盒子 / 平板 / 手机，遥控器和触屏都能用。release 包约 **2.8 MB**。

> ⚠️ **本仓库不含任何订阅源、频道列表或节目单地址。** 首次启动请在「设置」里填入**你自己的** M3U 地址。本项目只是播放器，不提供、不托管、不分发任何内容。

**下载**：[最新版本 APK](https://github.com/finebear-lang/iptv-player-android/releases/latest)（当前 v1.56） · 需要 Android 6.0 及以上

## 功能

- **M3U 订阅**：支持标准 M3U / M3U8 播放列表，自动按 `group-title` 分组；兼容 GBK/GB18030 编码和 gzip 压缩，读取 `#EXTVLCOPT` 的 User-Agent / Referer；属性支持双引号、单引号与无引号写法，引号内逗号不会污染频道名
- **EPG 节目单**：解析 XMLTV，按 +0800/UTC 时区换算成本地时间；`tvg-id` 缺失或不一致时按 `<channel><display-name>` 兜底匹配；频道、节目单和播放页联动，可切换日期
- **赛事直播多线路（WebSports，1.55 起，1.56 增强）**：单源赛事直播频道（`/relay/websports-<id>.m3u8`）也能点「换源」；服务端提供线路列表时，弹窗列出在播 CDN 线路的 host、分辨率、分片数与缓冲窗口，并标出服务端当前激活线路，可选「自动选择」或指定线路；每次点「换源」都重新查询 `lines=1`，手动线路失败后自动回退自动选线并刷新列表；启动后自动预取，切换线路会重置重试并快速重播
- **广播电台**：识别 M3U 里的 `radio="true"`；广播频道使用专用播放页（声波/频谱可视化、台名与状态），自动判定 HLS 或连续音频流，断线或卡缓冲自动重连，同一源连续失败会切到下一源
- **搜索过滤**：按频道名 / 分组名实时筛选；搜索时跨分组，结果显示所属分组
- **播放器**：基于 Media3 (ExoPlayer)，支持 HLS；失败自动重试，多源频道可「换源」；每个源按清单里的 UA / Referer 发请求；配置音频焦点（来电/其他播放器自动暂停），耳机拔出自动暂停
- **横竖屏自适应**：手机竖屏两列、平板/电视三列；全屏切换按设备处理：手机回竖屏，平板/电视在横屏启动时交还系统方向；广播页横竖屏切换会重新排版
- **遥控器友好**：焦点高亮、方向键操作；隐藏后的顶栏/底栏不可点击或聚焦
- **坏源过滤**：只跳过咪咕数字 ID 这类明确的无效条目（按咪咕域名、`/proxy/` 代理路径或频道名判断），不会误伤普通数字路径
- **本地缓存**：启动先显示缓存，后台用 ETag/Last-Modified 条件刷新，5 分钟内不重复拉取，刷新成功才原子覆盖；缓存按订阅地址区分，下载与解析都在后台线程；修改地址或清空 EPG 会同步失效旧请求和内存数据
- **多源频道**：同一 `tvg-id` 的多个地址合并成一个频道，播放页可「换源」，普通视频和广播源失败后都会自动切换；每个源保留自己的请求头
- **节目信息条**：播放页底部显示当前节目与下一档节目（来自 EPG），每 30 秒刷新，跨午夜也能对上
- **实时“正在播出”**：主界面和节目单每 30 秒重新计算当前节目，跨节目时间点会自动更新
- **AI 节目摘要**（可选）：长按节目，用 Grok API 把节目简介压成一句中文；结果先写缓存再展示，用户关闭生成中弹窗后不再弹结果窗口
- **隐私默认收紧**：关闭系统备份与换机迁移（Android 12+ 用 `dataExtractionRules` 同时排除云备份和设备间迁移）、Grok Key 用 Android Keystore 加密、密钥域名强制 TLS 并在请求前校验 endpoint、应用自有页面不对外导出（详见下文）
- **小体积**：1.35 起启用 R8 + 资源压缩，release 包约 2.8 MB

## 截图

| 频道列表 | 播放 |
|---|---|
| ![list](screenshots/app1.png) | ![player](screenshots/app3.png) |

## 系统要求

**Android 6.0（API 23）及以上。** 低于此版本装不上，安装时会直接提示「应用未安装」。

卡在 6.0 的原因不是界面，是播放内核：Media3 / ExoPlayer 1.11 本身的最低要求就是 API 23。

**Android 4.x 的老电视不在支持范围内**，不只是装不上，就算强行移植也大概率播不动：

- 4.x 时代普遍没有 HEVC 硬解，H.265 频道会黑屏或只有声音
- 4.4 及以下默认不开 TLS 1.2，HTTPS 源握手直接失败
- 老芯片解 1080p HLS 容易掉帧

如果手头是 4.x 电视，换一台 Android 9 以上的盒子（带 HEVC 硬解）比改代码划算得多。

## 使用

1. 打开 App → 首次启动且尚未保存过订阅地址时，会自动进入「设置」
2. 填入 M3U 订阅地址（形如 `https://example.com/playlist.m3u`）
3. 可选：填入 EPG 地址（XMLTV 格式，如 `https://example.com/epg.xml`）
4. 保存，返回列表即可；主动清空订阅地址后，主界面会提示去设置
5. 赛事直播单源频道（WebSports）播放后点「换源」可手动选线路；需要服务端提供线路列表（`?lines=1` / `?line=<host>`）

订阅地址和 EPG 地址保存在本机 `SharedPreferences`；Grok Key 单独用 Android Keystore 加密保存；都不会上传到任何地方。

## 权限

应用声明的权限如下（没有存储、位置、电话、相机或麦克风权限）：

| 权限 | 用途 |
|---|---|
| `INTERNET` | 拉取订阅/EPG、播放音视频、调用 Grok API |
| `WAKE_LOCK` | 播放时保持设备唤醒 |
| `ACCESS_NETWORK_STATE` | AndroidX / Media3 库判断网络状态（由依赖库合并） |
| `com.iptv.player.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX 自动生成的签名级权限，保护应用内非导出动态接收器 |

## AI 节目摘要（Grok API）

节目单里的简介经常是一长串宣传文案，或者干脆是空的。长按任意节目，App 会把标题和原简介发给 Grok，返回一句 40 字以内的中文概括，按节目缓存，同一个节目只调用一次；摘要缓存最多保留 200 条。

连续长按多个节目时，请求会**排队串行执行**；同一个节目正在生成时再点一次，只会提示「正在生成中」，不会重复发请求、也不会重复计费。

<img src="screenshots/ai-summary.png" width="300" alt="长按节目触发 AI 摘要">

配置方式：

1. 在 [console.x.ai](https://console.x.ai) 生成 API Key（`xai-` 开头）
2. App 内「设置」→ 填入 `Grok API Key` → 保存
3. 节目单里长按节目

实现说明：走 xAI 的 **Responses API**（`https://api.x.ai/v1/responses`），当前代码使用非推理型的 `grok-4.20-non-reasoning`（摘要这类短任务不必等思维链；模型名和费用以 xAI 官方为准，可在 `GrokClient.java` 调整）。Key 用 Android Keystore 的 AES/GCM 密钥加密后保存在本机，请求前还会校验 endpoint 必须是 `https://api.x.ai/...`，只发往 `api.x.ai`，不经过任何中转。留空则该功能完全不启用，其余功能不受影响。

## 隐私与安全

| 项目 | 做法 | 为什么 |
|---|---|---|
| 系统备份 / 换机迁移 | `android:allowBackup="false"`、`android:fullBackupContent="false"`、`android:dataExtractionRules="@xml/data_extraction_rules"`（cloud-backup 与 device-transfer 全部排除） | 否则 API Key、订阅地址、节目单缓存会随自动备份上传到 Google Drive、经 `adb backup` 导出，或在 Android 12+ 换机迁移时被带走 |
| 传输 | 播放源放行 http，`api.x.ai` 通过 `network_security_config` 钉死为仅 TLS；`GrokClient` 请求前再校验 endpoint 必须是 `https://api.x.ai` | IPTV 源大量是 http，必须放行；Android 的网络安全配置只在域名匹配时生效，所以代码里再校验一次 host 和 scheme，避免以后改错 endpoint 时把密钥发到明文地址或其他域名 |
| 密钥 | 用 Android Keystore 的 AES/GCM 密钥加密后存本机，用户自带 | 不打包、不中转、不上传；旧版明文 `SharedPreferences` 里的 Key 读取时会自动迁移并删除明文 |
| 服务端留存 | 请求体带 `"store": false` | 不让摘要内容留在服务端 |
| 应用组件暴露 | 应用自有的节目单、播放页、设置页、关于页均为 `exported="false"`；只有入口 `MainActivity` 导出 | 外部应用无法直接拉起节目单、播放页或设置页。清单里 `ProfileInstallReceiver` 是 AndroidX ProfileInstaller 库自带的导出接收器，不是本应用页面 |

## 构建

需要 **JDK 17** 与 **Android SDK**（compileSdk 36）。release 构建已启用 R8 混淆与资源压缩。

```bash
git clone https://github.com/finebear-lang/iptv-player-android.git
cd iptv-player-android

# 生成 local.properties，指向你的 SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew testDebugUnitTest
./gradlew assembleRelease
# 产物（未签名）：app/build/outputs/apk/release/FatCat-IPTV-<版本>.apk
```

- Java 17 / AGP 8.10.0 / Gradle 8.11.1（wrapper 已带）
- minSdk 23（Android 6.0），targetSdk 35，compileSdk 36

### 签名

仓库**不包含**签名文件，所以没有配置本机签名属性时，`assembleRelease` 产出的是未签名包。发布前需要用自己的证书签名：

```bash
zipalign -p -f 4 app/build/outputs/apk/release/FatCat-IPTV-<版本>.apk aligned.apk
apksigner sign --ks 你的.jks --ks-key-alias <别名> \
  --out FatCat-IPTV-<版本>.apk aligned.apk
apksigner verify --print-certs FatCat-IPTV-<版本>.apk
```

> 1.35 起使用正式发布证书。**1.34 及更早的版本是 debug 证书签的**，与现在的签名不兼容，从旧版升级到 1.35 需要先卸载一次。

### CI

`.github/workflows/build.yml` 在每次代码 push / PR 时运行 `testDebugUnitTest` 单测，构建 debug 与 release 两个包，打印体积并按实际签名类型改名；纯文档提交会自动跳过。

## 项目结构

```
app/src/main/java/com/iptv/player/
├── MainActivity.java     频道列表 + 分组 + 跨分组搜索 + “正在播出”刷新
├── PlayerActivity.java   播放器（Media3，视频/广播/赛事直播线路）
├── EpgActivity.java      节目单 + 频道/日期节目索引 + AI 摘要入口
├── SettingsActivity.java 订阅地址与 Grok Key 设置
├── AboutActivity.java    关于页（版本号 + 构建日期）
├── ContentRepository.java 订阅/EPG 共享仓库（后台解析、按 URL 缓存、节流）
├── Loader.java           网络抓取 + 条件刷新 + 本地缓存
├── ContentCodec.java     gzip 解压 + 编码识别 + 大小上限
├── M3uParser.java        M3U 解析 + 广播标记 + 坏源过滤
├── EpgParser.java        XMLTV 解析 + 时区换算 + display-name
├── EpgGuide.java         EPG 索引与频道名兜底匹配
├── Channel.java          频道与多源
├── Source.java           播放源与其请求头
├── Program.java          节目条目
├── SecretStore.java      Android Keystore AES/GCM 加密存储
├── GrokClient.java       Grok API 调用（节目摘要）
├── RadioVisualizerView.java 广播播放页可视化
├── Store.java            偏好设置与摘要缓存
└── *Adapter.java         列表适配器

app/src/test/java/com/iptv/player/   31 个 JVM 单测
```

## 设计参考

按 Apple HIG 八原则做过一轮评审（1.37 时期），结论与检查清单见 [docs/design.md](docs/design.md)。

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
- AI 摘要只是摘要：模型可能读错、也可能编。它只负责把已有的节目简介压缩，不负责告诉你节目“实际上会播什么”。
- 换源是尽力而为：播放器只使用清单里 `#EXTVLCOPT` 声明的 UA / Referer，不伪造、不绕过 IP 区域或其他访问限制。
- 赛事直播手动选线路依赖服务端支持 `?lines=1` / `?line=<host>` 接口；服务端不支持时仍按自动选线和原有换源逻辑工作。
- 播放依赖设备解码能力：H.265、4K、高码率源在低端盒子上仍可能卡顿。
- 订阅/EPG 拉取默认使用一个常见浏览器 UA，但不支持在界面里自定义订阅级 Referer；服务器要求特殊请求头时可能 403。

## 已验证 / 未验证

**已验证（1.56，versionCode 30）**：39 个 JVM 单测通过（新增 `RelayLinesTest` 8 个：URL query/片段保留、旧 `line` 替换、`active` 解析、单源选线失败回退判定）；`lintDebug` 0 error（119 个既有 warning，不阻断）；`assembleRelease`、R8 混淆与三版 APK 签名通过（证书 `0ffad53a…5f09eb`）；清单核对（`allowBackup=false`、`fullBackupContent=false`、`dataExtractionRules` 排除云备份与设备迁移、`api.x.ai` 强制 TLS、应用自有页面不导出）；三版产物：`FatCat-IPTV-1.56.apk` 2,813,223 字节 sha256 `56206d0e…6850`、`facai-tv-1.56.apk` 3,076,452 字节 sha256 `687c78fe…62f8`、`facai-cat-vip-1.56.apk` 3,068,239 字节 sha256 `81e712bb…dbfe`。

**真机验证（1.55，2026-12-26）**：同源代码、内置测试订阅的构建在手机 Xiaomi M332BF（Android 17）上验证赛事直播：CBA「吉林 vs 北控」的换源弹窗列出「自动选择 / 线路 1 / 线路 2」，选线路 2 后服务端线路切到所选 CDN，播放正常，切回自动恢复；平板 Xiaomi Pad 25079RPDCC 已装 1.55，未单独回归。公开空订阅包未单独真机启动。

**真机验证（1.53，2026-12-24）**：同源代码、内置订阅的构建覆盖安装到 Xiaomi M332BF 与 Xiaomi Pad 25079RPDCC。手机：启动 153ms、1150 个频道；搜索 `CCTV` 返回 35 个带分组标签的频道；CCTV5体育 节目单 54 个节目，高亮并滚动到「正在播出 21:30-22:35 体育世界」；首个源失败后自动切到源 2/2 播放正常；CNR-1 中国之声广播页与频谱正常；保存 Grok Key 后重进可回显。平板：横屏 1149 个频道，节目单与 CCTV5体育 播放（换源 2/2、退出全屏、下一节目）正常；CNR-1 广播页横屏无重叠。公开包同版本两台设备均已覆盖安装，未单独启动。

**未验证**：1.56 的审查修复（线路回退/刷新、URL 参数、UA/Referer、dataExtractionRules、lint 修复）已通过 JVM 单测、`lintDebug` 与三版 release 构建，尚未真机回归，CI 也尚未跑 1.56；1.55 的赛事直播选线路只有手机一次实测，平板与公开包未单独回归；1.53 中旧版明文 Grok Key 自动迁移（测试设备此前没有保存 Key）、音频焦点、隐藏栏不可点击、全屏退出方向、EPG 每 30 秒实时刷新、清空地址后的状态尚未做真机回归；广播断线/卡缓冲自动重连、HLS/连续音频流探测边界、GBK/gzip 订阅与 `#EXTVLCOPT` UA/Referer 源、缓存优先与后台条件刷新细节未逐项真机回归；Grok 摘要没有用真实 Key 跑过完整请求。

## 更新日志

| 时间 | 版本 | 变更 |
|---|---|---|
| 2026-12-26 | **1.56** | 修复 1.55 审查问题：单源手动线路失败后自动回退自动选线并刷新线路表；每次点「换源」重查 `lines=1`，显示 CDN host 与当前激活线路（解析 `active`）；查线路带上源配置 UA/Referer；`linesQueryUrl`/`appendLineParam` 保留原 query 与 fragment、替换旧参数不留 `&&`（抽为 `RelayLines` 并补 8 个单测）；Android 12+ 加 `dataExtractionRules` 排除云备份与设备迁移；修复 Media3 `@OptIn` lint error 并把 `lintDebug` 加进 CI；后台出错回前台补排重试；线路响应限 1MB；版本号 1.56（versionCode 30） |
| 2026-12-26 | **1.55** | 新增赛事直播（WebSports）多线路手动切换：播放页「换源」按钮单源也可用，弹窗列出服务端探测到的在播 CDN 线路（分辨率、分片数与缓冲窗口秒数），可选自动或指定线路；服务端新增 `/relay/websports-<id>.m3u8?lines=1`（线路列表）与 `?line=<host>`（指定线路）支持；版本号 1.55（versionCode 29） |
| 2026-12-24 | **1.53** | 全面修复审查问题：M3U 数字路径误过滤与引号属性解析；设置页重置不再清空 Grok Key、可真正清空地址；播放失败/换源回调按生命周期与序号失效；广播源连续失败自动换源；订阅/EPG 共享仓库、后台解析与按 URL 缓存、5 分钟节流持久化、清空 EPG 同步清空内存；EPG display-name 兜底与频道/日期索引；下载/解压 64MB 上限；全屏退出方向、音频焦点、隐藏栏不可点击；主界面/节目单“正在播出”每 30 秒刷新；Grok 摘要先写缓存、用户关闭后不再弹窗、缓存上限 200 条；关于页发布日期由构建注入；修复 UTF-8/GBK 错标乱码；Grok Key 改用 Android Keystore AES/GCM 加密并校验 endpoint；单测增至 31 个 |
| 2026-12-20 | **1.52** | 版本号统一为 1.52（versionCode 26）；修复广播播放页竖屏转横屏后台名/状态位置不重算、与频谱和底部节目信息重叠；横屏有节目条时频谱柱自动避让；README 修正构建工具版本、CI 单测说明、项目结构与真机验证状态 |
| 2026-12-20 | **1.43** | 新增广播电台支持：解析 `radio="true"`、清理台名中的私用区字符、广播源改写为代理地址、探测 HLS/连续音频流、断线或卡缓冲自动重连；广播专用播放页（声波/频谱可视化）；修复从节目单打开广播频道未传 `radio` 标记；构建工具升级 AGP 8.10.0 / Gradle 8.11.1 |
| 2026-12-17 | **1.40** | **修复 1.39 竖屏必崩**：`layout-port/item_channel.xml` 漏加 `channelGroup`，`ChannelAdapter` 绑定数据时 `TextView.setText` 空指针（横屏电视不受影响）。已补齐竖屏布局，并在 `ChannelAdapter` 给三个绑定控件加判空防护 |
| 2026-12-17 | **1.39** | 订阅/EPG 启动先显示缓存、后台 ETag/Last-Modified 条件刷新（5 分钟节流、原子写）；跨分组搜索并显示分组；M3U 支持 GBK/GB18030、gzip 与 `#EXTVLCOPT` User-Agent/Referer；XMLTV 时区换算与跨午夜；播放页节目条定时刷新、换源重试改进 |
| 2026-12-12 | **1.38** | 节目单打开时自动定位到正在播出的节目并高亮（左闭右开；不在时段内落到下一档）；定位逻辑抽成 `EpgParser.indexOfNow` 并加 7 个单测 |
| 2026-12-11 | **1.37** | 设计评审：只留一个主按钮；按钮对比度 3.94 → 5.51；分组焦点改描边、最小高度 48dp；修掉 Android 6 上会崩溃的两处 API |
| 2026-12-10 | **1.36** | 发布签名接入构建流程：打包时从本机 `~/.gradle/gradle.properties` 读取密钥与口令，**不随仓库分发**；`*.jks` / `*.keystore` 已加入 `.gitignore`。本机没有密钥时自动退回调试签名；CI 产物按实际签名类型改名（`-UNSIGNED` / `-DEBUG-SIGNED`），避免被误当正式包 |
| 2026-12-10 | **1.35** | 隐私加固：关闭系统备份、`api.x.ai` 强制 TLS、内部页面不再对外导出；启用 R8 + 资源压缩，release 包 9.5 MB → 2.8 MB；Grok 请求改为单线程串行并按节目去重；改用正式发布证书（旧版需卸载重装） |
| 2026-12-06 | **1.34** | 多源频道合并与换源；播放页节目信息条（当前 / 下一档）；播放器字号放大；关闭 Media3 自带控制条 |
| 2026-12-05 | **1.33** | 产物固定命名 `FatCat-IPTV-<版本>.apk`，避免与人工构建产物混淆；README 与关于页写明系统要求（Android 6.0+）；新增英文版说明 |
| 2026-12-05 | **1.32** | 节目单 AI 摘要：长按节目调用 Grok Responses API，结果按节目缓存；摘要模型修正为 `grok-4.20-non-reasoning` |
| 2026-12-05 | **1.31** | CI 只对代码改动构建，纯文档提交跳过 |
| 2026-12-05 | **1.0** | 首个版本：M3U 订阅、XMLTV 节目单、Media3 播放、坏源过滤 |

## 致谢

- [akiralereal/iptv](https://github.com/akiralereal/iptv) (GPL-3.0) —— 本项目的 M3U 与 XMLTV 解析、分组字段命名参考了这类自托管分发系统的输出格式。本项目为独立实现的客户端，不包含其任何代码。如需自建服务端产出订阅地址，请另行部署。

## 免责声明

本项目仅是一个**播放器客户端**，不包含、不存储、不分发任何音视频内容或订阅源。使用者需自行准备合法的播放源，并自行承担遵守当地法律法规的责任。作者不对任何第三方内容负责。

---

同作者的其他项目：[明察 MingCha · Android 应用行为观察](https://github.com/finebear-lang/mingcha)
