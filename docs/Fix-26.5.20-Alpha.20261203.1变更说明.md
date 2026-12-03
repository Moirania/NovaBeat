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

## 六、歌曲列表扩容与自定义列表（同版本重构建追加）

- **推荐池**：首页「为你推荐」条数可设 30 / 50 / 100（默认 30，原来固定 8）；预取上限随条数
  放大到 `min(条数×2, 90)`，并发限 6 避免限流。
- **搜索分页**：B站 WBI 检索一次并发拉 3 页（每页 30 条），不再只有 20 首；结果按「每页条数」
  （10/20/30/50）增量显示，底部「加载更多」逐页展开。
- **自定义推荐池**：开关后可填多行发现关键词、勾选参与检索的音源（默认网易云+B站）、
  选择是否混入媒体库文件夹的本地曲目；生成结果直接当首页推荐。
- **B站 BV / 收藏夹导入**：设置页粘贴 BV 号、视频链接、带 `fid=`/`media_id=` 的收藏夹链接
  或纯数字 ID → 展开全部分 P / 收藏曲目 → 逐条勾选 → 「加入推荐池」（存本机）或「加入播放队列」。
  搜索框直接输入 BV 号也会展开该视频的逐 P 列表。
- **分 P 播放**：Track id 支持 `bili_BVxxx|<cid>`，取流按 cid 精确定位，不再永远播 P1。
- **B站音视频双模式**：设置页「显示视频画面」开关。关闭时取 `fnval=16` 的 `dash.audio`
  纯音频；开启时取 `fnval=0` 的 `durl` 合并流（音视频同轨），播放页用 `SurfaceView` 绑定同进程
  Media3 `ExoPlayer` 显示画面。切换会清空直链缓存，重新点歌生效；非视频模式起播时解绑画面。

边界：dash 的 video 轨无声，所以视频模式用合并流，清晰度受平台与 Cookie 限制；
收藏夹非公开内容需用户自己的 B站 Cookie；视频模式在后台/锁屏时不保留画面 Surface。

## 七、播放链路修复（同版本第二次重构建，依据 V2164A 实机日志）

日志证据：22:22:42 起播到 22:26:11，**每一条** `*.bilivideo.com` / `*.mountaintoys.cn` 直链都返回
`Media3 error code=2004 / Response code: 403`；9 条候选逐条 prepare，每条 403 要等 3~4 秒，
一轮 30 秒以上，之后自动换源再来一轮。B站扫码在 22:24:03 成功拿到 SESSDATA，
但 Cookie 只用于 `api.bilibili.com` 请求，**从未进入播放器**。同时冷启动 8 秒内打出上百个请求
（3 页 B站检索 + 推荐池 90 条预取 + 12 个插件预热），用户点歌时全部排队。

### 1. 逐文件移植 NeriPlayer 的 B站拉流层（不是仿照，是上游源码）
- `BiliStreamUrls.kt`、`BiliStreamCredentialInterceptor.kt`：与上游逐字一致落盘，保留原包名。
- `BiliStreamHeaders.kt`：逐行移植 `ConditionalHttpDataSourceFactory.buildBiliDataSpec()` 的 B站分支，
  去掉上游的 `BiliCookieRepository` / YouTube / 统计 / `ServerAwareHttpDataSource` 依赖，
  凭据改由本机设置传入。该类整块复制进单模块工程编译不过，故只搬 B站分支并注明来源。
- `media3-datasource-okhttp` 替换 `DefaultHttpDataSource`，重定向逐跳保留请求头；
  `BiliStreamCredentialInterceptor` 在网络层防止 Cookie 被带到非 B站重定向域。

旧实现与上游的四处关键差异，正是 403 的根因：

| 项 | 旧 NovaBeat | 上游 / 本版 |
| --- | --- | --- |
| headers | `setHttpRequestHeaders(h)` 用新 map **覆盖**，丢掉 Media3 生成的 `Range` | `LinkedHashMap(dataSpec.httpRequestHeaders)` 保留后注入 |
| Referer | `https://www.bilibili.com/`（带斜杠） | `https://www.bilibili.com` |
| UA | Android Chrome 120 | PC Chrome 124 |
| Cookie | 完全没注入播放器 | https + 非 Akamai 域注入登录 SESSDATA |
| 域名判定 | 只认含 `bili` 的 host | `bilivideo.com` / `bilivideo.cn` / `mountaintoys.cn`（日志里那条 `edge.mountaintoys.cn` 正是漏网） |

