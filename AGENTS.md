# AGENTS.md

本文件供在本仓库中工作的 AI 编码助手与贡献者阅读。

## 项目定位

NovaBeat 为音乐与播客融合的 Android 应用，从零重写，使用 Material 3 Expressive 设计体系。仓库只保留 27.3.0 与 27.4.0 两个版本标签。所有界面代码位于 `app/src/main/kotlin/com/novabeat/music/ui/`。

## Material 3 Expressive 来源契约

设计数值与组件语义以以下两份公开技能包的参考文件为准：

- `mfskys/M3E-Skills`（Apache-2.0）：版本基线、1.5.0 线 API 签名、Compose 代码模式、48 色角色、8 档形状、15 基线加 15 强调排版模板。
- `abhixv/google-m3-expressive-design-skill`（MIT）：十级圆角量表、弹簧阻尼与刚度、强调排版、对比度、动效物理、组件 dp 几何与七类表达策略。

规则：

1. 写或审查任何 Material 界面前，先查对应参考文件。不得凭记忆陈述类型尺度、圆角、弹簧参数、dp 几何或颜色角色值。
2. 组件按行为选择，不按外形选择。筛选是 FilterChip，导航是 NavigationBar 或 ShortNavigationBar，倍速是下拉菜单，动作是 IconButton。
3. 表达需改善层级、可用性、识别或情绪清晰度。首屏主区、封面容器与播放按钮可强表达；列表与设置保持冷静。
4. 颜色只取成对语义角色，不写死屏幕色值。形状遵循嵌套 inner = outer − padding。空间变化用 spatial 弹簧，颜色与透明度用 effects 弹簧。
5. 无障碍是发布条件：48dp 触控区、可访问名称、对比度、sp 字号、减弱动效、状态不单靠颜色表达。
6. 规范未发布的数值、布局断点与工程取舍，一律标注「设计决策，非 M3 规范」，不得混同为规范值。当前官方规范与本仓库或参考文件冲突时，以官方规范为准。

## 本版本的设计决策清单

| 决策 | 说明 |
| --- | --- |
| 自适应断点 | 用 `LocalConfiguration.screenWidthDp` 分三档，未引入 `NavigationSuiteScaffold`，以降低工具链风险。非 M3 规范值。 |
| 持久化模型 | Room 用一张 `local_records` 通用记录表按 kind 分区，而非每领域一套 Entity。非 M3 规范内容。 |
| 依赖注入 | 手动 `AppGraph` 容器，未接入 Hilt。非 M3 规范内容。 |
| 首页卡片尺寸 | 140dp 推荐卡、132dp 歌单卡等为产品决策，非 M3 规范值。 |
| 分类方块配色 | 语义角色色收在主题层，具体 hue 为产品决策。 |
| 十套预设与自定义 HEX | 由种子色经 HSL 派生成对语义角色，非官方 HCT 生成器；切换做 420ms 角色插值。产品决策。 |
| 备用音源三平台 | 用户自选 qq / wy / kg，主源失败时按曲名轮询兜底。产品决策。 |
| 歌曲下载与歌单加歌 | 下载直链到公共音乐目录，歌单用 Room 记录 trackIds。产品决策。 |
| 应用图标 | 猫羽雫用户原图生成 adaptive / monochrome / legacy 五档位图。产品决策。 |
| 导航断点与内容最大宽度 | 600dp 切 NavigationRail，宽屏内容限宽 900dp。设计决策，非 M3 规范值。 |

## 工程约束

