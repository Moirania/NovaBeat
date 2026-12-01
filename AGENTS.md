# AGENTS.md — NovaBeat M3 重构执行契约

> 本文件给在本仓库工作的 AI 编码助手（Claude Code / Codex / Cursor 等）阅读。
> 重构 NovaBeat 的 UI 时，**先加载下面两个技能包，再动手写代码**。

## 0. 技能包（已随仓库提供）

- `skills/material-3/SKILL.md` + `skills/material-3/references/` — design token、30+ 组件、Compose 实现、10 类合规审计、Google I/O 2026 更新。
- `skills/material-design-3-ui/SKILL.md` + `skills/material-design-3-ui/references/` — 决策引擎：按任务→信息架构→层级→自适应→语义 token→组件→状态→交互→动效→无障碍→表达，含 8 类自审计与反模式清单。

**优先级**：当前官方规范（m3.material.io / developer.android.com） > 两个技能包 > 本文件 > 仓库既有代码习惯。
技能包之间冲突时：`material-design-3-ui` 管「该不该这么做」，`material-3` 管「具体 token / 组件 / API」。
**不要凭记忆断言依赖版本或实验 API**：按官方发布说明核实后再写入构建脚本。

## 1. 产品与架构现状

- 平台：Android，minSdk 24 / targetSdk 36 / compileSdk 36，Kotlin 2.1.0，AGP 8.13.0。
- 现状：**View/XML + AppCompat + Fragment + ViewPager2 + TabLayout**，依赖 `com.google.android.material:material`；无 Compose。
- 播放内核：Media3 ExoPlayer；多平台音源（网易云 / QQ / 酷狗 / 酷我 / 汽水 / B站 / Spotify / YouTube Music）。
- 顶层目的地：播放器、音乐库、搜索、均衡器（另有登录、关于、歌曲详情、闪屏）。
- 主题：`Theme.Material3.DayNight.NoActionBar` + `DynamicColors.applyToActivityIfAvailable()`；但 `colors.xml` 仍是 MD2 命名，夜间 `colors.xml` 为空。
- 仓库内**不含播客模块**；若要引入播客/长音频，按「新增顶层目的地」处理，不要塞进现有 tabs。

两个技能包都明确：**Android 新 M3 工作 Compose-first**（`material-3` 的 I/O 2026 更新、`material-design-3-ui` 的 Android 实现说明）。因此重构目标不是「把 XML 涂成紫色」，而是分阶段把 UI 迁移到 `androidx.compose.material3`。

## 2. 重构阶段与验收

| 阶段 | 内容 | 验收 |
|---|---|---|
| P0 设计系统 | `samples/compose/theme/` 已提供完整语义色、官方 type scale、shape、8dp spacing、动态取色主题入口 | 界面零硬编码 hex / sp / dp 圆角；明暗两套语义色齐全 |
| P1 导航 | 用自适应导航替换 `TabLayout` 顶层分页：compact → `NavigationBar`，medium → `NavigationRail`，large → `PermanentNavigationDrawer` | 断点切换时目的地顺序与主要操作不丢失；不再用 tabs 承载无关顶层目的地 |
| P2 播放器 | `NowPlayingScreen` 成为单一播放界面；`SeekBar` → M3 `Slider`；自定义频谱 → 有语义或不产生噪声的装饰 | 覆盖 loading / buffering / playing / paused / error / empty / disabled 状态，错误有恢复路径 |
| P3 页面迁移 | 音乐库、搜索、均衡器、登录、歌曲详情、关于逐屏 Compose 化 | 每屏只依赖 `MaterialTheme` 语义角色；每迁完一屏就删对应 XML |
| P4 无障碍与自适应 | 48dp 触控目标、icon-only 有 contentDescription、非颜色状态、字体缩放、大屏/折叠/insets | 见下方清单 |
| P5 清理 | 移除 View 依赖、`values/themes.xml` 与 MD2 遗留色、`ScreenAdapter`、`item_*.xml` | 构建里不再有 AppCompat / material(views) / ViewPager2 |

## 3. 硬性禁止

- 在界面里写死颜色、字号、圆角、阴影；一律走 `MaterialTheme.colorScheme / typography / shapes` 与 `NovaBeatSpacing`。
- 用阴影表达层级：MD3 用 tonal surface（`surfaceContainer*`）表达高度。
- 用 `TabLayout` / tabs 承载互不相关的顶层目的地。
- 把每一个列表行、每一个区块都包进卡片；不要给所有组件加最大圆角。
- 把 chip 当通用按钮或主导航；把 FAB 用于次要 / 破坏性 / 语义不明的操作。
- 让 icon-only 控件没有可访问名称；让状态只靠颜色区分。
- 把手机布局原样拉宽到大屏：宽窗口必须增加上下文或效率，正文限宽。
- 为了视觉构图牺牲对比度、触控目标、焦点顺序、文本缩放。
- 擅自升级 Kotlin / AGP / compileSdk 或编造 Compose BOM 版本。

## 4. 每屏必须交付的状态与语义

```
背景 surface / 主文 onSurface / 次文 onSurfaceVariant
主操作 filled button(primary + onPrimary) / 次操作 outlined 或 tonal
区块容器 surfaceContainer / 分隔线 outlineVariant
错误 errorContainer + onErrorContainer（并提供重试）
```

状态清单：default、pressed、focus、selected、disabled、loading/buffering、error（含恢复）、empty、success。
组件映射：`MaterialCardView` → `Surface`/`Card`（按行为选，不按外观）、`SeekBar` → `Slider` 或 `LinearProgressIndicator`、
`MaterialButton.IconButton` → `IconButton`/`FilledTonalIconButton`、`TabLayout` → `NavigationBar`/`NavigationRail`/`NavigationDrawer`。

## 5. 最终验收清单（缺一项不算完成）

- [ ] `./gradlew assembleDebug` 通过
- [ ] 浅色 / 深色 / 动态取色（API 31+）/ 关闭动态取色 四种组合无对比度崩坏
- [ ] 系统字体放大到 200% 不裁切、不丢功能
- [ ] TalkBack 下每个 icon-only 控件有名称，状态不靠颜色
- [ ] 平板 / 折叠屏 / 自由窗口：导航形态正确，正文限宽，内容不跨铰链
- [ ] 所有 icon-only 触控区 ≥ 48dp
- [ ] 尊重减少动态效果偏好；动画用于解释状态而非炫技
- [ ] 跑一遍两个技能包的审计（`material-3` 10 类评分 + `material-design-3-ui` 8 类自审计），`component semantics` / `states & feedback` / `accessibility` 不得为 0

## 6. 提醒

迁移期 XML 主题与 Compose 主题会并存，这是有意的过渡态；不要在同一屏混用两套 token 体系。
完整审计与工具链阻塞项见 `NovaBeat_M3_重构审计与方案.md` 与 `docs/compose-setup.md`。

> 构建说明：Compose 参考实现放在 `samples/compose/`，不参与本次 APK 编译（现有工具链尚未接入 Compose 依赖）。