另外补齐：海外 COS (`upos-sz-mirrorcosov`) 无 Range 时加 `bytes=0-`；候选按上游
`prioritizeBiliStreamUrls` 排序（upos 主站优先）；`updateBiliCookie()` 在设置变化、服务绑定、
扫码成功三处同步登录态。视频模式的 `durl` 合并流走同一 DataSource，同样受益。

### 2. 延迟
- 失败后不再 9 条串行：并发 `Range: bytes=0-1` 预检剩余候选（2 字节、3s 超时），只把 200/206
  的排到前面，一次探测取代 8 次超时等待。
- OkHttp connect/read 超时 3s / 6s（原 5s / 8s）。
- 冷启动削峰：推荐预取上限 90 → 40、并发 6 → 3、延迟 1.2s 启动；插件预热错峰到首帧后 2.5s；
  搜索预取并发 4 → 3；**用户点歌立即 cancel 后台预取 Job**，把网络让给这一次起播。

### 3. 边界
修复依据的是上游真实源码与实机日志的错误码，但判定 `403` 是否彻底消失仍需真机复测：
部分 B站 CDN 可能对 UA / Referer 之外的参数（时效签名、地区）另有校验。视频画面是否出现
同样需要实机确认——日志里这一轮没有视频模式的记录。若仍有个别 403，导一份新日志即可看到
预检留下的可用直链数与失败 host。

## 八、视频画面：比例自适应与黑屏修复（同版本第三次重构建）

用户口径：横屏视频本来就是 16:9，不需要让用户手动选 4:3 / 1:1 之类；真正要适配的是
**B站的竖屏（9:16）稿件**，也就是「刷视频那种」。上一版 `SurfaceView` 直接 `fillMaxSize()`
铺满整个播放页，竖屏稿件被压扁或整屏黑。

### 1. 黑屏的真因（不只是比例）
旧视频模式只请求 `fnval=0` 的 `durl` 合并流。B站新版稿件经常 **durl 为空、只给 dash 分离流**，
解析返回空列表后代码回退到 `resolveByQuery` / 纯音频 `dash.audio` —— 播放有声音，但
`SurfaceView` 收不到任何视频轨，于是整屏黑。比例怎么调都救不了。

现在 `fnval=0` 拿不到 durl 时，改请求 `fnval=16` 的 `dash.video` + `dash.audio`，用
`MergingMediaSource(ProgressiveMediaSource.Factory(...))` 拼成一条带声带画的媒体源
（`PlaybackService.playPair`）。两条流共用上一轮移植的 NeriPlayer B站请求头 / Cookie /
Range 链路。合并流失败时退化为纯音频，并在日志标注，不再停在黑屏。

### 2. 比例自适应（只有两档，不堆选项）
- **自适应（默认）**：`Player.Listener.onVideoSizeChanged` 上报 `VideoSize`，按
  `width / height * pixelWidthHeightRatio` 算真实比例，`unappliedRotationDegrees` 为 90/270
  时交换宽高。横屏稿件得到约 1.778，竖屏稿件得到约 0.5625。播放页用 `BoxWithConstraints`
  在可用区域内取最大内接矩形居中：**横屏按 16:9 上下留边，竖屏按 9:16 竖向铺开**，不拉伸。
  日志会写 `视频尺寸 WxH par=… rot=… → 比例 …`，方便核对识别是否正确。
- **铺满裁剪**：容器填满播放页，播放器 `VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING`，
  像刷短视频那样无黑边、裁掉四周。

去掉了 16:9 / 4:3 / 1:1 三个手动档位——按用户口径，横屏默认 16:9 不需要选，
竖屏靠自动识别，留两档就够。

### 3. 边界
`fnval=16` 返回的 `.m4s` 是 fMP4 分片，Media3 用 `FragmentedMp4Extractor` 按 progressive 读；
编译与包内容已验证，但**各稿件实际能否解码出画面仍需真机确认**。若个别视频仍黑，
导一份日志看有没有 `视频尺寸` 那行：没有 = 还是没拿到视频轨（接口/版权限制），
有但比例不对 = `onVideoSizeChanged` 上报值需要再校准。

