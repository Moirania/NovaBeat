# Fix-26.5.20-Alpha.20261203.1

版本号 `Fix-26.5.20-Alpha.20261203.0` → `Fix-26.5.20-Alpha.20261203.1`，`versionCode 18 → 19`，
固定签名不变，可直接覆盖安装。

## 一、加依赖并移植 NeriPlayer 登录源码

新增 OkHttp 4.12.0 / zxing 3.5.3 / org.brotli:dec 0.1.2 三个依赖，逐文件移植：

- 网易云：`NeteaseQrLoginClient`、`NeteaseCrypto`（weApi 双 AES + RSA）、
  `NeteaseYdDeviceTokenProvider`（WebView 指纹）、`QrLoginModels`、`QrBitmap`
- B站：`BiliQrLoginClient`（passport 二维码生成 / 轮询 / Set-Cookie 解析）
- 兼容层：`NPLogger`、`readBytesLimited`；Android org.json 无 Map 构造器，改为逐键写入

设置页新增「账号登录（扫码）」：网易云 / B站两个二维码弹窗，1.5s 轮询、180s 超时、
状态提示、刷新二维码；成功把 Cookie 写本机 DataStore，不上传、不写日志。
GPL-3.0 显著署名写在应用内「关于」页，明细见 `docs/NeriPlayer登录移植与署名.md`。

## 二、YouTube Music 完整链路（同版本重构建补齐）

按符号级依赖闭包逐文件移植上游 **86 个源码文件**（保留原包名与实现，仅 3 个环境符号由
兼容层提供），含 client / parser / protocol / **poToken** / **EJS challenge**
（`androidx.javascriptengine` JS 沙箱 + WebView fallback）/ signatureCipher 解密 /
**NewPipe** 回退 / HLS / auth / transport。排除的是上游 Compose UI、ViewModel 与播放运行时
装配层（依赖 `R` / `AppContainer` / `PlayerManager`，不属于音源链路）。

新增依赖：NewPipeExtractor v0.26.4（JitPack）、androidx.webkit 1.16.0、
androidx.javascriptengine 1.1.1、androidx.security-crypto 1.1.0、media3-exoplayer-hls。
桥接层 `YtMusicApi` 调用上游 `YouTubeMusicClient.search()` 与
`YouTubeMusicPlaybackRepository.getBestPlayableAudio()`，取代上一版简化 Innertube 直链。

登录：内嵌 WebView 打开 music.youtube.com，用户登录后读取该域 Cookie 存本机；
也支持手动粘贴 Cookie（按上游 `YouTubeAuthImportParser` 的字段口径清洗）。

## 三、自建音乐服务器登录

上游用自研服务器协议且依赖独立 server 模块，未逐文件移植；本版按公开 Subsonic REST
（token+salt / search3 / stream）实现「自己的服务器 + 自己的账号」，覆盖 Navidrome /
Airsonic 等。设置页填地址、用户名、密码，凭据只发给用户填写的地址。

## 四、点开即播与播放源稳定性

- 搜索结果一出来就后台预取前 12 条真实直链（并发限 4、单条 6s），写入 `resolvedCache`；
  点歌命中缓存直接 `startPlayback`，不再等解析网络请求。
- 预取覆盖全部音源（含新增 YT Music / 自建服务器），不再只处理插件曲目。
- 自动换源、坏链排除、失败复位与「重试」保持上一版逻辑。
- 「全部」搜索纳入 YT Music（已登录时）与自建服务器（已配置时）；筛选 chips 自动出现两项。

## 五、B站歌词乱匹配修复

B站视频标题常只有【4K】【官方MV】【搬运】等标签、压根没写歌名。旧逻辑把清洗后的标签
当歌名去网易云搜，短词又能吃「完全一致 / 包含关系」的高分捷径，于是显示不相干的 LRC。

- `LyricMatcher` 新增噪声词表与 `isCredibleTarget()`：剥掉标签词后仍需 ≥2 个中日韩文字
  或 ≥4 个拉丁字母才算歌名；纯数字、纯标签一律作废。
- `score()` 对短词（<4 字符）禁用高分捷径，只走 bigram Jaccard。
- `MusicRepository.lyric()` 对 B站曲目前置 `hasUsableSongName()` 判断，无歌名直接放弃，
  连检索都不发；匹配阈值从 0.45 提到 0.70，且要求候选曲名本身也像个歌名。
- 启动日志版本号改从 PackageInfo 读取，不再写死旧版本字符串。

TTML / Ruby / 罗马音 / 对齐 / 动画 / 逐字同步与封面相关逻辑本版未改动。
日志文件名 `软件名-版本号-设备型号-时间日期.log` 保持。

## 边界

- YouTube Music 在大陆网络不可用；完整上游音源链路未移植，部分曲目会提示需要签名解密。
- 自建服务器按 Subsonic 协议，不是上游源码移植；上游 GitHub / WebDAV 同步账号与「一起听」
  身份属于元数据同步，非音源登录，未接入。
- 验证止于 CI 编译、R8、打包、ZIP 与 v2 签名证书比对，无真机。
