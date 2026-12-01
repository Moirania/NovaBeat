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

rootProject.name = "NovaBeat"

// 第一阶段：单模块工程，包边界已按 core / ui / service 隔离。
// 播放服务与数据源接入时再拆分为独立 Gradle 模块，避免一次引入过多构建复杂度。
include(":app")