- 工具链：AGP 9.1.1、Gradle 9.3.1、JDK 17、compileSdk 37、material3 1.5.0、Compose BOM 2026.11.01、KSP 2.2.10-2.0.2。AGP 9 内置 Kotlin，不要重新添加 `org.jetbrains.kotlin.android` 插件。
- `android.disallowKotlinSourceSets=false` 是为 KSP 生成源集与 AGP 9 内置 Kotlin 共存而设的实验开关，见 `gradle.properties`。
- 固定签名 `app/novabeat-debug.jks` 不得更换，否则用户无法覆盖安装。
- 工作流产物只走 Actions artifacts，权限 `contents: read`，不要把 APK 提交进分支。release 构建启用 R8，`proguard-rules.pro` 里的 model / Room / Service / Activity keep 规则不得删。
- 不内置示例曲目、节目与单集。`SampleData` 只保留分类与真实搜索建议词；空状态必须给出可执行的引导动作，不得用虚构网络结果填充。
- 加载类状态使用四块圆角形状错相 morph 的 CookieLoadingGlyph，系统开启「移除动画」时退化为静态四宫格；不得退回静态音波柱。
- 搜索结果逐行做容器展开动画（缩放 + 上滑 + 淡入、错相延迟），并保持 LazyColumn 的 item 回收。
- 搜索页只保留一组音源 chips，备用平台选择收进设置；输入关键词时必须显示可点可删的搜索历史。
- 播放页歌词与封面并排，禁止把歌词整块堆在封面下方；主视觉区必须 `weight(1f)` 吃掉剩余高度、控制条贴底，尺寸按 maxWidth / maxHeight 推导；音乐播放页必须有倍速入口。音量与输出设备按钮必须接真实行为，不得只弹占位提示。
- 搜索历史 chip 用 WrapRow 按内容宽度自动折行，不得固定宽度或横向裁切。
- 歌曲下载必须写公共「音乐/NovaBeat」（MediaStore），不得只放应用私有目录；删除时同步删文件。
- 昵称编辑必须本地暂存 + 明确保存，不得逐字写 DataStore 打断输入。
- 播放链接解析必须并行取首个非空结果并设总超时预算，已解析直链本次启动内缓存；播放器显式调用 `play()`，http 地址给 http/https 双候选自动回退。
- `startPlayback` 成功后必须置 `showMusicPlayer = true`，列表点歌要立刻展开全屏播放页；不要 `closeSearch`，容器转场里 musicPlayer 优先于 search，退出后自然回到结果列表。
- 所有绕过 Scaffold 的全屏页（搜索、音乐/播客播放、赞助、节目详情）必须加 `statusBarsPadding()` 与 `navigationBarsPadding()`；沉浸式模糊底仍铺满，只让顶栏文字避开状态栏。
- 分享歌曲用 `ACTION_SEND` 文本，只带歌名、艺人与来源，禁止附带音源直链或受版权保护的播放地址。
- 启动图标 background 层必须透明（`#00000000`），foreground 与 legacy 位图用已去背的猫羽雫 RGBA，不得再画纯色底板或圆角/圆形遮罩；厂商启动器自补底板属于系统行为，需在文档说明。
- 播放服务通知必须是 `NotificationCompat.MediaStyle` 且关联唯一 active 的 `MediaSessionCompat`，否则不会进入系统媒体控制。不得再退回自定义普通通知；移除 media3 `MediaSession` 以避免系统里出现两个媒体会话卡片。
- `BackHandler` 必须按「子页面 → 主页」分层；主页两次返回（2 秒内）或确认框才退出，不得让系统手势一次跳桌面。
- 播放页必须提供并排 / 分开两种歌词布局；歌词滚动用 `animateScrollBy` + `tween(userSetting)`，速度由用户设置，不得写死。
- 倍速显示禁止用 `%.2g`（有效数字会把 1.25 舍成 1.3）；统一走 `formatSpeed()` 去尾零，下拉选项与按钮共用同一函数。
- 逐行拉丁音译是「中文汉字 → ICU Han-Latin 拼音、日文假名 → 修订 Hepburn 罗马字、TTML 音译轨优先」，输出全大写词间空格；**禁止把歌词原文当成音译再显示一遍**（27.6 的重复小字 bug 就是这样来的）。汉字拼音取 Unihan 普通话读音，不是日语训读，日文汉字读音只能来自 TTML 注音轨或用户手写。
- 播放页顶栏必须用 `Box` 让标题**绝对居中**（导航图标 CenterStart、动作组 CenterEnd），禁止用「左 1 图标 + 右 2 图标 + 两个 weight(1f)」——左右不等宽会把标题推离屏幕中轴，导致下方 chip 组怎么摆都看着不对齐。分开模式的「封面 / 歌词」chip 组作为整体 `Alignment.Center`，与标题共用同一条中轴；不靠左，也不拆到两端。
- 进度条外观（胶囊 / 波浪 / 细线 / 波形柱）是产品自定义表达，几何数值必须标注为设计决策（非 M3 规范值）；所有样式都只在松手时 seek 一次，禁止每帧触发播放器。
- 波浪不是静态图形：相位由 `withFrameNanos` 驱动，且**只在 WAVE 样式 + 正在播放 + 未减弱动效时运行**；暂停、切样式、减弱动效立即停止并归零，禁止常驻 `rememberInfiniteTransition` 空转。进度变化用短 tween 平滑跟随，样式切换用 AnimatedContent 淡入淡出，减弱动效下退化为即时状态。
- 自定义音源：应用**不内置**任何未经验证的第三方接口。地址、字段映射、数组路径与 Referer 全部来自用户导入的配置 JSON；请求由本机直接发出。导入本机音频必须 `takePersistableUriPermission`，并把 `content://` 存进 Room，不能只依赖一次性授权。
- 导入 LRC 必须经 `LyricSanitizer.clean()`：删除正文里「块内不含汉字与假名、含拉丁字母」的全角括号块（`【…】` / `〖…〗`），例如 `若花怨蝶 你会怨着谁【RUO HUA YUAN DIE …】`。只删这类拉丁音译块，`【副歌】`、`【かんじ】` 保留；**半角 `[...]` 一律不动**（LRC 时间标签、逐字时间戳、手写振假名都依赖它）；含 XML 标签的行原样跳过。清洗发生在 `LyricParser.parse()` 入口与 `importLyric()`，保证显示、`LyricDocument.raw`、复制、保存、手动标注编辑器读到同一份文本。这是客户端文本规则，不是歌词格式规范，标注为设计决策。
- 歌词显示层必须以 `LyricSegment` / `LyricLine` 的音节结构为准，禁止退回「整行 String」。解析统一走 `LyricParser`：LRC、增强 LRC 词级时间戳、TTML（`<p begin/end>`、`<span begin/end>`、`tts:ruby` 四层 container/base/textContainer/text、`itunes:key` 翻译轨与音译轨）都要支持。
- 振假名按 JLREQ 单字行间注规则排版：注文在基文上方居中、单元宽取 max(基文, 注文)、注文不跨相邻基字、只能在单元之间折行；`RubyText` 用自定义 `Layout` 实现，不得用普通 FlowRow 冒充。
- 罗马音只做机械转写：优先 TTML 音译轨，其次把 Ruby 假名按修订 Hepburn 映射；**禁止**声称能自动推断汉字读音或做日文形态分析。
- 逐字同步动画按音节 start/end 推进；没有逐字时间时才退化为按单元数均分整行进度。对齐（左/中/右）由用户设置，罗马音与振假名可分别开关。
- 歌词文件导入用 SAF `OpenDocument`，保存用 `CreateDocument`，复制用系统剪贴板；长按歌词行必须给「复制本行 / 复制全部 / 保存」。手动歌词与导入封面按 trackId 存 Room，封面复制到应用私有目录。
- 媒体会话封面必须裁成 320×320 方形再 `putBitmap(ALBUM_ART)`，并同时写 `ALBUM_ART_URI` / `DISPLAY_ICON_URI` / `DISPLAY_TITLE` / `DISPLAY_SUBTITLE`；大图走 Binder 会失败，非方形会被 1:1 媒体卡片裁切。通知渠道用 `IMPORTANCE_DEFAULT` 且关声音/震动，避免被 OEM 折叠进静默通知区。
- 本地扫描优先使用用户通过 SAF 授权的目录树（`DocumentsContract` 遍历），未指定文件夹时才退回 MediaStore 全盘。
- 在线接口只使用官方或用户明确提供的地址，并在文档中写明来源与使用限制。


