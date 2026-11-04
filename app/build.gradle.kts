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
    namespace = "com.guanlan.compare"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.guanlan.compare"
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
        // 构建时刻：**只在显式传入时才有值**（`-PbuildStamp="$(date +'%m-%d %H:%M')"`）。
        // 为什么要它：上面两个字段随提交固定，未提交的重复出包看起来完全一样 ——
        // 当初加内部版本号就是为了「分清装的是哪个包」（旧会话 session-ca92f34f 起因），
        // 只认提交号等于把这个目的丢了。
        // 为什么默认空：写死的时刻会让 Gradle 配置缓存每次失效（构建慢几十秒）。
        // 交付包本来就整包重建，多这一次失效无所谓；日常构建不传 ⇒ 缓存照旧命中。
        val buildStamp = providers.gradleProperty("buildStamp").getOrElse("")
        buildConfigField("String", "BUILD_STAMP", "\"$buildStamp\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    buildTypes {
        release {
            // Generate a locally installable, size-optimized preview build.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("quick") {
            // Fast local/device iteration: keep debug symbols and skip R8/resource shrinking.
            initWith(getByName("debug"))
            signingConfig = signingConfigs.getByName("debug")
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
            signingConfig = signingConfigs.getByName("debug")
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
