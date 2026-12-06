# docs/rules-build.md

> 由根 `AGENTS.md` §5「构建与运行」下沉（按需读，不进常驻预算）。**构建、出包、真机交付前必读。**
> 同一事实只在一处写：本节改动后只改这里，根文件 §5 只留指针。

### 构建变体

| 变体 | debuggable | baseline.prof | R8 | 全量 | 增量 | 用途 |
|---|---|---|---|---|---|---|
| `perf` | **false** | 有 | 关 | ~8m30s | 未重测 | **日常开发 + 性能验证 + 追栈** |
| `quick` | **true** | 无 | 关 | 未重测 | 未重测 | 仅需 debuggable 时 |
| `release` | false | 有 | 开 | 未重测 | 未重测 | 分发 |

- **性能类结论一律以 `perf`/`release` 包为准**：`quick` 是 debuggable 构建，用它读 `frame ui=` 判卡顿会得到失真结论（曾据此追了多轮）。
- **交付包要带构建时刻**：`./gradlew assemblePerf -PtargetAbi=arm64-v8a --max-workers=1 -PbuildStamp="$(TZ='Asia/Shanghai' date +'%m-%d %H:%M')"`。时区固定 Asia/Shanghai（`generateBuildStamp` 与 CI 各自取同一个时区，不传时也不随构建机时区漂）。`GIT_HASH`/`GIT_TIME` 随提交固定，未提交的两次出包在关于页上一模一样（当初加内部版本号就是为了「分清装的是哪个包」，只认提交号等于丢了目的）。不要把它写成默认值（每次构建都变的字段会让 Gradle 配置缓存每次失效）；只在交付那一次传入，日常构建不传 ⇒ 缓存照旧。
- **不要用 APK MD5 判新旧**：同一源码连跑两次 `--rerun-tasks`，APK MD5 变而内部 dex 逐字节一致（差异只来自打包时间戳与签名块）。非混淆包解 dex 后 `grep -la "<本轮新类或方法名>" classes*.dex`；`release` 查 `app/build/outputs/mapping/release/mapping.txt`。设置→关于→版本也会带变体（如 `0.1.0 · perf`）。
- **交付轮**必须 `--rerun-tasks` 全量重建，再按上一条验证产物真含新代码（增量缓存可能跳过重编译产出旧包）。**中间轮次出包用增量即可**（只为自检/取证，不交用户），只有「要给用户装的那一轮」才全量。
- **验证按交付节点集中执行**（全局 §6）：改源码门时只跑该门（`--tests "*Wiring*"` 实测 3s），全量单测（实测 ~1 分钟，13 个 Robolectric 类占大头）与多档出图只在收尾轮做；反向实验**合并成一次调用**（多道门用多个 `--tests` 一并跑），禁止一道门一次 gradle。

### 签名与密钥

- **三个变体共用一把钥匙**：`app/build.gradle.kts` 读仓库根 `keystore.properties`（`storeFile`/`storePassword`/`keyAlias`/`keyPassword`），`perf`/`quick`/`release` 均签它；文件不存在时静默回退到机器自带的 debug key。
- **回退 debug key 的后果**：本机包与 CI 包变成两个不同签名 → **互不能覆盖安装，只能卸载重装（丟会话与设置）**。已踩过一次，故 CI 缺 secret 必须硬失败，不得静默回退。
- **明文钥匙不入库**：`keystore/*.jks` 与 `keystore.properties` 在 `.gitignore`；仓库里只放 `keystore/paneplay.jks.enc`（AES-256-CBC、pbkdf2 20 万轮）。不得提交明文 jks 或将口令写进任何入库文件。
- **新环境（或 CI）还原**：`KEYSTORE_PASS=<口令> bash tools/unseal-keystore.sh` → 解出 `keystore/paneplay.jks` 与 `keystore.properties`。CI 跑同一脚本，口令来自 Secret `KEYSTORE_PASS`。
- **口令保管**：GitHub Secret 不可读回，**不能当备份**；口令只存密码库。忘记口令不必轮换钥匙（明文钥匙与脚本可重新加密）。
- **指纹**：`apksigner verify --print-certs <apk>` 或 `keytool -list -v -keystore keystore/paneplay.jks`，当前 SHA-256 `AD:D8:58:41:14:D7:1D:EA:F7:43:73:2A:87:25:24:99:BC:34:92:91:11:5A:2B:B3:82:2D:D2:43:A2:84:ED:F5`。CI 出包后对一下这串，确认两边同钥匙。
- **轮换钥匙等于换应用身份**：已装包必须卸载重装，旧数据不迁移。非必要不换。