## 九、B站部分视频仍黑屏 / 403：CDN 线路与设备横屏（同版本第四次重构建）

用户实机日志（23:28）给出两条关键记录：

```
Media3 错误 code=2004 host=xy183x247x185x31xy.mcdn.bilivideo.cn cause=pb1: Response code: 403
Media3 错误 code=2004 host=xy58x144x144x30xy.edge.mountaintoys.cn cause=pb1: Response code: 403
... 换源无果，已复位等待重试
```

两条都是【4K Hi-Res】/【无损HiRes】稿件，且都是 **`候选 1/1`**。所以这次不是比例问题，
是**取流只拿到一条最低优先级的 CDN 镜像地址，403 后没有任何可换的线路**，播放器停在错误态，
视频模式下的 `SurfaceView` 收不到帧、又盖住了封面，于是上半屏整块黑。

### 1. 为什么会拿到镜像地址
旧 `resolveVideoUrl` / `resolveUrls` 只请求一次 `fnval=0&fourk=1`（或 `fnval=16`），
且只取 `durl[0].url` / `dash.audio[0].baseUrl`，backup 基本没收；播放器因此 `候选 1/1`。
B站对高码率稿件常返回 `xy*.mcdn.bilivideo.cn`、`xy*.edge.mountaintoys.cn` 这类 IP 化镜像，
上游 `prioritizeBiliStreamUrls` 给它们的评分最低（1/2），`upos-*.bilivideo.com` 主站才是 3。

### 2. 多档 playurl + 全 backup + 主站优先
`BilibiliApi.streamSet()` 依次试四档：
`(fnval=16, fourk=1, qn=127)` → `(16, 0, 80)` → `(0, 0, 64)` → `(0, 0, 16)`，
优先走 WBI 签名端点 `/x/player/wbi/playurl`，失败回退旧端点。每档把
`durl` / `dash.video` / `dash.audio` 的 `url` / `baseUrl` / `backupUrl` / `backup_url`
全部收齐，用上游 `prioritizeBiliStreamUrls` 把 `upos` 主站排到镜像前面，去重后交给播放器。
纯音频、视频合并流、dash 分离流三条链路共用这份结果。播放器的候选轮换与并发预检从此有真正可换的线路。

### 3. 403 时先降档重取，而不是按曲名换源
`handlePlaybackError` 对 B站 403 / Source error 先调 `streamSet` 拿低码率 `durl` 或主站 backup，
排除已失败 URL 后直接起播；`dash` 情形重建多组 `(video, audio)` 线路。
旧逻辑跳到 `resolveByQuery` 按曲名模糊搜，拿不到原稿件的视频轨，所以「换源无果 + 黑屏」。

### 4. dash 分离流也能换线路
`PlaybackService.playPair` 现在接多组候选（最多 4 路 video × 3 路 audio），
`onPlayerError` 在分离流模式下只换下一组 CDN 线路，**不退回纯音频**（退回就又黑屏）。

### 5. 失败时不再整屏黑
播放页视频层加 `vm.playbackError == null` 条件：起播失败立即撤掉 `SurfaceView`，
回退显示封面 / 歌词，控制区仍给出错误提示与「重试」。

### 6. 设备横屏 / 竖屏（澄清口径）
上一轮做的是**视频内容比例**自适应（横屏 16:9、竖屏 9:16），**不是设备旋转后的布局**——
这点之前没说清。本轮补设备方向适配：播放页用 `BoxWithConstraints` 判断
`maxWidth > maxHeight * 1.15`：
- **横屏**：`Row` 分栏，主视觉（封面 / 视频 / 歌词）在左 `weight(1f)`，标题、进度条、播放控制与底部操作在右固定宽度（`min(W*0.42, 360dp)`），不再把所有内容塞进一根竖列导致底部按钮被高度裁掉；视频容器仍按真实比例在左侧区域内接。
- **竖屏**：保持原来的单列 `Column`，布局不变。

