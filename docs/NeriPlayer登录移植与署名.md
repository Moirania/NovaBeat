# NeriPlayer 登录源码移植与署名

## 显著署名（GPL-3.0 / 应用内「关于」页已展示）

> 本产品使用了 NeriPlayer 的登录源码（GPL-3.0）。
> 项目：https://github.com/cwuom/NeriPlayer · 原作者：cwuom / ouom。
> NeriPlayer 及原作者不为本项目提供背书、认证或担保。

NovaBeat 仓库根目录同样以 GPL-3.0 发布（`LICENSE`），许可证兼容。NeriPlayer 的
Native Attribution License 只覆盖 `modules/native/src/main/cpp/` 下自有 native 源码，
**不覆盖**本次移植的 Kotlin 登录代码，因此本项目按 GPL-3.0 履行署名与同协议开源义务，
不主张「署名即可闭源」。

## 本次逐文件移植的源码（仅改包名、日志门面、依赖注入点）

| 上游文件 | 本仓库文件 | 说明 |
| --- | --- | --- |
| `NeteaseQrLoginClient.kt` | `data/auth/NeteaseQrLoginClient.kt` | 网易云 weapi 扫码登录、CookieJar、803 确认、MUSIC_U 回退 |
| `NeteaseCrypto.kt` | `data/auth/NeteaseCrypto.kt` | weApi 双 AES + RSA 加密；Map→JSONObject 适配 Android org.json |
| `NeteaseYdDeviceTokenProvider.kt` | `data/auth/NeteaseYdDeviceTokenProvider.kt` | WebView 指纹 createNEFingerprint、JS bridge |
| `BiliQrLoginClient.kt` | `data/auth/BiliQrLoginClient.kt` | B站 passport 二维码生成 / 轮询 / Set-Cookie 解析 |
| 6 个 model 文件 | `data/auth/QrLoginModels.kt` | 会话与轮询结果数据类 |
| `YouTubeAuthImportParser.kt` 的字段口径 | `data/remote/YtMusicApi.parseCookie()` | Cookie / x-goog-authuser 等字段清洗 |

`NeriCompat.kt` 提供 NPLogger 与 `readBytesLimited` 的等价实现；`QrBitmap.kt` 用 zxing
重现上游 Activity 的 QRCodeWriter 位图生成。新增依赖：OkHttp 4.12.0、zxing 3.5.3、
org.brotli:dec 0.1.2（上游同样使用）。

## YouTube Music：完整链路逐文件移植（20261203.1 重构建）

上游 YouTube Music 音源共 113 个 Kotlin 文件、约 1.07 MB，跨 6 个模块。本次按**符号级依赖闭包**逐文件移植了其中 **113 个源码文件**（约 0.76 MB，含 common /
network / model / platform 四个上游模块），保留上游原始包名与实现，未改写协议逻辑，仅由
兼容层提供 3 个环境符号（`BuildConfig`、`DynamicProxySelector`、`NetworkDns`）。排除的是
Compose UI、ViewModel、播放运行时与 Hilt 装配层，以及 `LanguageManager`（依赖 `R`）、
拼音排序（依赖 pinyin4j）、`YouTubeSongIdentity` / `YouTubeMusicPlaylistCacheRepository`
（依赖 `SongItem` 与 Room）——它们不属于音源链路，在单模块工程无法编译。

对齐上游构建环境：OkHttp 4.12.0 → **5.4.0**（`Response.body` 非空语义）、新增
`kotlinx-serialization-json 1.8.1` 与 Kotlin 2.2.10 序列化插件（上游
`YouTubeBootstrapStore` / `YouTubeNewPipeFallbackStore` 用它做缓存持久化）。

移植范围含用户点名的完整链路：