### 环境与前置约束

- **无 Lint / 格式检查命令**：本仓未接 ktlint/detekt/spotless，唯一自动检查是 `tools/agents_doc_check.sh`（文档-代码一致性）。
- **Kotlin 格式门**：`ktlint 1.5.0` + 仓库根 `.editorconfig`（规则取舍写在文件注释里：行宽/命名/注释排版/换行与逗号类规则一律关掉——它们会改动 token，把接线门的源码片段锚点打散）。本地跑法 `ktlint "app/src/**/*.kt" "*.gradle.kts"`；CI 同版本、同一命令。新增规则前先确认 49 个扫描门的 `hasSnippet` 不会因此失效。
- **磁盘与内存是会咬人的**：本机 `/` 只剩不到 1G 时，Robolectric 在 `/tmp` 建沙箱会 `No space left on device`，表现为大量图形测试同时红、worker 崩；而 worker 崩掉后遗留的 `app/build/test-results/binary` 会让**后续每一次**运行报 `Illegal Capacity`/`Index out of bounds` 这类无关错误。处置顺序：先 `rm -rf app/build/test-results app/build/tmp`（清毒化的结果文件）→ 再看 `df -h /`，不够就删 `app/build/intermediates`（可再生）→ 最后才怀疑代码。
- 项目路径见本仓库根；SDK 在 `/opt/android-sdk`（platform-37 + build-tools 34.0.0/35.0.0/36.0.0 + platform-tools）。**每个新 shell 先 `source /etc/profile.d/android-env.sh`**——不 source 时 Gradle 报「SDK location not found」（本机没有 `local.properties`）。
- **内存与构建**：本机 `nproc = 2`；内存 1.9G + 4GB swap。`gradle.properties` 现为 Gradle daemon **`-Xmx768m`**、Kotlin daemon **`-Xmx768m`**、**`org.gradle.parallel=false`**（2026-10-27 实测：1024m + 并行时 `assemblePerf --rerun-tasks` 的 D8 合并必 OOM；
  降到 768m + 关并行后，`--max-workers=1` 跑全量单测通过且结束仍有 1GB 空闲）。Kotlin daemon **不能**降到 512m：`compileDebugKotlin` 直接 `GC overhead limit exceeded`。
  并发纪律：**不要把两个 Gradle 命令并发跑**（daemon 叠加会 OOM）。判断够不够看 `available` 与 `SwapFree`、不看 `MemFree`；只剩两三百兆时先 `./gradlew --stop && pkill -f "KotlinCompile[D]aemon"`（模式里带方括号，否则 pkill 会把自己这条命令也杀掉；
  会连带杀掉其他会话在用的 daemon，只在确实需要时做）。
- **交付轮 `assemblePerf --rerun-tasks` 的 D8 合并装不进 768m**：2026-11-05 实测 `mergeDexPerf` 连续两次 `ERROR: D8: java.lang.OutOfMemoryError: Java heap space`（先停 daemon、腾到 1.1G available 后同样复发），改 `-Dorg.gradle.jvmargs="-Xmx1400m -Dfile.encoding=UTF-8"` 后 7m1s 通过（`arm64-v8a` 单 ABI、`--max-workers=1`、`parallel=false`）。
  日常增量仍用 768m，只有全量出包这一轮临时抬堆；**单测工作 JVM 单独设 1g**（`app/build.gradle.kts` 的 `maxHeapSize`，Gradle 默认 512m 装不下 Robolectric NATIVE 图形那批），可用 `-PunitTestMaxHeap=…` 覆盖。
  单测 worker 若中途崩掉，`app/build/test-results/binary` 会留下半截文件，下一次运行报 `Illegal Capacity` / `Index out of bounds` 这类与源码无关的错——先 `rm -rf app/build/test-results` 再跑，别追源码。
