# 交接：杜比视界 TS 修复已完成，未实施项与后续方向 2026-09-21

> **状态：本轮已交付并真机验证通过，改动已提交（未推送）。**
> 提交数不在此写死（文档自身的提交就会改变它），以 `git log --oneline 07bfa0d..HEAD` 为准。
> 本文件给下一个会话用：做过什么、为什么这么做、还剩什么、下一步怎么走。
> 根规则 `AGENTS.md`、`docs/rules-playback.md`、`docs/design-log.md` 已同步，正常读它们即可。

## 〇、新会话怎么开头（直接抄这段）

把下面这句连同文件路径发给新会话即可：

> 读 `docs/plans/2026-09-21-handoff-dolby-vision-ts.md`，按它接手。
> 本轮已完成杜比视界 TS 修复，我要继续做 **TS 缩略图**（该文件 §四.1）。
> 开工前先按全局规则 §3.5 走需求确认闸门。

**不要**让新会话做这几件事（都已被证伪或有更省的替代，理由见 §五）：
重试 `MediaParserExtractorAdapter`、恢复 `DolbyVisionFormatRewriter`、
在没补 `onPlayerError` 读数前就改缩略图代码。

**新会话必须先读的三份材料**（都很短）：
1. 本文件——本轮全貌与未实施项；
2. `AGENTS.md` §5「环境与前置约束」——无 adb、内存吃紧、`source /etc/profile.d/android-env.sh`；
3. `docs/rules-playback.md`「播放与同步」段的杜比视界两条判据（含禁项）。

**接手时若要动 `media/ts/` 三个文件**：先读本文件 §三 与 `docs/design-log.md` 末节，
那个 fork 逐字对齐 media3 1.11.1，只许三处逻辑改动，**另有一类必需的注解适配**
（7 处 checkerframework 注解换 `@Nullable`，因 `checker-qual` 不在编译类路径上），见规则。

## 一、一句话现状

用户的 `.ts` 杜比视界偏绿 + media3 1.11 爆音**两个问题都已修好并经真机确认**，
改动全部落在本地 `feature/theme-settings` 分支（**无远端**，未推送）。
领先 `main` 多少以 `git rev-list --count main..HEAD` 为准（同样会被文档提交改变）。

## 二、本轮交付内容（已提交；真机验证情况见右列）

| 提交 | 内容 | 真机验证 |
|---|---|---|
| `1c52bfb` | 容器后缀扩展（flv/ogv/3gp/3g2/f4v/vob/mpv/m2p） | 未单独验证（纯准入白名单，有单测） |
| `36f61b6` | TS 的 PMT 描述符探针 `TsDolbyVisionProbe` | 日志 `dv:probe profile=5 level=6 via=b0` |
| `65f626a` | **核心**：`media/ts/` 自建解析链修偏绿 + 进度条 | TS 颜色正常、进度条可拖 |
| `5695691` | 缩略图改双路径（系统优先 + ExoPlayer 兜底） | 普通视频正常；**TS 仍无图** |
| `ad2d7f2` | 自动播放移到 setMediaItem 之后 + 解码名显示 | 未单独验证 |
| `575dae2` | 文档与检查脚本同步 | 文档门 38 项通过 |
| `eac1f5e` | 爆音修复（关 `setEnableAudioOutputPlaybackParameters`）+ media3 1.11.1 | 爆音消失 |
| `6e83d07` | `AGENTS.md` §9 补两个已知缺口 | 文档门 38 项通过 |
| `7842cc5` | 本交接文档 | — |

全量单测 479 个 / 0 失败 / 0 错误（**实测记录，非当前可复读取数**：交付轮之后再跑过
增量构建，`app/build/test-results/` 已被覆盖，现在只剩
`DolbyVisionExtractorWiringTest` 的 4 个；要复核请重跑 `./gradlew testDebugUnitTest`）。
真机日志已被交付轮的 `--rerun-tasks` 清掉（`/tmp/guanlan-logs/` 只剩 09-20 的 8 份）。
APK 产物仍在：`app/build/outputs/apk/perf/app-arm64-v8a-perf.apk`（53,463,579 B，09-21 12:03）。

## 三、两条根因（复述，便于接着推理）

