# Fix-26.5.20-Alpha.20261203.0 重构建说明

本版沿用 `versionName Fix-26.5.20-Alpha.20261203.0`、`versionCode 18` 与固定签名，可直接覆盖安装旧 Fix 版。
本轮只解决「音源、推荐、可播性、输出设备」四条线；**歌词链路一行未改**（用户明确要求）。

## 一、星光音源 / MusicFree 插件

- 内置的是**订阅索引地址**（`plugins.json`），不是任何音源接口：
  `https://gitee.com/maotoumao/MusicFreePlugins/raw/master/plugins.json`
- 首次打开弹出权属声明，未点「同意并导入」前不拉取、不安装任何第三方内容；声明全文按用户提供文本原样展示。
- 导入地址自动清理复制时带进来的空格与换行；也可手动粘贴 `plugins.json` 内容作为兜底。
- 新增独立 WebView 运行时，按 MusicFree 官方 CommonJS 插件协议注入 `module.exports` / `require`，
  提供 `axios`、`cheerio`、`crypto-js`、`dayjs`、`qs`、`he`、`big-integer` 的本地子集实现；
  网络一律经原生 HTTP 桥发出。与洛雪 / LX 脚本是两套协议，互不覆盖、可共存。
- 插件同时提供 `search` 与 `getMediaSource`；搜索页新增「插件」音源，「自定义」筛选不再返回空列表。
- 导入下载、装载、成功/失败数量都在设置面板内的确定性进度条上可见。

## 二、不用搜索，进去就有歌

- 「为你推荐」不再把「最近播放」换个标题摆上来。进入首页后台自动用发现词检索，
  **先把每首的真实直链预先取好**，只把拿到 url 的曲目放上推荐位，点一下直接出声。
- 没有安装插件时也走现有音源自动检索并预取直链；本机下载/本地/收藏曲目优先并入。
- 提供「换一批」轮换发现词，已听过的曲目尽量排除。

## 三、搜得到听不了

- 播放失败换源改为**静默重试**：不再每首都弹「这条链接不可用，已自动切换音源重试」；
  失败后清除该曲的坏链缓存，避免反复命中同一条失效地址，并追加插件 `getMediaSource` 兜底。
- 插件搜索结果在列表展示前后台预取直链；点歌时已有 url 直接走零延迟分支。
- 解析超时、并行取首个有效链接、封面后台补等起播链路沿用上一版修复。

## 四、界面与设备

- 「继续聆听」Hero 卡显示当前歌曲真实封面；无封面才退回装饰圆。
- 本地扫描把 `<unknown>` 归一为「未知艺人」，不再显示原始占位串。
- 输出设备补 `BLUETOOTH_CONNECT` 权限、蓝牙设备名称、Android 12+ 主动 `setCommunicationDevice` 切换、
  切回扬声器、系统蓝牙设置入口；A2DP 本身仍由系统路由。

## 五、明确边界

- 订阅索引与插件脚本由用户自行导入，应用不内置、不代理、不分发任何第三方音源；
  可用性、合规性与版权由服务方和平台规则决定，不提供规避付费 / DRM / 地区限制的能力。
- Gitee raw 在部分网络/站点防盗链下可能返回 403，故提供「手动粘贴索引内容」；
  脚本地址仍由本机下载，个别插件可能因防盗链装载失败，进度条会给出失败数量。
- MusicFree 运行时是官方内置 npm 包的**常用子集**：cheerio 只实现选择器/遍历/属性/文本，
  AES 只提供加密，WebDAV 不支持；依赖冷门 API 的插件可能装载失败，不静默假装成功。
- 验证止于 CI 编译、R8、打包、ZIP 完整性与 v2 签名证书比对；构建环境无真机，
  四音源出声、插件实际检索、蓝牙切换与各 OEM 桌面表现仍需实机确认。
- 歌词解析、振假名、TTML、罗马音、对齐与动画本轮全部未改动。

## 校验

