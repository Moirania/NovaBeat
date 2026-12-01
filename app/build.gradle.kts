plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.novabeat.music"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.novabeat.music"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "26.5.0"

        testInstrumentationRunner = "androidx.test.junit.runner.AndroidJUnitRunner"
    }

    // 固定 debug 签名：GitHub Actions 每次都是新机器，默认 debug.keystore 会重新生成，
    // 签名不一致会导致「无法覆盖安装」。从 26.4.0 起所有包都用仓库内这一把钥匙。
    // 注意：仅用于 debug/自测分发，切勿用于正式发布。
    signingConfigs {
        create("fixed") {
            storeFile = file("novabeat-debug.jks")
            storePassword = "novabeat123"
            keyAlias = "novabeat"
            keyPassword = "novabeat123"
        }
    }

    buildFeatures {
        // 旧的 View 页面已全部移除，ViewBinding 会为残留 XML 生成失效绑定类
        viewBinding = false
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("fixed") }
        release {
            signingConfig = signingConfigs.getByName("fixed")
            isMinifyEnabled = false
        }
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
            freeCompilerArgs.addAll(
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation("androidx.compose.animation:animation:1.7.6")
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended:1.7.6")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.coroutines.android)
    implementation(libs.exoplayer.common)
    implementation(libs.exoplayer.session)
    implementation(libs.exoplayer.core)
    implementation(libs.exoplayer.ui)
    implementation(libs.media3.datasource)
    implementation(libs.glide)
    implementation(libs.gson)
}
