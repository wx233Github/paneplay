# 构建说明

## 前置环境

- JDK 17、Android SDK（platform-35 + build-tools 34.0.0 + platform-tools）
- SDK 路径：`/opt/android-sdk`，环境变量见 `/etc/profile.d/android-env.sh`
- 内存不足 2G 时：确认已启用 swap（`swapon --show`），且 `gradle.properties` 保留低内存限制（Gradle daemon 1024m / Kotlin daemon 768m），构建加 `--max-workers=2`

## 日常真机迭代

使用快速 ARM64 包，跳过 R8 和资源压缩：

```bash
./gradlew --max-workers=2 \
  -PtargetAbi=arm64-v8a :app:assembleQuick
```

产物：

```text
app/build/outputs/apk/quick/app-arm64-v8a-quick.apk
```

## 交付分发

交付前再构建压缩 Release 包：

```bash
./gradlew --max-workers=2 \
  -PtargetAbi=arm64-v8a :app:assembleRelease
```

Release 产物：

```text
app/build/outputs/apk/release/app-arm64-v8a-release.apk
```

`targetAbi` 可替换为 `armeabi-v7a`、`x86` 或 `x86_64`。不传该参数时，构建全部 ABI 和通用包，适合最终分发，不适合日常迭代。

## 单元测试

```bash
./gradlew --max-workers=2 :app:testQuickUnitTest
```

约 149 项 JVM 测试，覆盖关键路径、边界与错误路径。