- **交付构建放进 `systemd-run --scope`**（用户 2026-11-05 指定）：`dsh-web.service` 没有 `MemoryMax`，全局 OOM 时内核会在会话与构建之间挑一个。scope 只解决「越界只杀构建、会话活着」，**不解决内存不足**：2026-11-06 实测两次 `-Xmx1400m` 的 scope 构建都在 `mergeExtDexPerf` 被全局 OOM 杀掉（`task_memcg=…scope`、`anon-rss` 885MB，本机 available 仅 ~350MB）。
  同一条路能出包的实际参数：**`-Pkotlin.compiler.execution.strategy=in-process`**（省掉第二个 JVM，Kotlin 编译在 Gradle daemon 堆里跑）+ `-Xmx1300m -XX:MaxMetaspaceSize=420m` + `--max-workers=1` + `systemd-run --scope -p MemoryMax=1900M -p MemorySwapMax=3G`，8m56s 通过；
  此前那一轮 `-Xmx1400m` 且 Kotlin 走独立 daemon 时被 OOM。`-p OOMScoreAdjust=` 在本机 systemd 255 上报 `Unknown assignment`，要在命令里自己 `echo 1000 > /proc/self/oom_score_adj`（那会让构建成为全局 OOM 的首选牺牲者，只在会话比构建更值钱时用）。
- **一次 Gradle 调用只跑一个 `--rerun-tasks` 任务**：两个一起会在 `compilePerfKotlin` 抛 `OutOfMemoryError: Java heap space`，报错形态是「Compilation error. See log for more details」，需 `2>&1 | grep -E "^e: "` 才看得到真实原因。**输出先重定向到文件再反复 grep，不要为读报错重跑构建**。
- 涉及真机验证的改动，VPS 上没有 adb/设备，只有用户手动安装 APK 这一条回路——每一轮未经验证的断言都要花掉一次完整往返，所以先跑单测/源码门、再用运行日志取证，最后才请用户装包。

## 权限与服务清单

从 `AGENTS.md` 下沉（2026-12-02）。manifest 一改就对照本节，别凭记忆。

**权限**：`app/src/main/AndroidManifest.xml` 有 8 个 `<uses-permission>` 元素 = 7 条真权限 + 1 条移除指令。

| 权限 | 说明 |
|---|---|
| `READ_MEDIA_VIDEO` / `READ_MEDIA_VISUAL_USER_SELECTED` | 读视频（后者是「仅选中的照片/视频」档） |
| `READ_EXTERNAL_STORAGE` | 仅 `maxSdkVersion=32` |
| `MANAGE_EXTERNAL_STORAGE` | 唯一宽权限；隐藏目录在 MediaStore 查询里看不到，只能直接遍历文件系统（`media/library/AllFilesAccess.kt`），入口在系统设置的「所有文件访问」页 |
| `POST_NOTIFICATIONS` | 后台播放通知 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 前台播放服务 |
| `INTERNET` | 检查更新：仅访问 GitHub Releases API 与下载 APK |
| `REQUEST_INSTALL_PACKAGES` | 下载更新后拉起系统安装器 |

`ACCESS_NETWORK_STATE` 以 `tools:node="remove"` **显式移除**（media3 会带进来，这里刻意挡掉）。

`WAKE_LOCK` **不在本仓 manifest 声明**，由 media3-session 合并带入；后台播放 `setWakeMode(C.WAKE_MODE_LOCAL)` 依赖它，刻意保留。故 APK 的合并清单为 9 条 = 上述 7 条 + `WAKE_LOCK` + androidx 自动生成的 `com.paneplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（自授权、无新增能力，源码里 0 处声明）。

**服务**两个：`PlaybackService`（`foregroundServiceType="mediaPlayback"`、`exported=false`）与 `ThumbnailService`（`process=":thumb"`，缩略图独立进程）。

**联网仅用于检查更新**：`INTERNET` 只访问 GitHub Releases API（GET `/repos/wx233Github/paneplay/releases`）与下载更新 APK，不上传任何用户/播放数据、无分析后端。`REQUEST_INSTALL_PACKAGES` 只用于拉起系统安装器（依赖同签名覆盖升级）。除此之外禁新增联网依赖，加前先确认权限合并结果。