**偏绿 = 容器解析层，不是解码器层**。media3 `H265Reader.SampleReader.isVclBodyNalUnit(int)`
是 `nalUnitType < 32 || nalUnitType == 40`，杜比 RPU（NAL 62）与增强层（NAL 63）既不算
画面体也不算前缀 → 被排除在样本之外。**1.8.1 与 1.11.1 这段代码逐字节相同**，所以升级治不了。
真机铁证：mime / codecs / 解码器三者全对齐后照样偏绿，唯一残留差异是色彩未设。

**爆音 = media3 升级带来的行为变化**。项目音频代码与 1.8.1 时代逐字节相同（只差包名）。
1.11.x 里 `setEnableAudioTrackPlaybackParams` 废弃并改名为
`setEnableAudioOutputPlaybackParameters`，音频管线同期被重做 → 同一个开关两代行为不同。

## 四、未实施项（本次交接的重点）

### 1. MPEG-TS 缩略图仍为 null（用户已同意暂缓）

现状读数：`thumb:null seg=.../Dolby OnOff.ts ready=false stage=init`。
`VideoThumbnailReader.readWithExoPlayer` 的 `stage` 停在 `init`，含义是**连
`onVideoSizeChanged` 都没回调**（`stage` 取值：`init` → `size=WxH` → `frame` → `fail:...`）。
调用链：`read()` = `readWithRetriever() ?: readWithExoPlayer()`；TS 走 Retriever 返回 null，
所以卡在 ExoPlayer 这条兜底路上。

**⚠ 以下三条都是待验证假设，不是结论。** 已知的反向证据：旧日志里官方 `TsExtractor`
**能**建出该 TS 的视频轨（`dv:extractor ... chosen=TsExtractor`），本轮
`DolbyVisionExtractorWiringTest` 的对照断言也显示官方 `DefaultExtractorsFactory` 对同一段
DV 字节仍报 `video/hevc` —— **报得出 mime 就说明轨道建出来了**。所以「解析器认不出 TS」
这个方向与已知证据冲突，先别照它改（这条正是被证伪过的解释，记在这里防止重走）。

按成本从低到高，**先取证据再改代码**：

1. **补读数（最小改动，先做这个）**：`readWithExoPlayer` 只挂了 `onVideoSizeChanged`，
   没有 `onPlayerError` / `onPlaybackStateChanged`。加上这两个回调，下一次真机日志就能区分：
   - `onPlayerError` 有值 → 解析或解码真的失败，看错误码；
   - `STATE_READY` 到了但 `onVideoSizeChanged` 没来 → 轨道建出但**尺寸回调缺失**
     （注意代码里先 `setVideoSurface(null)`，这可能抑制 `onVideoSizeChanged`，
     本轮未验证过这一点，是个具体的怀疑点）；
   - 连 `STATE_READY` 都没到 → 卡在 prepare，方向才回到解析器。
2. 若证据指向「轨道建出但拿不到尺寸」：试**先挂 `ImageReader.surface` 再等尺寸**
   （即不依赖 `onVideoSizeChanged`，改用 `Player.getVideoSize()` 轮询/在 `STATE_READY` 时读），
   或用固定尺寸 `ImageReader` 让帧先出来再裁。
3. 若证据指向「mime 是 hevc 导致 DV 内容出帧失败」：给缩略图播放器挂上我们的
   `DolbyVisionExtractorsFactory` + `videoRenderersFactory(..., dolbyVisionHint = true)`，
   让 mime 与解码器都对。**这是有理由的假设，但优先级低于第 1 步取证**——先知道卡在哪，
   再决定挂什么。
4. 兜底方向（成本高，需先与用户确认）：绕开 ExoPlayer，用 `TsDolbyVisionProbe` 已有的
   PMT 解析能力定位首个关键帧后手动喂解码器。

### 2. 只有 registration 描述符、没有 `0xB0` 的流

规范里 profile/level 只写在 `0xB0`（DOVI Video Stream Descriptor）里。若某流只有
`0x05` + `"DOVI"`，读不到 profile/level → 构造不出 `DolbyVisionConfig` → 仍按 HEVC 处理，
靠 `dolbyVisionHintFor()` 把 DV 解码器排前来兜底。
用户样本命中 `0xB0`，不受影响；**这是已知限制，不是缺陷**，除非遇到实际样本。

### 3. 本轮有两项改动未单独真机复验

- `ad2d7f2` 的自动播放时序（`isPlaying = true` 移位）与解码名显示：与其它改动同包验证
  通过，但没有针对「一进页面就几路一起出声」这个旧症状的专项复验。
