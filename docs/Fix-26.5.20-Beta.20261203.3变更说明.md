# Fix-26.5.20-Beta.20261203.3 变更说明

`versionCode 20 → 21`，固定签名不变，可直接覆盖安装。歌词链路一行未动。

## 一、本地音乐无法播放（用户报障，日志定位）

两份真机日志（OPPO OPD2101 384MB / vivo V2164A 256MB，均为 Android 11）里，同一首本地「鱼」：

```
起播 鱼 / 本地，1 条候选
play() 鱼，传入 1 条地址
用户手动重试 local_1191
起播 鱼 / 本地，21 条候选      ← 本地文件被换成 21 条网络地址
```

两处根因：

1. `PlaybackService.play()` 里 `base = urls.filter { it.startsWith("http") }` 把 `content://` / `file://`
   全部丢掉。后面那层允许本地 scheme 的 filter 建立在已被过滤的列表上，形同虚设；
   `candidates` 为空 → 没有 prepare、没有声音，也没有 Media3 错误码。
2. `retryCurrent()` 用 `track.copy(url = "")` 清空本地 URI，解析四通道按曲名「鱼」去搜网络，
   于是「本地曲目」拿到 21 条网络候选，既货不对板也依旧无声。

修复：

- `PlaybackService.play()` 按 scheme 分流：本地 URI 直接单候选交给 `DefaultDataSource` 的
  Content/File 分支，不生成 https 变体、不参与 B站 CDN 排序；`probeUrls()` 只探 http(s)，
  不再把本地 URI 喂给 OkHttp。
- `playTrack()` 对本地曲目短路，URI 即播放源，不进网络解析、不查坏链缓存。
- `retryCurrent()` 保留本地 URI；URI 已失效时明确提示「重新扫描 / 重新授权文件夹」。
- `handlePlaybackError()` 本地失败不再按曲名换源（否则会播成另一首歌），改为可执行的修复提示。

## 二、日志里另外四处一并修掉

| 现象 | 修复 |
|---|---|
| 12 个插件在冷启动装载两遍，suno 白打一次 503 | `refreshMfPlugins()` 加一次性标记，只重装载 `methods` 为空的旧记录 |
| 插件检索「热门」全超时 0 条 → 推荐池「候选 0」 | 插件空结果回落内置音源，单轮预算 13s → 8s |
| 自定义推荐池 6 词×多音源全量并发，冷启动 28 秒内数百请求、多次 1.5MB 响应 | 关键词上限 3、并发 `Semaphore(3)` |
| 本地 / 换源路径被后台预取挤占 | 本地直链零网络起播；点歌仍优先取消预取 |

## 三、按 M3E 手册补的动效

官方 `MotionScheme` 由 `MaterialExpressiveTheme` 提供（工程原有），本轮只补**降级层与状态反馈**，
不引入未核验的新 API、不自定义弹簧数值（手册 6.4 / 12.4）。

- 新增 `ui/theme/Motion.kt`：`MotionLevel` / `LocalMotionLevel` / `rememberMotionLevel()`，
  空间规格统一取 `MaterialTheme.motionScheme.fastSpatialSpec<T>()`，效果属性用短 `tween`。
  文件划分属于手册 2.3「项目建议」，非官方强制目录名。
- **降级条件**：用户「减弱动态效果」、系统「移除动画」（ANIMATOR/TRANSITION scale = 0）、
  低内存设备（`isLowRamDevice` 或 `memoryClass ≤ 256`）——命中即 `snap()` 即时切换（6.7 / 10.6）。
- **播放主按钮**：形状 morph 走统一空间令牌；图标轻微缩放只作用于绘制层，
  68dp 点击区不变（7.2），静态仍由 Play/Pause 图标与形状表达状态（6.6-7）。
- **筛选 chips**：选中态加勾选图标，颜色之外还有形状/图标/文字三重语义（3.7 / 7.10 / 10.1）。
- **容器转场**：主框架、进度条样式切换在降级条件下即时替换；设置页不新增回弹（1.4）。
- **加载指示**：旧版「移除动画」时 `infiniteRepeatable` 仍每帧重组，现降级为静态 State，
  消除低内存设备空转（6.6-6「避免持续循环」）。

刻意没做：全列表项错峰弹跳、装饰性持续循环动画、假进度百分比（7.18 / 14.1 / 14.2）。
早期排查出的三处重组热点（波浪进度条每帧、500ms 整页重组、切歌拼音转写）按约定仍保留，
本轮动画全部是**局部、事件驱动、可打断**，不新增每帧重组。

## 四、验证边界

- 沙盒内 Gradle 发行版与 Android SDK 均不可得（distribution 下载 403），本地未能编译；
  以仓库 CI（`apk/**` 触发）的 `assembleRelease` 结果与包内容校验为准。
- 无真机：本地文件出声、换源提示文案、动效观感与各厂商低内存判定需实机确认。
- 第三方插件域名不可达、音悦台域名失效等仍属平台侧问题，App 不凭空修复。
