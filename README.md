# 观澜 VideoCompare

Android 端的**多路视频同框同步观察**工具：把参考（REF）、超分、补帧（CMP）等多路视频放进同一逻辑时间轴并排播放，用真实播放表现判断画质与运动伪影。

包名 `com.guanlan.compare` · 版本 `0.1.0` · minSdk 29（Android 10 起）· 自用工具，不上架商店。

## 做什么

- 多路同框同步播放，拖进度、变速、逐帧对齐都以**同一逻辑时间轴**为准。
- 暂停帧检查：并排对比、差异图、热力图，用来定位某一帧的具体差异。
- 观察证据导出：把结论连同时间点、帧、参数一起留存，不靠记忆复述。
- 视频库：本地扫描（含隐藏目录）、缩略图、多选导入、收藏与历史。

## 明确不做

整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器侧分析、HTML/PDF 报告、自动异常判定。这个工具的判断来自人眼看真实播放，不来自跑分。

## 安装

到 [Releases](../../releases) 下载最新一轮的 `app-arm64-v8a-perf.apk`，手机浏览器点开即可安装（仓库私有，需要已登录 GitHub）。

包用 **debug 证书**签名，只够自用：换签名要卸载重装，也无法通过应用商店分发。

## 构建

需要一个 Android SDK（`local.properties` 或 `ANDROID_HOME` 指向它）和 JDK 17。

```bash
# 日常：非 debuggable（AOT + baseline profile）+ 不混淆，性能和栈都可信
./gradlew assemblePerf -PtargetAbi=arm64-v8a

# 仅在需要 debuggable 时用（JDWP / adb run-as）；性能读数失真，不能据此判卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a

# 分发：R8 混淆 + 资源收缩，体积小，但崩溃栈要配合 mapping.txt 才读得懂
./gradlew assembleRelease -PtargetAbi=arm64-v8a

# 单元测试（全量）
./gradlew testDebugUnitTest
```

产物在 `app/build/outputs/apk/{perf,quick,release}/`。`targetAbi` 可换成 `armeabi-v7a`/`x86`/`x86_64`；不传则同时出全部 ABI 的包加一个通用包。

| 变体 | debuggable | R8 | 用途 |
|---|---|---|---|
| `perf` | 否 | 关 | **日常装机**、性能验证、看崩溃栈 |
| `release` | 否 | 开 | 分发 |
| `quick` | 是 | 关 | 需要挂调试器时 |

## 持续集成

`.github/workflows/ci.yml` 两个 job：

- **push 到 main** → 跑文档与代码一致性检查（`tools/agents_doc_check.sh`）＋ 全量单元测试。
- **手动 dispatch** → 出包并挂到 Releases（可选 `perf`/`release`、单 ABI/通用包），产物带构建时刻与提交号。

## 权限与隐私

不声明 `INTERNET`：这个应用不联网、不上传、没有分析后端。除媒体读取与后台播放所需之外，唯一的宽权限是 `MANAGE_EXTERNAL_STORAGE`——隐藏目录里的视频在 MediaStore 查询里看不到，只能直接遍历文件系统（`media/library/AllFilesAccess.kt`），入口在系统设置的「所有文件访问」页。

## 依赖与许可

Kotlin + Jetpack Compose（Material 3）· Media3 ExoPlayer（每路一个播放器）· FFmpeg 扩展渲染器（硬解拒绝时的软解兜底、ASS 字幕）· MediaInfo（读取容器与抽帧）。版本唯一真源是 `gradle/libs.versions.toml`。

本仓库目前没有 LICENSE 文件。注意 `nextlib-media3ext` 与 `nextlib-mediainfo` 是 **GPL-3.0**，随 APK 一起分发，对外发之前需要把许可义务想清楚。

## 已知限制

- 杜比视界视频的缩略图抓帧受限。
- 部分 MPEG-TS 流（PMT 中没有 `0xB0` 描述符）读取不完整。

## 文档

| 文件 | 内容 |
|---|---|
| `AGENTS.md` | 协作规格：约束、禁令、构建与验证要求 |
| `docs/rules-playback.md` | 播放与同步、检查页与证据、缓冲与性能 |
| `docs/rules-player.md` | 播放器页、手势、画中画与后台播放 |
| `docs/rules-ui.md` | 页面结构、设计方向、尺寸与字体、组件约束 |
| `docs/rules-build.md` | 构建变体与环境约束、出包与交付判据 |
| `docs/rules-diagnostics.md` | 日志、崩溃报告、取证流程 |
| `docs/design-log.md` · `docs/perf-history.md` | 设计取舍的历史、性能调查记录 |
