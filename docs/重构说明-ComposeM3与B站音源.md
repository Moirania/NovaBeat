# NovaBeat 26.3.0 — 真机反馈修复清单

> 基于 26.2.0 的三张真机截图反馈逐条修复。构建 `BUILD SUCCESSFUL`（37 tasks / 2m38s），
> 产物 `NovaBeat-26.3.0-debug.apk`（25MB，debug 签名）。

## 一、播放失败（截图里两个错误码）

| 截图错误 | 根因 | 修复 |
|---|---|---|
| `ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED`（网易云） | Android 9+ 默认禁止明文 HTTP，音源 CDN 下发 `http://` 链接 | 新增 `network_security_config.xml` 对 163/126/bilivideo/hdslb/akamaized 等域名放行；所有解析出的 URL 统一升级为 `https://` |
| `ERROR_CODE_IO_BAD_HTTP_STATUS`（B站部分音频） | 只取了 `dash.audio[0].baseUrl`，该地址常被 403；请求头也不完整 | 改为收集 **baseUrl + 全部 backupUrl + durl** 多个候选，`PlayerService` 在播放失败时自动逐个切换重试；请求头补全 `Referer`/`Origin`/`User-Agent`/`Accept`/`Cookie`，host 匹配扩展到所有 B站 CDN 后缀 |

其他播放链路加固：

- 网易云播放地址由单链接改为**多候选**（明文 `/api/song/url` → weapi → enhance → 低码率兜底），任一可用即播。
- `PlayerService` 每次网络请求都重新读取本机凭据，解决「保存 Cookie 后不生效」；
  Cookie 同时注入到 **API 请求**和 **CDN 请求**。
- 队列里的歌曲若还没解析过真实地址，切歌/通知栏下一首会回调 ViewModel 重新解析，
  不再拿空 URL 去播。
- 错误提示翻译为中文可行动文案，而不是抛原始错误码。

## 二、封面不显示

网易云搜索接口 `/api/search/get/web` 经常不返回 `picUrl`，旧代码只读这一个字段，所以全是音符占位。

- 字段兼容：`album` / `al` 下的 `picUrl`、`img1v1Url`、`pic_str`，以及 `picId` 拼官方图床地址。
- 新增 `enrichCovers()` 批量补封面：明文 `/api/song/detail` → `/api/v3/song/detail` → **weapi** `/weapi/v3/song/detail` 三级回退。
- 所有图片 URL 升级 HTTPS，并统一用 Coil `ImageRequest.crossfade(280)` 淡入。

## 三、顶部紫色状态栏

紫色来自 XML `Theme.Material3.DayNight.NoActionBar` 的 `statusBarColor`。

- `values/themes.xml` 与 `values-night/themes.xml` 把状态栏/导航栏设为透明，关闭强制对比度。
- `MainActivity` 与 `NovaBeatTheme` 双重设置 `WindowCompat` + `WindowInsetsControllerCompat`，
  图标颜色随明暗模式自动反转。状态栏现在显示 Compose 自身的 surface 色。

## 四、主题太少

「我的」页新增完整外观设置，偏好存本机：

- **8 套配色**：动态取色 / 青绿 / 海蓝 / 紫罗兰 / 玫瑰 / 琥珀 / 湖蓝 / 靛青，
  由 seed 色通过 HSL tonal 生成器产出整套 M3 语义角色。
- **明暗模式**：跟随系统 / 浅色 / 深色。
- **纯黑背景**（深色模式下把 surface 压到纯黑，适合 OLED）。
- **动态取色开关**（Android 12+ 取壁纸色）。

## 五、赞助恢复

从 git 历史找回旧版 `AboutActivity` 的收款码逻辑，改用 Compose 重新实现：
「我的 → 支持作者」展示微信收款码 / 支付宝收款码 / 微信赞赏码三张内置 assets 图片，
点击全屏放大。三张原始 PNG 均已打进 APK，不联网。

## 六、搜索历史

- 每次搜索自动记入 `SharedPreferences`（去重、最多 12 条、最新在前）。
- 搜索页以 `InputChip` 横排展示，点击直接重搜，点 x 单条删除，右侧「清空」。

## 七、过渡动画

- 底部四个页面用 `AnimatedContent`：淡入 + 轻微上滑（`tween(240/260)`）。
- 迷你播放器用 `AnimatedVisibility` + `spring` 滑入滑出。
- 全屏播放器用 `spring(stiffness = MediumLow)` 推入推出，不再是生硬直切。
- 所有歌曲列表项加 `animateItemPlacement`，搜索结果用 `Crossfade` 切换加载/结果。
- 全屏唱片封面改用 `Animatable` + `LaunchedEffect`：暂停时平滑停在当前角度，
  恢复后接着转，不再「啪」地跳回 0 度。
- 封面图片淡入（`crossfade`）。

## 验证范围与局限

- ✅ 已验证：GitHub Actions `assembleDebug` 编译通过；APK 内已确认包含新的主题/历史/多候选/安全配置/收款码资源。
- ⚠️ 仍**未做真机听音验证**：构建环境无 Android 设备、也无法访问国内 CDN。
  网易云版权风控、B站部分无独立音轨的视频仍可能失败，此时会自动切换备用地址并给出中文提示。
- debug 签名包，首次启动需授予音频读取权限。

---

# 附：26.2.0 Compose M3 重构记录


版本 26.2.0（历史记录），分支 `apk/compose-m3`，产物 `NovaBeat-ComposeM3-debug.apk`（25 MB，debug 签名）。

## 一、UI：真的换成 Compose + Material 3 了

