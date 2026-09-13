# 构建说明

> **日常构建 / 单测的权威说明与取舍理由在 [`AGENTS.md`](AGENTS.md#构建与测试)**，本文件只做速查。两处冲突时以 AGENTS.md 为准。

## 前置环境

- JDK 17、Android SDK（已装 `platforms/android-35`、`android-36`、`build-tools/34.0.0`、`35.0.0`、`platform-tools`）
- 项目 `compileSdk = 36` / `targetSdk = 35` / `minSdk = 29`
- SDK 路径 `/opt/android-sdk`，环境变量见 `/etc/profile.d/android-env.sh`（**新终端需 `source` 它**，否则报 `SDK location not found`）
- 内存：本机 1.9G，`gradle.properties` 已限 Gradle daemon 1024m / Kotlin daemon 768m，**构建命令一律加 `--max-workers=2`**

> `--max-workers=2` 只限制 **Gradle 同时执行的任务数**，不是通用的「并发上限」。但**不要同时跑两个 Gradle 命令**（两个 daemon 叠加会 OOM）。
> 构建后若 `free -h` 看着紧张，先 `./gradlew --stop && pkill -f KotlinCompileDaemon`——实测能追回 800MB+ 常驻与 2.4GB swap。

## 日常真机迭代（默认）

```bash
./gradlew assemblePerf -PtargetAbi=arm64-v8a --max-workers=2
```

产物 `app/build/outputs/apk/perf/app-arm64-v8a-perf.apk`。

非 debuggable（走 release 的 AOT 路径 + baseline profile，界面不慢）+ 不混淆（类名保留，`hot` 行与栈追踪可用）。**只有确需 debuggable 时才用 `assembleQuick`。**

## 交付分发

```bash
./gradlew assembleRelease -PtargetAbi=arm64-v8a --max-workers=2
```

产物 `app/build/outputs/apk/release/app-arm64-v8a-release.apk`。R8 会重命名类，追不了栈。

`targetAbi` 可替换为 `armeabi-v7a`、`x86`、`x86_64`；不传则构建全部 ABI + 通用包（仅用于最终分发）。

> 告知 APK 可下载前必须 `--rerun-tasks` 强制全量重建，再**反查产物真的含新代码**（非混淆包：`unzip` 出 `classes*.dex` 后 `grep -la "<新符号>"`；release 包查 `mapping.txt`）。
> 🚫 **不要用 APK 的 MD5/文件大小判断新旧**——实测同一源码连跑两次，APK 摘要不同而内部三个 dex 逐字节一致，差异只来自打包时间戳与签名块。

## 单元测试

```bash
./gradlew testDebugUnitTest --max-workers=2
```

当前 **300 项**（含 1 项刻意 `@Ignore` 的已知缺陷记录）。

> 🚫 **不要再跑 `testQuickUnitTest`（已废弃）**：`testDebugUnitTest` 是它的严格超集且耗时几乎相同（都卡在编译那 ~30s）。

## 离线出图（无需真机）

```bash
./gradlew testDebugUnitTest --tests "*PreviewRenderTest*" --max-workers=2 -Proborazzi.test.record=true
```

出图在 `app/build/roborazzi/`。⚠ 必须用 **debug** 变体（只有它带 `ui-test-manifest` 的 `ComponentActivity`）。
