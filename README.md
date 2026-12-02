# 🎬 PanePlay

[![CI](https://github.com/wx233Github/paneplay/actions/workflows/ci.yml/badge.svg)](https://github.com/wx233Github/paneplay/actions/workflows/ci.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)

Android 端的**多路视频同框同步观察**工具，用真实播放表现判断超分、补帧的效果。

参考片和待评片并排、停在同一个时刻，看细节、看运动伪影、看帧率是不是真的上去了。跑分给不了这个答案。

## ✨ 功能

- 最多 4 路同框，一般 2 路够用：一路参考、一路待评
- 角色点标签切换：参考 / 超分 / 补帧 / 独立，不按路数固定分配
- 逻辑时间轴统一驱动：拖进度、变速、逐帧步进，各路停在同一时刻
- 某一路卡住或解不出时单独降级，不拖停整场
- 像素检视（暂停帧）：并排、闪烁、叠加、差异图、热力图，闪烁间隔可调
- 两帧分辨率不同也逐像素对齐
- 观察证据导出成复合 PNG，图头标注是否被重采样
- 播放遥测：实际帧率、掉帧跳帧、缓冲、漂移与纠偏状态
- 视频库扫描本机（含隐藏目录）、缩略图、多选导入、收藏夹
- 会话持久化：偏移、角色、速度、标记，不复制原文件，文件移位可重新定位
- 播放页手势：长按快进、上下滑动调亮度与音量、双击、双指缩放
- 不声明 `INTERNET` 权限，不联网、不上传

**不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务端分析、PDF 报告、自动判异常。

## 📥 下载

到 [Releases](../../releases) 下 `app-arm64-v8a-perf.apk`，点开安装。包用 debug 证书签名，换签名要卸载重装。每次出包一个 Release；自动清理只裁「标题还是默认 tag」的旧包，保留最近 10 个，想钉住某个包就改它的标题。

## 🔨 构建

需要 JDK 17 和 Android SDK。

```bash
./gradlew assemblePerf -PtargetAbi=arm64-v8a    # 日常装机：非 debuggable、不混淆，性能读数与崩溃栈都可用
./gradlew assembleRelease -PtargetAbi=arm64-v8a # 分发：R8 混淆瘦身，栈要配 mapping.txt 才读得懂
./gradlew testDebugUnitTest                     # 单元测试（1582 项）
```

产物在 `app/build/outputs/apk/{perf,release}/`（另有 `quick` 变体，仅供需要挂调试器的场景：`./gradlew assembleQuick`，其性能读数失真）。不传 `targetAbi` 会出全部 ABI 加一个通用包。

**签名**：仓库里带一份加密的签名材料 `keystore/paneplay.jks.enc`，clone 到新环境后解一次就能出包：

```bash
KEYSTORE_PASS=<口令> bash tools/unseal-keystore.sh   # 解出 keystore/paneplay.jks 与 keystore.properties
```

三个变体都签这把钥匙。没解出这两份文件时构建会回退到机器自带的 debug key——那样的包和 CI 出的包签名不同、互不覆盖安装。CI 用仓库 Secret `KEYSTORE_PASS` 跑同一个脚本。

CI 见 `.github/workflows/ci.yml`：push 到 main 跑文档一致性与全量单测；手动 dispatch 出包并挂到 Releases。

## ⚠️ 已知限制

- 杜比视界视频的缩略图抓帧受限
- 部分 MPEG-TS 流（PMT 里没有 `0xB0` 描述符）的轨道信息读不全

## 📄 许可

[GPL-3.0](LICENSE)。随包分发的 `nextlib-media3ext`、`nextlib-mediainfo` 本身是 GPL-3.0，整个 APK 作为结合作品必须按 GPL 分发。

其他依赖：Media3 ExoPlayer（每路一个播放器）、Jetpack Compose Material 3、FFmpeg 扩展渲染器（硬解被拒时软解兜底、ASS 字幕）、MediaInfo（读容器与抽帧）。版本统一写在 `gradle/libs.versions.toml`。

## 📚 文档

开发者约束与验证要求见 `AGENTS.md` 和 `docs/rules-*.md`。
