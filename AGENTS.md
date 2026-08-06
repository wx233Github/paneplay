# AGENTS.md

> 仓库内协作规格：架构约束、构建测试、环境与开发约定。产品语义的完整档案在 MindOS 知识库 `🚀 项目/产品/VideoCompare/`（`00-项目总览.md`、`10-项目进度.md`），改动前先对照。

## 项目定位

Android 端**多路视频同框同步观察**工具：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。

**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。当前帧 PSNR/SSIM、差异图、热力图仅作暂停帧检查辅助能力；保存观察证据（复合 PNG）是主导出物。

## 技术栈

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3（手机与宽屏共用同一主内容结构）；主题「晨光」色板：暖白底 `#FAF8F5` + 森林绿 `#2E7D5B` 强调 + 琥珀 `#C96F00` 辅助，深色配套；卡片圆角统一小圆角（10~14dp） |
| 播放 | Media3 ExoPlayer，每路一个独立播放器，视频表面 `TextureView` + 固定 16:9 |
| 构建 | AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01 / Gradle 8.10.2 / JDK 17 / compileSdk 35 / minSdk 29 |

## 代码结构

| 包 | 职责 |
|----|------|
| `playback/` | 同步核心：`PlaybackCoordinator`（逻辑时间轴）、`PlaybackPerformanceTracker`、`PlaybackTelemetry`、各 Policy |
| `analysis/` | 暂停帧检查：PSNR/SSIM、差异图、热力图、ROI、逐帧步进、seek 预览 |
| `feature/compare/` `feature/home/` | Compose 界面：对比工作区、首页导入 |
| `session/` | 会话持久化（URI/偏移/角色/速度/ROI/标记），本地存储，不复制原始视频 |
| `media/` | 容器 MIME、元数据、缩略图 |
| `diagnostics/` `export/` `feedback/` | 崩溃报告、观察证据导出、UI 反馈 |
| `selection/` `navigation/` `ui/theme/` | 多选导入、导航、主题 |

## 架构约束（改代码前必读）

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()` 起步。禁止"先就绪先播、后面追移动时间轴"。
  - `ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）：短视频播完后再 seek 必须能恢复。
  - seek 对齐期（`hasPendingSeek || seekResumePending`）禁止单路 `playSource` 抢跑——先就绪的路去追移动中的逻辑位置会反复 seek → 无限转圈。
  - `isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示，seek 中不显示。
- **漂移纠偏**：<20ms 忽略；20~250ms 用速度 0.97/1.03 微调（渐进漂移不触发缓冲）；>250ms 才 reseek（每路 2 秒节流防 chase，目标 = 逻辑位置本身，不做前瞻）；定位期间暂停逻辑时间回写与自动纠偏。
- **降级不锁场**：某路持续缓冲或解码失败可标记为 degraded，从"必须就绪集合"剔除，不阻塞其余路播放/seek/漂移；**参考路永不降级**。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。
- **预检**：4K/HDR/DV 走保守加载、低缓冲、不自动重定位；未知 metadata 交给 Media3 尝试，不臆断高风险。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.5.x 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器，工作区顶部也可直接切（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- **显示布局**：`ComparisonDisplayMode.SPLIT` 保持各路独立分屏；`SAME_CANVAS` 只改变 Compose 外层布局，把独立 ExoPlayer/TextureView 放进统一画布容器；两种模式都必须继续使用同一逻辑时间轴和 `PlaybackCoordinator`，禁止为画布模式复制播放/seek 核心。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（速度微调平滑追上，`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms（纠偏阈值内直接播不 seek）；seek 提交后 1.5s 内位置循环不回写逻辑位置（参考路收敛中，避免进度条跳到目标又被拉回）。
- **seek 预览**：预览图只在拖动进度条时出现（位移超阈值才算拖动）；点击（无移动）不显示预览直接 seek；拖动中缓存命中秒出帧，未命中先占位、提取完成替换，手势结束立即清空。

## 缓冲与性能（真机多路 720p 调优后沉淀）

| 配置 | 值 | 依据 / 原因 |
|------|-----|-------------|
| LoadControl `minBuffer=maxBuffer` | 10s | 官方 issue #4014 + Akamai：min≠max 是 bursty 行为（装满→耗尽→重装），min=max 的 drip-style 显著减少 rebuffer |
| LoadControl `maxBuffer` | ≥ 10s | 官方 issue #4014：maxBuffer 太小放不下一个完整 GOP（720p 常见 2~4s）会无限停滞 |
| LoadControl `bufferForPlayback` | 1s | seek 后快速 READY，配合"统一恢复"提速 |
| LoadControl `bufferForPlaybackAfterRebuffer` | 5s | 重缓冲后多缓冲点再播，避免反复 |
| LoadControl `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 largeHeap） |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝，官方建议降到 KB 级 |
| 音频渲染 | 仅音频源路启用音轨 | 多路 AudioTrack 写回压会阻塞播放器 → 缓冲；非音频路 `setTrackTypeDisabled(AUDIO, true)` |
| `largeHeap` | 开启 | 4 路解码 + 缓冲默认堆吃紧，GC 频繁 → 卡顿 |
| UI 遥测刷新 | 500ms | 位置循环每 100ms 写 mutableStateMap 会强制 Compose 重组拖慢 UI 线程 → 渲染延迟 → 缓冲；同步核心逻辑不依赖该频率 |
| 解码方式遥测 | `onVideoDecoderInitialized` + `DecoderInfo` | 显示每路硬解/软解，排查软解瓶颈 |

## 构建与测试

```bash
# 日常真机迭代（arm64 快速包，跳过 R8）
./gradlew assembleQuick -PtargetAbi=arm64-v8a --max-workers=2

# 交付分发（压缩 + 资源收缩）
./gradlew assembleRelease -PtargetAbi=arm64-v8a --max-workers=2

# 单元测试（JVM，约 155 项）
./gradlew testQuickUnitTest --max-workers=2
```

产物：`app/build/outputs/apk/quick/app-arm64-v8a-quick.apk`（调试）、`.../release/app-arm64-v8a-release.apk`（分发）。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则构建全部 ABI + 通用包，仅用于最终分发。

## 环境注意事项（踩过的坑）

- **项目路径**：`/root/项目/video-compare`（2026-08-04 从 `video-compare-src/` 移出）。
- **低内存 OOM**：本机内存仅 1.9G，曾出现 `Gradle build daemon disappeared unexpectedly`（daemon 被系统 OOM 杀掉）。已处理：启用 2G swap（`/swapfile`）+ `gradle.properties` 限制 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`。新环境若内存充足可调回 1536m，但低内存机器务必保留限制并加 swap。
- **SDK 路径**：Android SDK 在 `/opt/android-sdk`（platform-35 + build-tools 34.0.0 + platform-tools），环境变量写在 `/etc/profile.d/android-env.sh`（`JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT`）。新终端需 `source /etc/profile.d/android-env.sh`。
- **构建内存**：始终加 `--max-workers=2`，避免并发任务叠加吃爆内存。

## 开发约定

- 根因修复优先，不接受表面补丁；同一问题 2 次修复失败后停止打补丁，重新分析根因。
- 单元测试覆盖关键路径/边界/错误路径，改动同步补测试。
- 播放连续性、缓冲提示、ROI 手势、主题切换、能力告警、多路渲染必须真机确认，不能仅凭构建成功宣称完成。
- 提交信息格式：`<type>(scope): <中文摘要>`，如 `fix(playback): seek 对齐后再统一播放`。
