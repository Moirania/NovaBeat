# NovaBeat · Material 3 重构审计与方案

> 依据：`hamen/material-3-skill`（token / 组件 / Compose 实现 / 10 类审计）与
> `skydashnet/material-design-3-ui-skill`（决策顺序 / 语义 / 反模式 / 8 类自审计）。
> 审计对象：`Moirania/NovaBeat` 当前 `master`，2026-12-01。

## 一句话结论

**NovaBeat 目前是「XML View + 少量 Material3 XML 组件」的 MD2 风格实现，不是真正的 Material Design 3。**
按两份技能的评分口径，10 类合规平均约 **1.7 / 10**，且「组件语义 / 状态与反馈 / 无障碍」三项为 **0**——按 `material-design-3-ui` 的自审计规则，当前 UI **不通过交付验收**。

需要先补的不是更多圆角，而是：语义主题 → 自适应导航 → 组件语义 → 状态与无障碍。
两份技能都把 **Jetpack Compose Material3** 作为 Android 新 M3 工作的首选路径，因此重构方向是分阶段迁移到 Compose，而不是继续修饰 XML。

> 备注：仓库内**没有任何播客相关代码**，当前是纯音乐播放器。本次按「音乐播放器」重构；若要新增播客/长音频，应作为新的顶层目的地接入 P1 的自适应导航，而不是塞进现有 tabs。

---

## 1. 现状盘点

| 项 | 现状 |
|---|---|
| UI 架构 | `AppCompatActivity` + `Fragment` + `ViewPager2` + `TabLayout` + XML layout（约 15 个） |
| 依赖 | `com.google.android.material:material 1.13.0`、`AppCompat`、`ConstraintLayout`；**无 Compose** |
| 主题 | `Theme.Material3.DayNight.NoActionBar` + `DynamicColors.applyToActivityIfAvailable()` |
| 颜色资源 | `colors.xml` 仍用 MD2 命名与硬编码 hex；`values-night/colors.xml` **为空** |
| 播放内核 | Media3 ExoPlayer 1.2.1；多平台音源（网易云 / QQ / 酷狗 / 酷我 / 汽水 / B站 / Spotify / YT Music） |
| 顶层目的地 | 播放器、音乐库、搜索、均衡器（4 个 tab） |
| 工具链 | AGP 8.13.0 · Kotlin 2.1.0 · compileSdk 36 · minSdk 24 |

**已经做对的一点**：`MainActivity.kt:40` 调用了 `DynamicColors.applyToActivityIfAvailable(this)`，API 31+ 有壁纸取色；`MainActivity.kt:41` 也开启了 edge-to-edge。这两处是迁移时要保留的能力，但都只做了一半（见问题清单）。

---

## 2. 10 类合规评分（`material-3` audit 口径，0–10）

| 类别 | 分 | 判断 |
|---|---|---|
| Color tokens | 3 | 有 DayNight + 动态取色，但 `colors.xml` 是 MD2 命名、缺 tertiary / surfaceContainer 五档 / inverse 等语义角色，夜间无显式覆盖 |
| Typography | 1 | 全布局硬编码 `20sp / 16sp / 14sp / 12sp`，无 Display→Label 语义 scale |
| Shape | 1 | `cardCornerRadius=24dp` 等孤立数值，未接 shape token |
| Elevation | 1 | 用 `cardElevation=8dp`、`toolbar elevation=4dp` 表达层级；MD3 应用 tonal surface |
| Components | 3 | 用了 Material3 XML 组件，但顶层导航用 tabs、进度用平台 `SeekBar`、频谱是手写 `View` |
| Layout | 1 | 全部 `match_parent` 固定手机画布，无窗口尺寸类、无 list-detail、无大屏限宽 |
| Navigation | 2 | `TabLayout + ViewPager2` 承载顶层目的地；无 NavHost / rail / drawer 自适应 |
| Motion | 0 | 无 M3 MotionScheme，无减少动态效果处理 |
| Accessibility | 1 | icon-only 无 contentDescription、单行 marquee、固定尺寸、对比度未验证 |
| Theming | 4 | 有动态取色，但 XML/Compose 双轨隐患、无完整语义明暗方案、无高对比度策略 |

**合计约 17 / 100。**

## 3. 8 类自审计（`material-design-3-ui` 口径，0/1/2）

