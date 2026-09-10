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
// `~/.gradle/caches/build-cache-1`，**旧条目永不自动淘汰**——开发期每改一次代码、
// 每换一次依赖、每次 `--rerun-tasks` 都写入新键，磁盘只增不减
// （实测 1719 文件 / 840MB，其中 3 天前的 954 个条目已不可能再命中）。
// 默认 7 天，这里显式写明，靠 Gradle 自带的按天清理而非手工 rm。
buildCache {
    local {
        removeUnusedEntriesAfterDays = 7
    }
}