### 边界
`mcdn` / `edge` 镜像的 403 由 B站 CDN 侧决定；本版靠「收全 backup + 主站优先 + 降档」提高命中率，
不能保证每个稿件都拿到可播线路。WBI 签名端点在各 ROM / 网络下的返回、横屏分栏的观感、
以及 `.m4s` 分片能否解码出画面，仍需真机确认。若仍黑，看日志有没有 `视频尺寸` 那行与
`候选 N/M`：N/M 大于 1 但仍全失败 = CDN 全线不可用；等于 1 = playurl 没返回 backup。

## 十、渲染问题定位：纯音频缓存短路了视频链路（同版本第五次重构建）

用户实机导出两份日志（OPPO OPD2101 / vivo V2164A），这次定位到**确定的因果**，不再是猜测。

### 日志里的分界线

能出画面的每一次点歌，链路是完整的：

```
durl 为空，dash 分离流 24 组候选
起播 … / B站，6 条候选
dash 分离流合并起播 …，12 组候选（403 自动换线路）
视频尺寸 1920x1080 par=1.0 rot=0 → 比例 1.778
```

黑屏的每一次都缺了后两行，只剩：

```
预取直链 12/12 条：列表内点歌可直接起播
起播 【Minecraft×反乌托邦】… / B站，1 条候选
play() …，传入 1 条地址
```

vivo 日志里同一首「根本就没有这样嘟歌！」最有说服力：
`00:07:57` 走 dash 合并起播并成功上报 `视频尺寸`，`00:08:02` 再点同一首就变成
`起播 … 6 条候选` + `play()`，**无任何 dash 日志、无视频尺寸**。
OPPO 那份 165 行里也全程没有 `视频尺寸`，只有 `起播 1 条候选` + `play()`。

### 根因
`resolvedCache` 存的一律是**纯音频**直链：搜索结果预取写的是 `dash.audio`，
视频模式 dash 分支为了让 `select` 通道胜出也返回了 `st.audio.take(6)` 并被写入同一缓存。
`playTrack` 开头只要命中 `directOk / cachedOk` 就 `startPlayback(track, cached)` 直接返回，
**完全绕过视频取流**。于是：有声音、`SurfaceView` 收不到视频轨、上半屏整块黑。
「部分视频正常、部分不正常」= 有没有命中缓存，跟稿件本身无关。

另有一处竞态：视频通道要打 2~4 次 playurl，常比「按曲名换源 / 插件」慢，
旧 `select` 会被更快的纯音频通道抢走，同样造成有声音无画面。

### 修复
1. **视频模式专用缓存**：`videoPairCache` / `videoCombinedCache` 单独存 (video,audio) 组与合并流；
   `playTrack` 在 B站视频模式下**绝不复用** `resolvedCache` 与 `track.url`，命中视频缓存仍零网络起播。
   切换视频模式 / 手动重试会清空两份缓存。
2. **禁用 select 抢跑**：视频模式只等视频通道出结果，为空才允许音频兜底并记日志。
3. **不回写音频缓存**：视频模式解析成功后不再写 `resolvedCache`，避免污染后续点歌。
4. **AVC 编码优先**：B站 `dash.video` 混有 AVC / HEVC / AV1，老手机与部分平板的 MediaCodec
   硬解不支持后两者，音频照播、画面永远不出来。按 `codecs` 打分，AVC 排前，其余编码留作候选。
5. **解码超时换线路**：起播 dash 后 3.5 秒仍未收到 `onVideoSizeChanged`，自动切下一组
   `(video, audio)` 线路/编码，直到出画面或候选耗尽，并写日志
   `视频轨未就绪，自动切换下一组线路 …（编码兼容）`。
6. **画面容器与层级**：去掉满屏 Dp 的硬算，改用 `Modifier.aspectRatio(target)` 由 Compose
   在父约束内取最大内接矩形，平板 / 横屏分栏下不会被裁切或拉伸；
   `SurfaceView.setZOrderMediaOverlay(true)` 避免部分 GPU 合成下被窗口背景盖住。

### 边界
平板没有导出日志，第 4~6 条是按设备差异做的通用兼容，不能凭日志确认平板上具体是哪一种表现；
若平板仍异常，请从平板导一份日志，看有没有 `视频尺寸` 与 `视频轨未就绪` 两行即可定位。
`mcdn` / `edge` 镜像的 403 仍由 B站 CDN 侧决定。验证止于编译与包内容，无真机。
