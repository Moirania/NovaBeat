# Material 3 Expressive 设计合规

依据 `mfskys/M3E-Skills`（Apache-2.0）与 `abhixv/google-m3-expressive-design-skill`（MIT）的参考文件编写。两份技能包仅作开发期参考，未随应用分发。

## 主题

`MaterialExpressiveTheme` 配 `MotionScheme.expressive()`。颜色方案为 48 个语义角色，种子色 #6750A4，浅色与深色各一套，Android 12 以上用 `dynamicLightColorScheme` 与 `dynamicDarkColorScheme` 接管 Monet 动态取色。强调色板用淡紫 #EADDFF、粉 #F3D9E8、浅蓝 #D3E4FD 作为 tertiary 与分类容器变体。屏幕只引用 `MaterialTheme.colorScheme` 的角色，不直接写死色值。另提供十套预设与自定义 HEX 种子色：由 HSL 派生成对角色，切换明暗、换预设、改种子色时对主要角色做 420ms 插值，减弱动效时退化为即时切换。Monet 开启时预设与自定义色不参与。纯黑模式只作用于深色背景与表面。

形状为八档：4、8、12、16、20、28、32、48 dp。表达性容器取 32dp 大圆角，普通卡片取 20dp，迷你播放器与搜索框用胶囊。嵌套容器按 inner = outer − padding 处理。

排版为 15 个基线角色，数值取自 TypeScaleTokens v0_103：57、45、36、32、28、24、22、16、14、12、11 sp 及对应行高与字距。15 个强调槽位留给官方默认，在问候语、Hero 标题、区块标题与播放页曲名上取用，不硬编码强调字重以免与上游漂移。

## 动效

空间变化读 `MaterialTheme.motionScheme.fastSpatialSpec`，表达性方案默认空间弹簧为 damping 0.8、stiffness 380，快速为 0.6、800，慢速为 0.8、200。颜色与透明度用 effects 弹簧，恒为 damping 1.0 无过冲。系统开启移除动画时由 MotionScheme 自动退化，不另写分支。

已实现：加载指示为四块圆角形状在圆角方 / 饼干 / 胶囊之间错相 morph 并整体旋转（CookieLoadingGlyph），搜索结果逐行做容器展开动画，系统「移除动画」开启时退化为静态四宫格；播放页歌词与封面并排，当前行按时间比例逐字点亮、切行滑入淡入、非当前行渐隐并在 Android 12+ 加轻微模糊；迷你播放器展开为纵向容器转场；播放与暂停按钮形状 morph；封面按曲目 id 淡入淡出；歌词当前行强调并自动滚动；底部导航切换淡入淡出；卡片点击反馈沿用组件默认 ripple；进度条拖动时本地预览、松手才 seek。章节与共享元素过渡以容器转场替代，未使用实验性 API。

## 组件语义

| 任务 | 组件 |
| --- | --- |
| 内容类型与音源筛选 | FilterChip |
| 主导航 | ShortNavigationBar（紧凑宽度）与 NavigationRail（宽屏） |
| 页面标题 | MediumFlexibleTopAppBar 用于探针与骨架；主屏标题用强调排版 |
| 多动作同组 | ButtonGroup，溢出自动进菜单 |
| 加载与下载进度 | LoadingIndicator 与 ContainedLoadingIndicator 语义 |
| 倍速、睡眠定时、循环 | 下拉菜单与即时图标按钮，不滥用 AssistChip |
| 全屏搜索 | 自建 SearchBar 语义的输入框，未用实验性 slot API |

分段按钮、旧版 BottomAppBar、40dp 小 FAB 已被 1.5.0 线退役或替换，工程未使用。

## 无障碍与自适应

48dp 最小触控区、可点击图标的可访问名称、成对颜色角色、sp 字号、加载与空与错误与下载中状态、状态不单靠颜色表达、减弱动效开关。筛选 chips 全部改横向滚动，窄屏缩小字号与卡片宽度，避免文字被挤成竖排。宽度小于 600dp 用底部导航，600dp 以上用 NavigationRail 并把迷你播放器移到内容区底部。该断点为设计决策，非 M3 规范值。

## 表达策略

表达只给三处：首屏 Hero 容器、播放页大封面与渐变、播放按钮形状变化。列表、搜索、设置保持冷静。彩色分类方块使用收在主题层的语义角色色，不是任意装饰渐变；封面取色渐变只在播放页出现。

## 十类审计对照

颜色角色、排版、形状、组件、布局、导航、动效、无障碍、主题、状态：均在 `AGENTS.md` 的来源契约中列出检查条件。未通过项见 `docs/已知边界与验证.md`。

## Fix-26.5.20-Beta.20261203.2 搜索页补充

搜索页两组筛选从横向 `LazyRow` 改为 `WrapRow` 折行：组件按行为选择（`FilterChip` 仍是筛选），
不按外形选择；窄屏长标签完整可见，不再被横向裁切。按 M3E container grouping 装进
`surfaceContainerLow` 容器，组标题用 `onSurfaceVariant`，子项用 `surfaceContainerHigh`，
颜色全部取成对语义角色。列表保持冷静，表达只留给首屏 Hero 与播放页。
「试试这样搜」与搜索入口改 48dp 最小触控区 + 可访问名称，符合无障碍发布条件。

**设计决策，非 M3 规范值**：容器 20dp 圆角、12dp padding、16dp 内容边距、12dp 组间距、
8dp chip 间距、WrapRow 折行策略。规范未发布这些具体数值，不混同为规范值。

视频模式补一枚悬浮返回键：48dp 触控区、半透明语义容器、可访问名称「返回」，
状态不单靠颜色表达；纯黑底与独立窗口层的 SurfaceView 下仍可辨识。

## 2026-12-10 动效降级补充（Beta.20261203.3）

- 官方 `MaterialExpressiveTheme` / `MotionScheme.expressive()` 保持不变；新增的 `Motion.kt`
  只是项目侧降级层，不宣称是 Google 官方 token 或新增 API。
- 空间属性统一取 `MaterialTheme.motionScheme.fastSpatialSpec<T>()`（工程原有的已核验 API），
  效果属性用短 `tween`；未自定义弹簧刚度/阻尼数值，避免把推测写成标准（手册 6.4）。
- 降级条件：用户设置、系统动画缩放为 0、低内存设备；三档之外的组件一律 `snap()`（6.7）。
- 新增动画均为局部状态反馈：播放按钮形状/图标、chips 选中语义、容器转场；
  不做全列表弹跳、不做常驻循环、不用动画结束表示业务成功（6.6 / 11.1 / 14.1）。
- 容器圆角与间距仍为设计决策，非 M3 规范强制值。
