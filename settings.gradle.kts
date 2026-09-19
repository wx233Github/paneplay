pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "VideoCompare"
include(":app")

// 构建缓存的清理策略：`org.gradle.caching=true` 会把每个任务输出按输入哈希存进
// `~/.gradle/caches/build-cache-1`，旧条目不淘汰会只增不减（曾实测 1719 文件 / 840MB，
// 其中 3 天前的 954 个条目已不可能再命中）。
//
// ⚠ Gradle 9 迁移：`buildCache { local { removeUnusedEntriesAfterDays = N } }` 已删除
// （Gradle 9.0 breaking change），该设置移到 `caches { buildCache { … } }`。
// 这里**不再自定义**——Gradle 9 对 build cache 未使用条目的默认保留期就是 7 天
// （官方 directory_layout 文档：Default retention for unused build cache entries is 7 days），
// 与本项目原先手写的值一致，删掉即等价，少一处需要跟着版本迁移的配置。