- `1c52bfb` 的容器后缀扩展：只有单测，没有真实 flv/3gp 等文件试播放。
  风险低（纯准入白名单，ExoPlayer 官方 extractor 清单已逐个核对）。

### 4. 工作区状态与未跟踪文件

`git status --short` 只剩一个未跟踪文件：
`icon_explorations_8_named_design_languages.html`（25,662 B，mtime 09-18 13:25）。
它是**上一轮图标设计探索的遗留产物，不属于本次杜比视界/爆音修复**，从未提交过。
本轮**没有**处理它（未删、未加、未提交）。若用户要清理仓库，需单独确认它的去留。

### 5. 提交尚未推送

`git remote -v` **为空**，本仓库没有配置远端。分支 `feature/theme-settings` 领先
本轮产出见上表（`eac1f5e` 音频、`1c52bfb` 容器、`36f61b6` 探针、
`65f626a` 解析链、`5695691` 缩略图、`ad2d7f2` 播放时序、`575dae2`/`6e83d07`/`7842cc5` 文档）。
若用户要推送，需先确认远端地址与推送授权（全局规则 §10）。

## 五、后续方向（若用户要继续）

优先级建议：

1. **TS 缩略图**——先按 §四.1 的第 1 步补 `onPlayerError`/`onPlaybackStateChanged`
   读数取证，再决定改什么；第 3 步（挂 `DolbyVisionExtractorsFactory`）是候选方案之一，
   但**不是已确认结论**——旧日志显示官方 `TsExtractor` 能建出该 TS 的视频轨。
2. **HDR / 杜比视界的显示正确性**——本轮只保证「Format 标对、解码器选对」，
   HDR 元数据到屏幕的链路（`SurfaceView` 的 HDR 模式切换、`hdrStaticInfo` 是否下发）
   没有真机比色验证。若用户报「颜色对但亮度/对比不对」，从这条查。
3. **清理 `/tmp/guanlan-logs/`**——8 份 09-20 的真机日志还在（用户历史交付物），
   09-21 那份已被构建清理掉。需要长期留存的话建议移进仓库或用户指定目录。

**不建议做**：再试 `MediaParserExtractorAdapter`（已证伪两次：对偏绿无效，且让 TS 时长回归
未知）、恢复 `DolbyVisionFormatRewriter`（已删，规则里已列为禁项并进了检查脚本黑名单）。

## 六、复现与验证的现成材料

- **测试资源**：`app/src/test/resources/ts/plain_hevc.ts.gz`（ffmpeg 原样）与
  `dovi_profile5.ts.gz`（在 PMT 的 HEVC registration 后追加 `0xB0` 并重算 CRC32），
  各 11KB。解压后可直接喂给解析器写新测试。
- **关键测试**：`DolbyVisionExtractorWiringTest`（端到端接线门，含官方工厂对照组）、
  `DolbyVisionH265ReaderTest`（用真实 libx265 的 VPS/SPS/PPS，判据是**差值**）、
  `TsDolbyVisionProbeTest`（6 个）。
- **本机 ffmpeg 含 libx265**，可离线造 HEVC/TS 测试流，不必依赖真机往返。
- **构造测试 TS 的两个坑**（detail 见 `docs/design-log.md` 末节）：
  media3 的 `SectionReader` 用 `Util.crc32(...) != 0` 校验，CRC 不对**整段 section 被丢弃**
  （症状是「一条轨道都建不出来」，极易误判成解析器有 bug）；第二字节必须带
  `section_syntax_indicator=1`（`0xB0`）。
- **驱动 `BundledExtractorsAdapter` 必须复刻 Loader 对 `RESULT_SEEK` 的语义**（重开数据源
  再 init）；自己 seek 会死循环（实测 1998 次）。

## 七、给下一个会话的环境提醒

- 每个新 shell 先 `source /etc/profile.d/android-env.sh`，否则 Gradle 报「SDK location not found」。
- 本机 1.9G 内存 + 4G swap。**不要并发跑两个 Gradle 命令**；一次调用只跑一个
  `--rerun-tasks` 任务。构建输出**先重定向到文件再 grep**，别为读报错重跑构建。
- 本机无 adb / 无设备，真机验证只有「用户手动装 APK」这一条回路，先跑单测与源码门再请用户装包。
- 改完 `AGENTS.md` 或下沉规则跑 `bash tools/agents_doc_check.sh`（当前 38 项通过）。
- **不要用 APK MD5 / 文件大小判新旧**，dex 里 grep 类名才准。
