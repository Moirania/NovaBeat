# Compose 接入说明（需先做工具链决策）

本目录新增的 `samples/compose/theme/`、`samples/compose/screens/`、`samples/compose/navigation/` 是 **Compose M3 参考实现**。
在把这些文件接入构建之前，必须先解决版本兼容问题 —— 两个技能包都要求「按当前官方发布说明核实依赖版本，不得凭记忆硬编码」，因此这里不直接改动 `build.gradle.kts` / `libs.versions.toml`。

## 当前工具链

```
AGP 8.13.0 · Kotlin 2.1.0 · compileSdk 36 · minSdk 24
com.google.android.material:material 1.13.0（View 组件）
```

## 官方版本信息（检索于 2026-12-01，落地前请复核发布页）

- Compose BOM `2026.11.01` 为稳定版，核心模块 1.13；**要求 Kotlin 2.2+、compileSdk 37.1**。[citation:3]
- Compose BOM `2026.08.00`（核心 1.12）**要求 AGP ≥ 9.1.2、compileSdk 37**。[citation:4]
- `androidx.compose.material3:material3-*:1.5.0` 系列中，TopAppBar、Slider、Carousel 等已转为稳定 API，但 `MaterialShapes`、`LoadingIndicator` 等仍为实验 API。[citation:5]

也就是说：**最新 BOM 与仓库现有 Kotlin 2.1.0 / AGP 8.13.0 / compileSdk 36 不兼容**，直接加依赖会构建失败。

## 两条可选路径（需你决策）

**A. 保守路径（推荐先做）**
查官方 BOM 映射表，选一个与 `Kotlin 2.1.0 + AGP 8.13 + compileSdk 36` 兼容的 BOM，只加最小依赖集，不动工具链：

```kotlin
// app/build.gradle.kts
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)   // 版本与 kotlin 对齐
}
android {
    buildFeatures { viewBinding = true; compose = true }
}
dependencies {
    implementation(platform(libs.androidx.compose.bom))   // 版本按官方映射表核实后填
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
```

**B. 跟进最新路径**
先把 Kotlin → 2.2+、AGP → 9.1.x、compileSdk → 37.1，再用 BOM `2026.11.01`。
这是较大跳跃，需同步验证 Media3 1.2.1、Glide、AppCompat 等现有依赖，建议单独开分支。

## 接入后

```kotlin
// MainActivity 迁移后的最小形态
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NovaBeatTheme { NovaBeatAppShell() }
        }
    }
}
```

`enableEdgeToEdge()` 与 `Scaffold` 的 insets 处理配套使用；现有 `WindowCompat.setDecorFitsSystemWindows(window, false)` 只做了半步，布局未消费 insets，内容会被系统栏遮挡，迁移时必须一起修掉。

> 构建说明：Compose 参考实现放在 `samples/compose/`，不参与本次 APK 编译（现有工具链尚未接入 Compose 依赖）。