| 层 | 上游文件（节选） | 能力 |
| --- | --- | --- |
| client | `YouTubeMusicClient.kt`（78 KB） | bootstrap / search / browse / player，重试与 locale 回退 |
| parser | `YouTubeMusicResponseParser.kt`（79 KB） | Innertube 响应解析 |
| protocol | `YouTubePlayerRequestComposer.kt`、`YouTubePlayerResponseParsers.kt`、`YouTubeMusicRequestContext.kt` | WEB_REMIX / TV / Android VR 客户端请求体与 SONGS params |
| poToken | `YouTubeWebPoTokenProvider.kt`、`YouTubeWebSession.kt`、`YouTubePlaybackManifestPoToken.kt` | WebView / BotGuard 取 poToken 并注入 manifest |
| EJS | `YouTubeEjsChallengeSolver.kt`、`YouTubeEjsWebViewFallbackSolver.kt`、`YouTubeJsSolveQueue.kt`、`YouTubePlayerScriptStore.kt`、`YouTubeStreamingCipherResolution.kt` | `androidx.javascriptengine` JS 沙箱解 player.js，signatureCipher / n-param 解密 |
| fallback | `NewPipeOkHttpDownloader.kt`、`YouTubeNewPipeFallbackStore.kt` | NewPipeExtractor v0.26.4 匿名回退 |
| auth | `YouTubeAuthRepository.kt`、`YouTubeAuthBundleSupport.kt`、`YouTubeCookieSupport.kt`、`YouTubeWebLoginVerifier.kt` 等 | 加密存储、Cookie 清洗、会话校验与轮换 |
| transport | `YouTubeRequestSupport.kt`、`YouTubeResponseBodyReader.kt`、`YouTubeGoogleVideoRangeSupport.kt` | 请求头、Brotli/Gzip、Range 与限流退避 |

新增依赖：`com.github.TeamNewPipe:NewPipeExtractor:v0.26.4`（JitPack，与上游同版本）、
`androidx.webkit:1.16.0`、`androidx.javascriptengine:1.1.1`、
`androidx.security:security-crypto:1.1.0`、`androidx.media3:media3-exoplayer-hls:1.5.1`。

NovaBeat 侧只写一个桥接 `YtMusicApi`：把本机 Cookie 包成 `YouTubeAuthBundle`，
调用 `YouTubeMusicClient.search()` 与 `YouTubeMusicPlaybackRepository.getBestPlayableAudio()`
（后者串联 poToken / EJS / NewPipe / HLS）。**不再使用上一版那条简化 Innertube 直链。**

边界：大陆网络到 music.youtube.com 通常不可达，此音源在该网络环境下不可用；上游
GitHub / WebDAV 同步账号与「一起听」身份属于元数据同步，未接入；完整链路的运行时
行为（JS 沙箱在各 ROM 的可用性、BotGuard 页面、poToken 时效）无真机验证。

## 自建服务器

上游使用自研服务器协议（其仓库 API 文档），不是 Subsonic，且依赖独立 server 模块与账号层。
本版按公开 Subsonic REST（token+salt / search3 / stream）实现「自己的服务器 + 自己的账号」，
覆盖 Navidrome / Airsonic 等常见实现，未宣称是上游源码移植。

## 未移植的登录

上游还包含元数据同步用的 GitHub / WebDAV 账号与「一起听」服务端身份，属于数据同步而非
音源登录，本版未接入。

## 合规

本项目不提供密钥、账号，不提供规避付费 / DRM / 地区限制的方案；在线功能使用用户自己的
平台账号授权，Cookie 只存本机 DataStore、不写入调试日志。

## B站拉流层逐文件移植（20261203.1 第二次重构建）

除登录源码与 YouTube Music 链路外，本次另按上游源码移植了 B站播放请求层：

- `moe.ouom.neriplayer.platform.bilibili.api.stream.BiliStreamUrls.kt`（逐字一致）
- `moe.ouom.neriplayer.platform.bilibili.api.stream.BiliStreamCredentialInterceptor.kt`（逐字一致）
- `moe.ouom.neriplayer.core.player.engine.datasource.BiliStreamHeaders.kt`：
  逐行移植 `ConditionalHttpDataSourceFactory.buildBiliDataSpec()` 的 B站分支

`ConditionalHttpDataSourceFactory.kt` 本身还依赖 `BiliCookieRepository`、`YouTubeAuthRepository`、
`TrafficStatsRepository`、`ServerAwareHttpDataSource`、`ResumableChunkedHttpDataSource` 与多模块
装配层，整块复制进 NovaBeat 单模块工程无法编译；因此只搬 B站分支，凭据由本地 DataStore 提供，
并在文件头注明来源。上游 `BILI_USER_AGENT` / `BILI_REFERER` / `BILI_AKAMAI_HOST` 常量、
`isBiliStreamHost` 域名集合与 `prioritizeBiliStreamUrls` 排序均保持原值。

以上文件同样适用 GPL-3.0-or-later，署名见应用内「关于」页与本文件。