| 类别 | 分 | 说明 |
|---|---|---|
| Task clarity | 1 | 播放目标清楚，但把搜索 / 均衡器与「正在播放」并列为 tab，层级混淆 |
| Information hierarchy | 1 | 频谱、分享、队列与核心播放控件争夺注意力 |
| Component semantics | **0** | tabs 用作顶层导航；卡片靠阴影；`SeekBar` 不是 M3 Slider |
| Token discipline | **0** | 颜色 / 字号 / 圆角 / 间距散落魔法值 |
| Adaptive behavior | **0** | 无断点，宽窗口只是更宽的手机 |
| States & feedback | **0** | 缺 loading / buffering / error(含恢复) / empty / disabled |
| Accessibility | **0** | 触控区、可访问名称、文本缩放、语义均缺 |
| Expressive restraint | 1 | 没滥用 expressive，但也没正确建立层级 |

> 规则：`component semantics`、`states & feedback`、`accessibility` 任一为 0 即 **not ready for approval**。本项明确不通过，未为了好看而抬高分数。

---

## 4. 具体问题清单（带文件定位）

| 位置 | 问题 | 对应规则 |
|---|---|---|
| `activity_main.xml:23-29` | `TabLayout` 承载 4 个互不相关的顶层目的地 | anti-patterns：tabs 不做顶层导航 |
| `activity_main.xml:21` | `MaterialToolbar android:elevation="4dp"` | 层级应用 tonal surface |
| `MainActivity.kt:71-79` | `TabLayoutMediator` 把目的地绑成分页 | 应用 NavigationBar / Rail / Drawer |
| `MainActivity.kt:41` | 开了 edge-to-edge，但布局未消费 insets，内容会被系统栏遮挡 | 尊重系统栏 / IME / 安全区 |
| `colors.xml:4-29` | `colorPrimaryVariant` / `teal_200` 等 MD2 命名 + 硬编码 hex | 使用 `md.sys.color.*` 语义角色 |
| `values-night/colors.xml:1-4` | 空文件，暗色只靠主题默认值 | 明暗两套语义方案 |
| `fragment_player.xml:16-17` | `cardCornerRadius=24dp` + `cardElevation=8dp` | shape token + tonal elevation |
| `fragment_player.xml:94-109` | 硬编码文案与 `20sp/14sp` 字号 | strings.xml + type scale |
| `fragment_player.xml:100-101` | `maxLines="1"` + `marquee` | 支持文本缩放与本地化 |
| `fragment_player.xml:129` | 平台 `SeekBar` | M3 `Slider` / `LinearProgressIndicator` |
| `fragment_player.xml:153-180` | 3 个 icon-only `MaterialButton` 无 `contentDescription` | 每个 icon-only 控件需可访问名称 |
| `fragment_player.xml:38-86` | 7 个手写 `View` 频谱条，无语义 | 装饰图不产生噪声，自定义控件需 role/state |
| `fragment_player.xml:215-222` | `RecyclerView` 无 empty / error / buffering 状态 | 定义状态并提供恢复路径 |
| `build.gradle.kts:21-23` | 仅 `viewBinding`，无 Compose | Android 新 M3 工作 Compose-first |

---

## 5. 重构方案（P0 → P5）

### P0 设计系统（本次已落地）
建立 `samples/compose/theme/`：完整 M3 明暗语义色、官方 type scale、shape scale、8dp 间距、动态取色主题入口。
**验收**：界面零硬编码 hex / sp / 圆角；API 31+ 走 `dynamicLight/DarkColorScheme`，其余回落语义方案。

### P1 导航
用自适应导航替换 `TabLayout`：
compact(<600dp) `NavigationBar` → medium `NavigationRail` → large(≥1200dp) `PermanentNavigationDrawer`。
切换形态时目的地顺序与主要操作保持一致；后续接 `NavHost` 管理回退栈与预测性返回。

### P2 播放器
`NowPlayingScreen` 成为单一播放界面；`SeekBar → Slider`；频谱改为有语义或不产生噪声的装饰。
状态矩阵：default / pressed / focus / selected / disabled / **buffering** / **error+重试** / **empty** / playing / paused。

### P3 逐屏迁移
音乐库 → 搜索 → 均衡器 → 登录 → 歌曲详情 → 关于。每迁完一屏即删除对应 XML，避免双轨长期并存。

### P4 无障碍与自适应
48dp 触控目标、icon-only 名称、非颜色状态、字体 200% 不裁切、TalkBack、平板/折叠/自由窗口、正文限宽、尊重减少动态效果。

### P5 清理
移除 AppCompat / material(Views) / ViewPager2、`ScreenAdapter`、`item_*.xml`、`themes.xml` 与 MD2 遗留色。

