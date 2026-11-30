# 观澜 VideoCompare

Android 上用来对比超分、补帧效果的播放器。参考片和待评片并排、停在同一个时刻，看细节、看运动伪影、看帧率是不是真的上去了——跑分给不了这个答案。

最多同时开 4 路，一般 2 路够用：一路参考，一路待评。每路的角色点一下标签就能改（参考 / 超分 / 补帧 / 独立），不是按第几路固定分配的。

拖进度、变速、逐帧步进都以参考路为准，其它路跟着走。某一路卡住或者解不出来会单独降级，不会把整场拖停。

暂停下来可以进像素检视：并排、闪烁、叠加、差异图、热力图，闪烁间隔可调，两帧分辨率不同也能逐像素对上。看完把当前帧和结论导出成一张 PNG，图头写明有没有被重采样过——以后翻出来看时，这一行是判断「能不能当像素证据」的唯一依据。

播放页有实际帧率、掉帧跳帧、缓冲和漂移纠偏的读数，都是量出来的。

视频库扫本机，隐藏目录也能扫到（要手动去系统设置里给「所有文件访问」权限）。导入过的片子、各自的偏移、角色、速度、标记都存在本地，不复制原文件；文件挪了位置可以重新定位。播放页支持长按快进、上下滑动调亮度和音量、双击、双指缩放。

不做的：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务端分析、PDF 报告、自动判异常。这些交给别的工具，这里只留下主观判断要用的东西。

不声明 `INTERNET` 权限，所以它不联网、不上传、没有分析后端。

## 装到手机

到 [Releases](../../releases) 下 `app-arm64-v8a-perf.apk`，点开安装。仓库是私有的，手机浏览器得先登录 GitHub。包用 debug 证书签名，只够自用，换签名要卸载重装。

## 构建

需要 JDK 17 和 Android SDK。

```bash
./gradlew assemblePerf -PtargetAbi=arm64-v8a    # 日常装机：非 debuggable、不混淆，性能读数与崩溃栈都可用
./gradlew assembleRelease -PtargetAbi=arm64-v8a # 分发：R8 混淆瘦身，但栈要配 mapping.txt 才读得懂
./gradlew testDebugUnitTest                     # 单元测试
```

产物在 `app/build/outputs/apk/{perf,release}/`。不传 `targetAbi` 会出全部 ABI 加一个通用包。

`.github/workflows/ci.yml`：push 到 main 跑文档一致性与全量单测；手动 dispatch 出包并挂到 Releases。

## 已知限制

杜比视界视频的缩略图抓帧受限。部分 MPEG-TS 流（PMT 里没有 `0xB0` 描述符）的轨道信息读不全。

## 许可

GPL-3.0，全文见 [LICENSE](LICENSE)。这个选择不是随手挑的：随包分发的 `nextlib-media3ext` 和 `nextlib-mediainfo` 本身就是 GPL-3.0，整个 APK 作为结合作品必须按 GPL 分发。

用到的其他库：Media3 ExoPlayer（每路一个播放器）、Jetpack Compose Material 3、FFmpeg 扩展渲染器（硬解被拒时软解兜底、ASS 字幕）、MediaInfo（读容器与抽帧）。版本统一写在 `gradle/libs.versions.toml`。

开发者约束与验证要求见 `AGENTS.md` 和 `docs/rules-*.md`。