- 包体 6,444,401 字节（约 6.15 MiB）
- SHA-256 `dc57d9b72e96850ee1eb9efe1d971bc9e0ca1f5312c689ed666223f758e34d71`
- ZIP 完整性通过；包内含 `assets/mf_runtime.js` 与三张赞助码原图
- v2 签名证书 DER 与仓库 keystore、旧 Fix 包逐字节一致，可直接覆盖安装

---

## 追加修订（同版本重构建 · 导入后仍搜不到 / 诊断能力）

- **真因修复**：旧版把「运行时」和「插件脚本」分三次 `evaluateJavascript` 注入，脚本顶层的 `const/let` 不进入后续调用的全局词法环境，且 `module.exports` 常被读成空；现在合并为一次注入并 `try/catch` 包裹，脚本语法或依赖错误会回传而不是静默 `{}`。
- **导出探测**：除 `module.exports` 外，兼容 `exports`、`globalThis` 上的 UMD / webpack 导出与 `default`；未找到可识别对象时返回明确错误与脚本 `console.error`、缺失依赖列表。
- **不再静默跳过**：旧版按导入时记录的 `methods` 预过滤插件，装载不全时 `methods` 为空会让全部插件被跳过，表现就是「导入成功但一首都搜不到」。现在逐个尝试 search，失败写日志；启动时自动重新装载已存插件并补全 methods。
- **下载链路**：索引与脚本统一带浏览器 UA / Referer；失败自动切 `raw.gitusercontent.com` 镜像；回传 HTTP 状态与响应摘要，不再把 403 当成「空文件」。
- **连接测试**：设置里新增逐项检查（索引 → 前 3 个脚本下载 → 运行时装载 → `search("热门")` → 已装插件全量检索），✓/✗ 直接显示在面板内，不依赖会被 BottomSheet 盖住的 Snackbar。
- **全局调试日志**：`AppLog` 记录启动、所有网络请求、插件下载/装载/HTTP/search/取流、搜索结果与播放失败；内存 1200 行 + 落盘 `novabeat.log`（2MB 轮转）。设置里可导出 `.log`、可清空。日志不含账号、Cookie 与完整播放直链。
- **搜索提示**：插件/自定义音源返回空时给出「去跑连接测试 / 导出日志」的指向，不再笼统提示换关键词。
- 歌词链路仍未改动；`versionName` 保持 `Fix-26.5.20-Alpha.20261203.0`，`versionCode 18`，固定签名不变。

---

## 追加修订（同版本重构建 · 依据真机 .log 修复插件搜索）

日志结论：12 个插件**下载与装载全部成功**，但每次 `search("热门")` 都 0 条，稳定复现。
错误集中在三类，全部指向「运行时给插件的工具箱形状不对」，不是网络或防盗链：

| 报错 | 插件 | 根因 |
| --- | --- | --- |
| `Cannot read properties of undefined (reading 'get'/'post'/'request')` | bilibili / 猫耳FM / Audiomack / 音悦台 / 快手 | TS 编译产物用 `axios_1.default.get()`，而 `require('axios')` 返回的函数没有 `.default` |
| `(0 , axios_1.default) is not a function` | Youtube / udio | `__importDefault` 取默认导出时形状不匹配 |
| `env.getUserVariables is not a function` | Navidrome | 缺用户变量 API |

**本轮修复**