### 组件映射

| 旧 | 新 | 理由 |
|---|---|---|
| `TabLayout` 顶层 | `NavigationBar` / `NavigationRail` / `NavigationDrawer` | 顶层目的地不是分页 |
| `MaterialCardView` + 8dp elevation | `Surface`(tonal) 或 `Card` | 按行为选，不按外观 |
| `SeekBar` | `Slider` / `LinearProgressIndicator` | M3 输入语义 |
| `MaterialButton.IconButton` | `IconButton` / `FilledTonalIconButton` / `FilledIconButton` | 主次层级 |
| 硬编码 `TextView` 字号 | `MaterialTheme.typography.*` | type scale |
| 手写频谱 `View` | 语义化装饰 / 明确标注 | 无障碍 |

### 语义 handoff

```
背景 surface · 主文 onSurface · 次文 onSurfaceVariant
主操作 filled(primary + onPrimary) · 次操作 outlined / tonal
容器 surfaceContainer · 分隔线 outlineVariant
错误 errorContainer + onErrorContainer（必须带重试）
```

---

## 6. 本次已落地的文件

```
AGENTS.md                                  重构执行契约与验收清单
NovaBeat_M3_重构审计与方案.md              本文件
docs/compose-setup.md                      Compose 接入与工具链阻塞项
skills/material-3/                         hamen 技能包（SKILL.md + 6 份 references）
skills/material-design-3-ui/               skydashnet 技能包（SKILL.md + 12 份 references）
app/.../ui/theme/Color.kt                  完整 M3 明暗语义色（fallback）
app/.../ui/theme/Type.kt                   官方 type scale + emphasized 示例
app/.../ui/theme/Shape.kt                  shape scale + expressive 扩展档
app/.../ui/theme/Spacing.kt                8dp 间距 / 48dp 触控区 / 840dp 限宽
app/.../ui/theme/Theme.kt                  动态取色主题入口
app/.../ui/screens/NowPlayingScreen.kt     M3 播放器参考实现（含状态矩阵）
app/.../ui/navigation/NovaBeatNavHost.kt   自适应导航骨架
app/.../res/values/strings.xml             补齐可访问名称与状态文案
```

---

## 7. 阻塞项与风险（必须先看）

1. **工具链不兼容，未改构建脚本**。官方最新 Compose BOM `2026.11.01` 要求 Kotlin 2.2+ 与 compileSdk 37.1；`2026.08.00` 要求 AGP ≥ 9.1.2、compileSdk 37；material3 1.5.0 仍有实验 API。[citation:3][citation:4][citation:5]
   项目当前是 Kotlin 2.1.0 / AGP 8.13.0 / compileSdk 36，直接加依赖会构建失败。两份技能都禁止凭记忆硬编码版本，因此 `build.gradle.kts` / `libs.versions.toml` **保持原样**，接入路径与两条可选方案见 `docs/compose-setup.md`。需你先决策。
2. **新增 Compose 源码尚未编译验证**（沙盒无 Android SDK / Gradle 依赖缓存）。请在本地按 `docs/compose-setup.md` 接入后跑 `./gradlew assembleDebug`。
3. **迁移期双主题并存**：XML `Theme.Material3.DayNight` 与 Compose `NovaBeatTheme` 会短暂共存，属有意过渡态；同一屏不得混用两套 token。
4. **动态取色覆盖范围**：现有 `DynamicColors` 只作用于 Activity 的 View 体系；Compose 侧由 `NovaBeatTheme` 自行接管，二者口径需一致。
5. **播客**：仓库无播客代码，本次未新增该模块。

---

## 8. 建议下一步

1. 决策工具链路径（A 保守 / B 跟进最新），我据此改构建脚本并跑通编译。
2. 把 `MainActivity` 切到 `ComponentActivity + setContent { NovaBeatTheme { NovaBeatAppShell() } }`，先让 P1 导航跑起来。
3. 用 `NowPlayingScreen` 替换 `PlayerFragment`，接上 `PlayerService` 的状态流。
4. 逐屏迁移，每屏跑一次两份技能的审计清单。

**审计复核命令（本地）**：按 `skills/material-3/SKILL.md` 的 `audit` 流程跑 10 类评分，再按 `skills/material-design-3-ui/SKILL.md` 的 self-audit 跑 8 类；三项红线不得为 0。

> 构建说明：Compose 参考实现放在 `samples/compose/`，不参与本次 APK 编译（现有工具链尚未接入 Compose 依赖）。