## LX / 洛雪脚本音源运行时（同版本修订）

- 用户导入的 `.js` 分两类：`JsConfigParser` 处理**声明式配置**（不执行代码）；含 `@name` 元信息且命中 `EVENT_NAMES` / `musicUrl` 等特征的，按 **LX Music 自定义源脚本**走 `LxScriptHost`。
- 运行时用 **Android 系统 WebView**（不引第三方 JNI 引擎）：脚本目标环境本就是移动端 WebView 沙箱，依赖 `window` / `document.getElementsByTagName('script')[0].innerText` / `navigator`，系统 V8 与它同源；同时零新增依赖、包体积不增长。宿主页面必须自带 `<script>` 标签，否则混淆脚本的自检会抛错。
- 所有 WebView 操作在主线程；`@JavascriptInterface` 回调在 JavaBridge 线程，回 JS 一律 `main.post`；网络请求放 IO 线程池；调用方用 `CompletableDeferred` 挂起等待，禁止在主线程等网络。
- 宿主协议按官方规范实现 `globalThis.lx`：`EVENT_NAMES` / `env='mobile'` / `version` / `on` / `send` / `request` / `utils` / `currentScriptInfo`。`on('request', handler)` 的 handler 返回 Promise，JS 层 `__nbInvoke` 用 `.then` 把结果回传 `__nbHost.resolve/reject`。`send('inited', { sources })` 用来判定脚本有效并展示它声明的平台与动作。
- **能力边界**：脚本只获得「按它指定的 URL 发 HTTP 请求」与纯本地计算（md5 / 随机字节 / AES）。不暴露文件、账号、Cookie、应用内部对象；`allowFileAccess` / `allowContentAccess` 关闭。不提供破解付费、DRM 或地区限制的能力。`rsaEncrypt` 未实现公钥解析，返回空。
- 官方协议里脚本通常只声明 `musicUrl`、不提供搜索，因此 `scriptResolve()` 把 NovaBeat 的 Track 映射成洛雪 `musicInfo`（`songmid` 优先用平台原始 id），作为**第三条并行取流通道**；脚本取不到时自动回退现有音源，不阻塞起播。平台与音质在设置里可配。
- R8 必须保留 `@JavascriptInterface` 方法名与 `LxScriptSource` 的 Gson 反射字段，否则 release 包里脚本静默失效。