上一版只是"删音源 + 换图标"，主界面仍是 `AppCompatActivity + ViewPager2 + 4 个 Fragment + XML`。这一版：

- `MainActivity` 改为 `ComponentActivity`，`setContent { NovaBeatTheme { NovaBeatApp() } }`
- LAUNCHER 直接指向 `MainActivity`，删掉 `SplashActivity` 启动页与全部旧 View 层源码
  （`ScreenAdapter`、`SearchFragment`、`LibraryFragment`、`PlayerFragment`、`EqualizerFragment`、
  `SongDetailActivity`、`LoginActivity`、`WebLoginActivity`、`AboutActivity`、`WaveSeekBar`）
- 关闭 `viewBinding`，全部界面由 Compose 接管

QQ 音乐式布局：

| 区域 | 实现 |
|---|---|
| 顶部 | `TopAppBar` + 当前音源 `AssistChip` |
| 首页 | Banner 卡片、3 个快捷入口、推荐歌单横向 `LazyRow`、最近播放列表 |
| 搜索 | `OutlinedTextField` + 音源 `FilterChip`（网易云 / B站）+ 结果列表 |
| 音乐库 | 本地音乐 / 我喜欢 / 播放队列三段 |
| 我的 | 音源凭据（可选 Cookie）、版本与重构说明 |
| 底部 | `MiniPlayer`（封面 + 进度 + 播放/下一首）+ 4 项 `NavigationBar` |
| 全屏播放 | 旋转唱片封面、歌名/艺人、`Slider` 进度、上一首/播放/下一首、音源 Chip |

主题走 M3 语义色：Android 12+ 用 `dynamicLightColorScheme` / `dynamicDarkColorScheme`，
低版本 fallback 到青绿色调的 `lightColorScheme` / `darkColorScheme`，
屏幕代码只通过 `MaterialTheme.colorScheme.<role>` 取色。图标用 Compose 内置官方 Material Icons。

## 二、播放为什么之前没声音（两条真因）

1. **网易云外链接口已失效**：上一版用的 `music.163.com/song/media/outer/url` 早已返回空/404，
   所以"能搜到结果，点开没声音"。
2. **ExoPlayer 没带任何 HTTP 请求头**：B 站音频 CDN 校验 `Referer`，裸请求直接 403。

修复：

- 网易云：改为三级回退 —— 明文 `/api/song/url` → **weapi** `/weapi/song/enhance/player/url`
  （AES-CBC 双重加密 + RSA `encSecKey`，纯 `javax.crypto` 实现，不依赖第三方解析服务）
  → 明文 `/api/song/enhance/player/url`。
- `PlayerService` 注入 `ResolvingDataSource.Factory`，按 URL host 动态加请求头：
  `*.bilivideo / hdslb / akamaized → Referer: https://www.bilibili.com/`，
  `music.126.net / 163.com → Referer: https://music.163.com/`。
- 所有 UI 播放都先经 `MusicRepository.resolveUrl()` 拿到真实地址再交给播放器；
  修复了 `playSong()` 命中同 id 时复用队列里**空 url 旧对象**的 bug。
- 新增 `onPlayerError` → `StateFlow<String?>`，失败时 Snackbar 提示而不是静默无声。
- 修复进度轮询重复 `post` 导致的多次 Runnable 累积。

## 三、B 站音源（按"能用"标准补全）

旧实现缺三块，这次全部补齐：

| 环节 | 实现 |
|---|---|
| 匿名指纹 | `/x/frontend/finger/spi` 取 `buvid3` / `buvid4`，避免搜索接口 -412 风控 |
| WBI 签名 | `/x/web-interface/nav` 取 `img_key` / `sub_key` → 官方 `mixinKeyEncTab` 重排 → `md5(sortedQuery + mixinKey)` = `w_rid`，带 `wts` 请求 `/x/web-interface/wbi/search/type`；失败回退旧搜索接口 |
| cid | `/x/web-interface/view?bvid=` → `data.cid` 或 `pages[0].cid` |
| 音频流 | `/x/player/playurl?fnval=16` → `dash.audio` 中取码率最高的 `baseUrl` / `backupUrl`，回退 `durl` |
| 播放 | 由 `PlayerService` 注入 B 站 Referer |

B 站匿名即可拿到音频流；在「我的」里填 `SESSDATA` 可提升可用码率。凭据只存本机。

## 四、验证范围与局限（重要）

- ✅ 已验证：GitHub Actions `assembleDebug` **BUILD SUCCESSFUL**（37 tasks / 3m15s）；
  APK 内已确认包含 `NovaBeatApp` / `HomeScreen` / `SearchScreen` / `FullPlayer` /
  `BilibiliApiService` / `ResolvingDataSource` / `weapi` 字段与 `androidx.compose.material3` 资源。
- ⚠️ **未做真机播放验证**：构建环境无法访问 B 站/网易云 CDN，也没有 Android 设备。
  播放链路是代码级修复 + 编译验证，不是实机听音验证。
- 网易云 weapi 仍可能遇到风控（`-460`）或版权限制；此时 UI 会提示切到 B 站音源。
- B 站搜索结果本质是视频音轨，不是曲库元数据；部分视频无独立音轨时 `durl` 也拿不到。
- 这是 **debug 签名包**，不是发布版；首次启动需授予音频读取权限。

## 五、图标

沿用上一轮的官方资源：UI 图标取自 Google Material Icons 官方 24px SVG 的 pathData，
品牌图标取自 Simple Icons 官方 `neteasecloudmusic.svg`；Compose 界面使用
`androidx.compose.material.icons` 官方图标集，没有自造或染色冒充的品牌 Logo。
