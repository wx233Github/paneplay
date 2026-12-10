import java.util.Properties
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

val allAbis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
val targetAbi = providers.gradleProperty("targetAbi").orNull
val selectedAbis = targetAbi?.let { listOf(it) } ?: allAbis

android {
    namespace = "com.paneplay"
    compileSdk = 37
    // Compose 1.13（foundation/ui）要求编译期 API 37.1；只抬编译期，targetSdk 不动。
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.paneplay"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // 内部版本号：git 短提交 + 提交时间。用来区分「装的是哪个包」——
        // 之前靠包时间戳推断，来回折腾了三轮。两者都随提交稳定，不会每次构建都变
        // （不写构建时刻：那会让配置缓存每次失效、且同一提交出现多个"版本"）。
        val gitHash = providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput.asText.map { it.trim() }.getOrElse("")
        val gitTime = providers.exec {
            commandLine("git", "log", "-1", "--format=%cd", "--date=format:%m-%d %H:%M")
            isIgnoreExitValue = true
        }.standardOutput.asText.map { it.trim() }.getOrElse("")
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        buildConfigField("String", "GIT_TIME", "\"$gitTime\"")
        // 构建时刻：显式传入优先（`-PbuildStamp="$(date +'%m-%d %H:%M')"`），否则取构建此刻。
        // 为什么要它：上面两个字段随提交固定，未提交的重复出包看起来完全一样 ——
        // 当初加内部版本号就是为了「分清装的是哪个包」（旧会话 session-ca92f34f 起因），
        // 只认提交号等于把这个目的丢了。
        // 构建时刻**不放在 BuildConfig**：配置缓存会把配置阶段算出来的值冻住，同一个会话里
        // 后续构建仍显示第一次算的时刻（实测 04:57 出的包写着 03:14）。改为每次构建由
        // `generateBuildStamp` 现写一份资源字符串（见文件末尾），执行阶段跑、强制非最新。

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main") {
        // 构建时刻的生成目录（`generateBuildStamp` 每次构建重写，见文件末尾）
        // AGP 不接受 Provider，只能给静态路径（任务依赖由末尾的 preBuild dependsOn 提供）
        res.srcDir(File(layout.buildDirectory.get().asFile, "generated/buildStampRes"))
        // 更新日志：打包时把仓库根 CHANGELOG.md 复制进 assets（见文件末尾 syncChangelogAsset）
        assets.srcDir(File(layout.buildDirectory.get().asFile, "generated/changelogAssets"))
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*selectedAbis.toTypedArray())
            isUniversalApk = targetAbi == null
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    // 签名材料：本地读根目录 keystore.properties（.gitignore 掉），CI 由 workflow 从 Secret 还原同名文件。
    // 找不到就回退到机器自带的 debug key——那样本机与 CI 出的包签名不同、互不覆盖安装，
    // 所以**要分发或要互装的包必须带这份文件**。
    val signPropsFile = rootProject.file("keystore.properties")
    val hasSigning = signPropsFile.exists()
    if (hasSigning) {
        val props = Properties().apply { signPropsFile.inputStream().use { load(it) } }
        signingConfigs {
            create("paneplay") {
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }
    val signing = if (hasSigning) signingConfigs.getByName("paneplay") else signingConfigs.getByName("debug")

    buildTypes {
        release {
            // Generate a locally installable, size-optimized preview build.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signing
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("quick") {
            // Fast local/device iteration: keep debug symbols and skip R8/resource shrinking.
            initWith(getByName("debug"))
            signingConfig = signing
            matchingFallbacks += listOf("debug")
        }
        create("perf") {
            // 性能验证专用：**非 debuggable**（走与 release 相同的 AOT 路径，界面不再慢 2~4 倍）
            // + **不混淆不收缩**（类名保留，MainThreadSampler 的 `hot` 行与栈追踪可用）。
            // 用途：真机验流畅度 / 抓热点。debuggable 包的性能读数完全失真（见 AGENTS.md），
            // 而 release 包经 R8 改名后追不了栈；两者之间的空档由这个变体填。
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signing
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// 临时：Compose 编译器稳定性/重组可跳过性报告（诊断用，测定后移除）
composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.material.kolor)
    // 液态玻璃（工具栏）：Compose 库，Android 变体字节码只引用 androidx.compose.*，
    // 其 org.jetbrains.compose.* 依赖会 redirect 到 AndroidX（已核 .module 与 AAR 字节码）
    implementation(libs.backdrop)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.inspector.frame)
    // 视频信息面板要读轨道信息（编解码器/帧率/码率）；与 inspector-frame（取帧）是两个构件
    implementation(libs.media3.inspector)
    // 单视频播放页的滤镜走官方 Effect/VideoGraph 管线（零 native、不引 FFmpeg）
    implementation(libs.media3.effect)
    // FFmpeg 扩展渲染器：硬解拒绝时的软解兜底（10bit H.264 High10 这类 NO_EXCEEDS_CAPABILITIES），
    // 附带 libass 渲染的内嵌 ASS 字幕。只覆写 buildVideoRenderers，字幕渲染器仍用 media3 原生那条。
    // 许可 GPL-3.0（上游 pom 声明），交付说明需注明；arm64 单 ABI 约 +10.2 MB native。
    implementation(libs.nextlib.media3ext)
    // 缩略图读取：FFmpeg(MediaInfo) 软解抽帧，解决 4K 10bit / MPEG-TS / 杜比视界这类
    // MediaMetadataRetriever 读不出视频轨的容器（之前只能落 :thumb 自然播放采样，易超时无图）。
    // 与 media3ext 同版本（1.11.1-0.18.0）。许可同样 GPL-3.0，交付说明一并注明。
    implementation(libs.nextlib.mediainfo)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}


/**
 * 构建时刻：每次构建现写一份字符串资源。
 *
 * 为什么不放 `buildConfigField`：配置缓存会把配置阶段算出的值冻住 —— 同一会话里第二次构建
 * 仍显示第一次的时刻（2026-11-16 实测：04:57 出的包写着 03:14），版本行就失去「分清哪个包」的意义。
 * 资源文件在执行阶段由这里写，`upToDateWhen { false }` 保证每次构建都重算；
 * 代价是资源合并每次都要跑（几十秒量级），与整包重建相比可忽略。
 */
val generateBuildStamp = tasks.register("generateBuildStamp") {
    val outDir = layout.buildDirectory.dir("generated/buildStampRes")
    val override = providers.gradleProperty("buildStamp")
    outputs.dir(outDir)
    outputs.upToDateWhen { false }
    doLast {
        val stamp = override.orNull
            ?: LocalDateTime.now(ZoneId.of("Asia/Shanghai")).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
        val file = outDir.get().file("values/build_stamp.xml").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="build_stamp" translatable="false">$stamp</string>
</resources>
""",
        )
    }
}

tasks.named("preBuild") { dependsOn(generateBuildStamp) }

// 单测工作 JVM 的堆：Gradle 默认 512m，Robolectric NATIVE 图形 + 189 个测试类装不下
//（本机实测 Java heap space，且失败后遗留的 results/binary 会毒化下一次运行）。
// 本机内存只有 2G，默认给 1g，可用 -PunitTestMaxHeap=… 覆盖（CI 可放大）。
tasks.withType<Test>().configureEach {
    maxHeapSize = providers.gradleProperty("unitTestMaxHeap").getOrElse("1g")
}

/**
 * 更新日志进 APK：把仓库根 `CHANGELOG.md` 同步到 assets，供「关于 → 更新日志」读。
 * 用 Sync 保证改了就更新、删了就清掉；`preBuild` 依赖它，打包前一定跑过。
 */
val syncChangelogAsset = tasks.register<Sync>("syncChangelogAsset") {
    from(rootProject.file("CHANGELOG.md"))
    into(layout.buildDirectory.dir("generated/changelogAssets"))
}

tasks.named("preBuild") { dependsOn(syncChangelogAsset) }