- `axios` 让同一个可调用函数同时满足三种形态：加 `default`（指向自身）、`__esModule`、完整方法集（get/post/put/delete/head/options/patch/request/getUri/all/spread）、`AxiosError`、`CancelToken.source`、`isCancel`、`Axios`；`create()` 返回的实例同样补齐 `request`/`default`/`interceptors.use` 返回值。
- `require` 对 `axios/lib/...` 子路径一律回落主对象。
- 新增 **XHR 桥**与 **fetch 桥**：自带浏览器版 axios 的打包插件也能发请求，且走原生 HTTP 桥不受 CORS 限制；`rawStatus` 让 4xx/5xx 带 body 正常交给插件判断，axios 语义仍按非 2xx reject。
- 新增 `env.getUserVariables / setUserVariables / getConfig / setConfig`，用户变量存本机 SharedPreferences；设置面板提供「插件用户变量」每行 `key=value` 输入（WebDAV / Navidrome 需要服务器地址）。变量只存本机，日志不记录内容。
- 会话上限 8 → 16，移除时跳过仍有未完成调用的会话，消除日志里的 `i03 was cancelled`。
- 插件整体返回空时**自动回落内置音源**补一批可播曲目，不让用户面对空列表；回落写日志。
- 运行时 `__mfSelfCheck()` 在装载时把 axios / XHR / fetch / 用户变量是否齐全写进日志，连接测试首行直接显示。
- `MF.HTTP` 日志只记 host 与路径，去掉 query，避免 token 泄露。

Node 模拟宿主已验证 13 项：三种 axios 导出形态、create 实例、子路径回落、XHR / fetch 桥、用户变量读取、三条网络链路各自收到响应，全部通过。

歌词链路未改；`versionName` 保持 `Fix-26.5.20-Alpha.20261203.0`，`versionCode 18`，固定签名不变。

---

## 追加修订（同版本重构建 · 播放失败与默认循环）

**依据真机 .log 定位「播放失败 → 正在尝试自动换源 → 之后就放不了」**

- 12 个插件装载与运行时自检全部通过（axios 修复生效），但 `search` 仍普遍 0 条：音悦台域名解析失败、Audiomack 连接被拒、suno 503 且未实现 search、Youtube/Audiomack 超时取消、bilibili 与猫耳FM 的接口返回结构和插件预期不符、Navidrome 未填服务器地址。用户看到的曲目实际来自「插件空结果 → 回落内置音源」。
- **主因**：回落代码把混合结果（网易云 / B站 / 备用 / 本地）统一 `.copy(source = NETEASE)`，B站与备用曲目的 id 被拿去网易云接口解析，取不到链接或拿到坏链，于是触发播放失败与自动换源。现已保留各曲真实 source。
- **文案时序反了**：旧版在所有候选都失败之后才显示「正在尝试自动换源」，用户看到这句时其实已经没有下一次尝试。现在服务只报事实（「音频地址不可用」），由上层在收到错误时先显示「正在尝试自动换源…」，换源结束后给出明确结果。
- **失败后卡死**：`fallbackTried` 每首只换一次且跨会话不清、播放器停在 Media3 错误态不复位，导致再点同一首也放不了。现在用户主动点歌会清标记；换源成功不再清标记以避免「换源→再失败→再换源」循环；失败时 `resetAfterError()` 把播放器复位成可重播状态，播放页出现「重试」按钮。
- **坏链反复命中**：记录失败候选（按去协议归一，http/https 变体一并排除），换源、缓存、解析结果都过滤；重新解析用清空 url 的副本，避免各解析通道把旧坏链原样返回；最近播放改存可播链接。
- 播放失败、换源与手动重试均写入调试日志，便于下次直接定位。

**默认循环**

- 音乐队列默认改为**列表循环 `ALL`**；「为你推荐」点进去的队列默认**不循环 `OFF`**；播客单集播完仍不自动连下一集。
- 用户在播放页手动切换循环模式后，标记「已手动设置」，后续点歌不再被默认值覆盖；`next()` / `prev()` 自动切歌保持当前模式。
- 三个档位（不循环 / 列表循环 / 单曲循环）与图标不变。

歌词链路未改；`versionName` 保持 `Fix-26.5.20-Alpha.20261203.0`，`versionCode 18`，固定签名不变。

---

## 追加修订（同版本重构建 · 全局日志 / 插件搜索节流 / 歌词竞态）

### 全局调试日志

