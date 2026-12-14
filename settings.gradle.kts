pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        // 默认源不可达时的回退镜像（仅解析插件与依赖，不改变应用代码）
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }  // NewPipeExtractor（NeriPlayer 同款）
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
    }
}
rootProject.name = "NovaBeat"
include(":app")
