# 发财猫视频 · Android IPTV 播放器

一个轻量的 Android IPTV 播放器，支持 **M3U 订阅**与 **XMLTV 节目单（EPG）**，为电视盒子 / 平板 / 手机设计，遥控器与触屏都能用。

> ⚠️ **本仓库不含任何订阅源、频道列表或节目单地址。** 首次启动请在「设置」里填入**你自己的** M3U 地址。本项目只是播放器，不提供、不托管、不分发任何内容。

![主界面](screenshots/app1.png)

## 功能

- **M3U 订阅**：支持标准 M3U / M3U8 播放列表，自动按 `group-title` 分组
- **EPG 节目单**：解析 XMLTV，频道列表与节目单视图联动，可切换日期
- **搜索过滤**：按频道名 / 分组名实时筛选
- **播放器**：基于 Media3 (ExoPlayer)，支持 HLS；失败自动重试、可切线路
- **横竖屏自适应**：手机竖屏两列、平板/电视三列，播放器可全屏
- **遥控器友好**：焦点高亮、方向键操作
- **坏源过滤**：自动跳过明显的无效条目，避免列表被垃圾源污染
- **本地缓存**：订阅与 EPG 缓存在本地，冷启动更快

## 截图

| 频道列表 | 播放 |
|---|---|
| ![list](screenshots/app1.png) | ![player](screenshots/app3.png) |

## 构建

需要 **JDK 17** 与 **Android SDK**（compileSdk 36）。

```bash
git clone https://github.com/finebear-lang/iptv-player-android.git
cd iptv-player-android

# 生成 local.properties，指向你的 SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

装到设备：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 使用

1. 打开 App → 自动进入「设置」
2. 填入 M3U 订阅地址（形如 `https://example.com/playlist.m3u`）
3. 可选：填入 EPG 地址（XMLTV 格式，如 `https://example.com/epg.xml`）
4. 保存，返回列表即可

地址只保存在本机 `SharedPreferences` 中，不会上传到任何地方。

## 项目结构

```
app/src/main/java/com/iptv/player/
├── MainActivity.java     频道列表 + 分组 + 搜索
├── PlayerActivity.java   播放器（Media3）
├── EpgActivity.java      节目单
├── SettingsActivity.java 订阅地址设置
├── AboutActivity.java    关于页
├── M3uParser.java        M3U 解析 + 坏源过滤
├── EpgParser.java        XMLTV 解析
├── Loader.java           网络抓取 + 本地缓存
├── Store.java            偏好设置存储
└── *Adapter.java         列表适配器
```

## 技术栈

- Java 17 / AndroidX
- Media3 ExoPlayer 1.11.1（含 HLS）
- AppCompat + Material + RecyclerView
- minSdk 23（Android 6.0）/ targetSdk 35

## 致谢

- [akiralereal/iptv](https://github.com/akiralereal/iptv) (GPL-3.0) —— 本项目的 M3U 与 XMLTV 解析、分组字段命名参考了这类自托管分发系统的输出格式。本项目为独立实现的客户端，不包含其任何代码。如需自建服务端产出订阅地址，请另行部署。

## 免责声明

本项目仅是一个**播放器客户端**，不包含、不存储、不分发任何音视频内容或订阅源。使用者需自行准备合法的播放源，并自行承担遵守当地法律法规的责任。作者不对任何第三方内容负责。

## 许可证

[MIT](LICENSE)