- 文件名改为 `NovaBeat_<设备名>_<yyyyMMdd_HHmmss>.log`，同一台机器多次导出不撞名；设备名做文件名安全化处理。
- 头部写入：会话 ID、应用版本与 versionCode、包名、厂商/型号/设备、Android 版本与 API、ABI、语言、时区、内存级别、日志覆盖范畴与隐私边界。
- 新增覆盖：Activity 生命周期（onResume/onPause/onStop/onDestroy）、页面切换与播放页展开收起、设置变更（倍速/循环/随机）、搜索开始与耗时、收藏、下载、起播/候选切换/换源/重试、Media3 原始错误（errorCode / cause / 域名 / 候选序号）、歌词来源与归属。
- 缓冲 4000 行、4MB 轮转（保留 `.log.1`），导出时附本次导出行数；SimpleDateFormat 改 ThreadLocal，避免多协程并发格式化串线。
- 不含账号、Cookie、完整播放直链与用户文件内容。

### 插件搜索：能装载但搜不到歌的真因与缓解

订阅索引可用，12 个插件全部下载、装载、运行时自检通过。搜不到歌不再是「装不进来」，而是分层原因：

| 类别 | 插件 | 日志证据 |
| --- | --- | --- |
| 大陆网络不可达 | Youtube / Audiomack | 443 连接 10s 超时、IPv6 与 IPv4 均失败 |
| 域名已失效 | 音悦台 | `Unable to resolve host` |
| 服务端异常 | suno | HTTP 503，且该插件本就未实现 search |
| 脚本读的字段与现网返回不符 | bilibili / 猫耳FM | 拿到 7KB / 3KB 响应，但读 `result` / `pagination` 为 undefined |
| 需用户配置 | Navidrome / WebDAV | 未填服务器地址，返回 null 或空数组 |
| 只做歌词 / 榜单 | 歌词网 / 歌词千寻 / 快手 / udio | 返回 4 / 24 字符的空结果 |

App 侧不能修复第三方域名与过期脚本，本版做的是：

- 按 `methods` 过滤，不再对 suno、歌词类调用 `search`（旧日志每次都白跑并各占一次超时）；所有 methods 为空时不过滤，保持兜底能力。
- 单插件 6s、整批 8s 早停，只收已完成的结果；连续 2 次无结果/超时的插件本次启动熔断，重启恢复。
- 日志记录每个插件的耗时、返回长度与 **raw 前 120 字符**，一眼分清是 `[]` 还是风控页。
- 自动推荐加 60s 冷却：旧版 `LaunchedEffect(vm.recent.size)` 每播一首歌就全量重检 12 个插件，日志里同一批搜索重复了五六轮。首页改为仅在推荐为空时补一次，「换一批」跳过冷却。
- 「插件」与「自定义」筛选下插件整体为空时仍回落内置音源（`source=全部` 实测 60 条），不让用户面对空列表。

### 切歌歌词货不对板

`startPlayback()` 后台补歌词只在**发起网络请求之前**校验 `currentTrack?.id`；`music.lyric()` 是 suspend 请求，返回后直接写 `lyrics`，若期间切了下一首，旧歌歌词会覆盖新歌的空歌词。

- 引入 `lyricGeneration` 代次：切歌、播客起播、手动保存/导入歌词都自增；后台任务捕获代次，请求返回后再次比对代次与曲目 ID，不匹配即丢弃并写日志。
- 在线歌词请求加 8s 上限；歌词就位时记录曲名、来源（手动/在线）与字数。
- 按曲名搜词（非网易云曲目）时记录「原名 → 匹配到的歌名/艺人」，便于区分竞态与匹配错歌。

### 关于 NeriPlayer 源码

本版**未合并**。该仓库为 GPL-3.0，另附 Native Source License 的显著署名条件；其「音源登录」不是独立模块，散布在 `:platform`、账号/仓储层、DataStore、登录 UI 与 AppContainer 中，与 NovaBeat 的 Repository / ViewModel / Service 分层不直接兼容，无法整块复制后编译。是否按署名要求逐文件移植，需用户确认口径后再执行。

歌词显示逻辑（TTML / Ruby / 罗马音 / 对齐 / 动画）未改动。
