# Fix-26.5.20-Beta.20261203.2

版本号 `Fix-26.5.20-Alpha.20261203.1` → `Fix-26.5.20-Beta.20261203.2`，`versionCode 19 → 20`。
固定签名不变，可直接覆盖安装。歌词链路（TTML / 振假名 / 罗马音 / 对齐 / 动画）一行未动。

本版把上一轮已编译通过的「B站下载修复」与这一轮三项 UI / 系统适配一起交付。

## 一、B站下载修复（承接上一轮）

旧版下载用裸 `HttpURLConnection` + Android UA + 带斜杠 Referer，且只取第一条直链；
B站 CDN 要求 PC UA、无斜杠 Referer、登录 Cookie 与 Range，高码率稿件首条又常是 403 的
`mcdn` / `edge` 镜像，于是「搜得到、播得了、下载不了」。

- `DownloadManager` 改用 OkHttp，复用播放链路移植的 NeriPlayer
  `BiliStreamHeaders` / `BiliStreamCredentialInterceptor`，请求头与播放器完全一致。
- 下载走 `biliStreamSet()` 拿多档 audio + durl 的全部 backup（upos 主站优先），
  逐条重试，403 自动换线路；不再二次握手探测 Content-Type。
- 落盘仍走公共「音乐/NovaBeat」（MediaStore），Android 9 无权限时明确提示。
- 播放页下载按钮：B站曲目弹出「下载音频 / 下载视频」二选一，其他音源仍直接下音频；
  「更多」菜单也加了视频下载入口。
- 视频下载：优先 `fnval=0` 的 durl 合并流直接存 mp4；只有 dash 分离流时分别取
  video / audio，用 `MediaMuxer` 本地封装成一个 mp4（只搬运样本、不解码，不受设备
  MediaCodec 支持范围限制）；封装不接受的编码降级为「画面 + 音频」两个文件。
  视频落到公共「电影/NovaBeat」，媒体库里标「已下载视频」。

## 二、搜索页按标准 M3E 重排

依据仓库 `AGENTS.md` 的 Material 3 Expressive 来源契约
（`mfskys/M3E-Skills` Apache-2.0、`abhixv/google-m3-expressive-design-skill` MIT）。

- 两组筛选 chips 从横向 `LazyRow` 改为 `WrapRow` 自动折行：截图里被裁成「YT M…」的
  长标签现在完整显示，窄屏也不再横向截断。筛选行为仍由 `FilterChip` 承担，组件语义不变。
- 按 M3E 的 container grouping，把「搜索类型」「搜索音源」各装进成对语义色的容器，
  组标题用 `onSurfaceVariant`；列表与设置保持冷静，表达只留给首屏与播放页。
- 「试试这样搜」与「搜索「…」」入口改 48dp 最小触控区 + 12dp 圆角 list item 语义；
  间距收敛到 16dp 内容边距 / 12dp 组间距 / 8dp chip 间距。
- **设计决策，非 M3 规范值**：容器 20dp 圆角与 12dp padding、WrapRow 折行、
  16dp 内容边距、140dp 等首页卡片尺寸。规范未发布这些数值，不混同为规范值。

## 三、B站视频播放页返回按钮

视频画面为纯黑底，`SurfaceView` 又是独立窗口层，原顶栏文字容易被吞掉，截图里整块顶部
没有可点的返回入口。现在在视频层内补一枚悬浮返回键：48dp 触控区、`CircleShape` +
`surfaceContainerHigh` 半透明语义容器、`ArrowBack` 图标与「返回」可访问名称，
`statusBarsPadding()` 避开状态栏；右上角补「视频播放」状态标签。竖屏、横屏分栏与平板都可见。

## 四、流体云 / 灵动岛 / 实况窗兼容层

必须先说清边界：**各家状态栏胶囊由系统侧渲染**，私有「实时活动」样式（vivo 流体云、
OPPO 流体云、小米焦点通知、荣耀灵动胶囊、华为实况窗、Samsung Now Bar）需要厂商开放平台
SDK、应用签名白名单与后台权限，第三方应用无法自行绘制。本版**不内置任何私有 SDK，
也不伪造私有 extras 键**。

能做的是把各厂商共同读取的标准媒体会话 / 通知元数据补到最完整：

- 唯一 active 的 `MediaSessionCompat`；`PlaybackStateCompat` 带 position / speed / buffered，
  兼容模式下推送频率 2s → 1s，胶囊里的进度才跟得上。
- 元数据补 `MEDIA_ID` / `ALBUM` / `ALBUM_ARTIST` / `DISPLAY_DESCRIPTION` / 曲目序号；
  原有 `TITLE` / `ARTIST` / `DURATION` / 320×320 方形封面 / `ALBUM_ART_URI` /
  `DISPLAY_ICON_URI` / `DISPLAY_TITLE` / `DISPLAY_SUBTITLE` 全部保留。
- 通知补 `CATEGORY_TRANSPORT`、chronometer、`PRIORITY_HIGH`、`BADGE_ICON_NONE`、
  非彩色化；兼容模式下暂停也常驻，避免胶囊在暂停瞬间闪退。渠道仍是
  `IMPORTANCE_DEFAULT` 且关声音 / 震动，不会被 OEM 折叠进静默通知区。
- 设置新增「系统媒体卡片 / 流体云」分组：兼容模式开关（默认开）与当前设备识别
  （vivo / OPPO / 小米 / 荣耀 / Samsung / 通用），并写明该设备的可达范围。
- 关于页版本号改为从 `PackageInfo` 动态读取，不再写死。

## 校验与边界

- 验证止于 CI 编译、R8、打包、ZIP 完整性、v2 签名证书一致性与包内容检查，**无真机**。
- 私有胶囊能否出现在状态栏由系统 / 厂商决定，本版只保证标准数据完整；若某厂商
  要求 SDK 白名单，应用侧无能为力，不宣称已适配其私有样式。
- B站下载成功率受 CDN 403 与登录态影响；dash 分离流的 `MediaMuxer` 封装在部分编码
  （AV1 / HEVC）下会降级为两个文件，属预期行为。
- 视频画面出画、M3E 折行观感、返回按钮层级仍需实机确认。
