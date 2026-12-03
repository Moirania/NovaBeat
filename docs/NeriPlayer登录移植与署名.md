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

## YouTube Music 音源的边界（必须如实说明）

上游有**完整** YouTube Music 音源：113 个 Kotlin 文件、约 1.07 MB，跨 `modules/model`、
`modules/platform`、`modules/playback/*`、`modules/local` 与 `app`，包含 Innertube 页面解析、
poToken、EJS challenge 求解、NewPipe 回退、HLS 与缓存。整块复制进单模块工程无法编译，
也未逐文件移植。

本版按上游真实协议常量实现一条最小可用链路：`YouTubeMusicClient.kt` 的端点与
`WEB_REMIX` / client 67 头、`YouTubeMusicRequestContext.kt` 的 SONGS params、
首页 ytcfg 取 API key / clientVersion / VISITOR_DATA，`search` 与 `player` 请求体一致。
未移植：poToken、signatureCipher 解密、EJS challenge、NewPipe 回退、HLS。因此部分曲目
会明确返回空直链并在日志里写「需要签名解密」，不会伪造地址。大陆网络到
music.youtube.com 通常不可达，此音源在该网络环境下不可用。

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