## Fix-26.5.20-Alpha.20261203.0 追加契约

- **设置面板反馈**：`ModalBottomSheet` 是独立窗口，主 `Scaffold` 的 `SnackbarHost` 会被完全盖住。面板打开时必须把同一个 `SnackbarHostState` 的宿主渲染在 sheet 内（`Box` + `SnackbarHost(align BottomCenter)`），同时让 `MainScaffold` 的 `snackbarHost` 在 `showSettings` 为 true 时不渲染，保证**单一宿主**，避免两个 host 抢同一条消息。设置页里所有操作的反馈都依赖这条。
- **音源导入反馈**：导入结果必须由 `SourceImportState` 在面板内持久显示（阶段 + 确定性进度 + 成功/失败原因 + 关闭按钮），**禁止只发 `snack`**。失败要给出具体原因（空文件 / 无权限 / 是脚本不是配置 / 缺 search / search 不是 http），不能笼统写「解析失败」。
- **.js 音源配置**：走 `JsConfigParser.toJson()`，只做文本规范化（剥注释、抽顶层对象、单引号转双引号、无引号键加引号、去尾逗号），**绝不执行第三方脚本**；含 `function` / `=>` / `require(` / `import` / `fetch(` 等标记要明确回绝。字符串内的 `//`（如 https://）不得被当注释剥掉。多个顶层对象时选含 `search` 的那个。这是客户端设计决策，不是格式规范。
- **文件选择**：`OpenDocument` 的 MIME 用单值 `*/*`。混合 `["application/json", "*/*"]` 在部分系统文件管理器里只按首项过滤，`.js` 会选不中且不触发回调。SAF 读文本显式 UTF-8、去 BOM，出现 U+FFFD 回退 GBK。
- **起播延迟**：`startPlayback()` 的调用链里**禁止出现任何 suspend 网络请求**；封面、最近播放、歌词一律在起播后后台补，补到封面用 `PlaybackService.updateCover()` 刷新媒体卡片，不重新 prepare。网易云取流双通道并行、备用平台并行轮询且各自带短超时；`Http.get` 的 `connectMs/readMs` 必须可配；`DefaultHttpDataSource` 设 5s/8s 超时，候选 https 优先，`DefaultLoadControl` 起播缓冲 1.5s。
- **卡顿问题本版不修**：`StyledSeekBar` 的 `withFrameNanos` 相位、播放页 500ms 进度重组与逐行 ICU 拼音转写保持原状，不要在修延迟时顺手改动。


## Fix-26.5.20-Beta.20261203.2 追加契约

- **搜索页筛选 chips**：两组筛选（SearchTarget / MusicSource）用 `WrapRow` 自动折行，禁止用横向 `LazyRow` 把「YT Music」这类长标签裁成半个词；按 M3E container grouping 装进成对语义色容器，组标题 `onSurfaceVariant`。筛选语义仍由 `FilterChip` 承担，列表与设置保持冷静。容器 20dp 圆角 / 12dp padding / 16dp 内容边距是**设计决策，非 M3 规范值**，文档里必须标注。
- **视频页返回入口**：B站视频模式是纯黑底且 `SurfaceView` 为独立窗口层，原顶栏文字可能被吞。视频层内必须自带一枚悬浮返回键（48dp 触控区、`CircleShape` + `surfaceContainerHigh` 半透明、`ArrowBack`、`statusBarsPadding`、可访问名称「返回」），竖屏 / 横屏分栏 / 平板都要可见。
- **流体云 / 灵动岛边界**：各厂商状态栏胶囊由**系统侧**渲染，私有实时活动样式需厂商 SDK 与签名白名单，第三方应用不能自行绘制。只做标准层：唯一 active 的 `MediaSessionCompat`、带 position/speed 的 `PlaybackStateCompat`（兼容模式 1s 推送）、`MEDIA_ID`/`ALBUM`/`DISPLAY_*` 等标准元数据、`CATEGORY_TRANSPORT` + chronometer + 暂停常驻。**禁止伪造任何厂商私有 extras 键或声称内置私有 SDK**。设置里必须显示设备识别与可达范围说明。
- **关于页版本号**从 `PackageInfo` 动态读取，禁止写死版本字符串，避免每次发版漏改。
- **B站下载**：必须复用播放链路的 `BiliStreamHeaders` / Cookie / Range 与多档 backup 逐条重试，禁止裸 `HttpURLConnection` 只取第一条直链；B站曲目下载要给「音频 / 视频」二选一，视频落公共「电影/NovaBeat」，dash 分离流用 `MediaMuxer` 本地封装（不解码），封装失败降级为两个文件。
- **工作流产物只走 Actions artifacts**，`permissions: contents: read`，不得把 APK 推到分支；取包用 artifacts API，不依赖临时分支。
