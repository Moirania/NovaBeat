# Fix-26.5.20-Alpha.20261203.0 变更说明

沿用仓库、`applicationId` 与固定签名，`versionCode` 18，可直接覆盖安装。本版做三件事：**音源导入反馈完整修复、支持 .js 声明式音源配置、修复起播延迟**。按约定，**卡顿相关的 UI 重组问题本版不动**。

## 一、为什么导入 .js「没有任何提示」

不是没发提示，是提示看不见，而且可能根本没走到解析。

- 根容器用 `LaunchedEffect(vm.snack) { snackHost.showSnackbar(...) }` 统一消费提示，而 `SnackbarHost` 只挂在 `MainScaffold` 的 `Scaffold` 里。设置面板是 `ModalBottomSheet`，Compose 把它放在独立窗口，覆盖在 `Surface` 之上、`Scaffold` 之外，Snackbar 被完全遮住，几秒后自动消失并 `clearSnack()`。影响面覆盖设置页里**所有**操作：音源导入、手动添加、移除、本机音频、媒体库文件夹、昵称与封面。
- 文件选择器 MIME 是 `["application/json", "*/*"]`，部分系统文件管理器只按首项过滤，`.js` 选不中、回调不触发。
- 读取用默认 `bufferedReader()`，非 UTF-8 的 `.js` 会乱码，`JSONObject` 照样失败，同样静默。

### 修复（按「能修尽量修」）

1. 设置面板改为 `Box` 结构，把**同一个** `SnackbarHostState` 的宿主渲染在 sheet 内底部；`MainScaffold` 在 `showSettings` 为 true 时不渲染自己的宿主，保证单一消费者，不抢消息。
2. 新增 `SourceImportState` 与面板内进度卡片：读取文件 / 解析配置 / 校验字段 / 写入音源库四个阶段都有确定性进度条、百分比、阶段文字，结束后保留结果直到用户点「关闭」。手动添加、移除音源、导入本机音频也走这份状态，失败给出**具体原因**。
3. `OpenDocument` 改用单值 `*/*`，按内容判定而非后缀。
4. SAF 读文本显式 UTF-8、去 BOM，出现 U+FFFD 回退 GBK。

## 二、.js 音源配置导入

新增 `JsConfigParser`，只做**文本规范化，不执行脚本**：

- 严格 JSON 直接放行，不做改写；
- 否则支持 `export default {...}` / `module.exports = {...}` / `const cfg = {...}` / 裸对象、`//` 与 `/* */` 注释、单引号字符串、无引号键名、尾逗号；
- 字符串内的 `//`（例如 `https://`）不会被当注释剥掉；
- 多个顶层对象时自动选含 `search` 的那个；
- 含 `function` / `=>` / `require(` / `import ` / `fetch(` / `async` 等可执行逻辑标记的，明确回复「这是带可执行逻辑的 JS 脚本，不是声明式配置，应用不执行第三方脚本」，并提示用「复制 JSON 模板」。

`.json` 与 `.js` 走同一入口，导入完成会标明是从 `.js` 声明式配置导入的。按钮文案从「导入配置 JSON」改为「导入音源配置」。

**如实边界**：这是声明式配置解析，不是插件运行时。带签名、加解密、自定义解析函数的真脚本仍然不支持——这是刻意收敛，避免执行第三方代码与包体积膨胀。

## 三、起播延迟

静态排查定位到的四类根因，逐条处理：

| 根因 | 修复 |
| --- | --- |
| `startPlayback()` 里 `music.cover()` 在 `playOrPending()` 之前执行，缺封面的歌最坏先等 20s | 起播链路只做内存赋值 + 一次服务调用；封面、最近播放、歌词全部后台补，补到封面用 `PlaybackService.updateCover()` 刷新通知与系统媒体卡片，不重新 prepare |
| 网易云 `resolveUrls()` 两个取流接口串行，外层 9s 预算被吃光 | 双通道并行，各带 4s/6s 短超时，`select` 首个有效即返回 |
| 备用音源按平台串行轮询 4 次 + B站串行 | 平台并行 `awaitAll` 取首个有效，各带 3s/5s 短超时 |
| 播放器候选串行重试、http 候选先试常被系统拦截、Media3 默认 2.5s 起播缓冲 | `DefaultHttpDataSource` 5s/8s 超时，候选 https 优先，`DefaultLoadControl` 起播缓冲降到 1.5s |

另外：搜索结果补封面从 12 个串行请求改为并行，避免长时间占住 IO 线程拖慢随后的点歌解析；`Http.get` 增加可配 `connectMs/readMs`，封面补图用 3s/5s；外层解析预算统一从 9s 收到 7s。

**没有动的**：`StyledSeekBar` 的 `withFrameNanos` 波浪相位、播放页 500ms 进度触发的整页重组、切歌时逐字 ICU 拼音转写——这些是上一轮排查出的卡顿源，按约定本版不修。

## 校验与边界

- 验证止于编译、R8、打包、签名一致性与包内容校验。构建环境无真机、连不上国内音源 CDN。
- 起播是否真的变快、真实 `.js` 配置的兼容性、GBK 回退在个别 DocumentsProvider 上的表现、Snackbar 在各厂商系统里的层级，仍需实机确认。
- 在线内容遵循对应平台规则。应用不提供密钥、账号、规避付费 / DRM / 地区限制的方案。本版本不宣称无任何 Bug。

---

## 修订（同版本覆盖，未新增版本号）

用户导入 `sixyin-music-source-v1.0.7洛雪音乐源.js` 后看到「这是带可执行逻辑的 JS 脚本，不是声明式配置」。上一版把提示修到可见了，但脚本仍然不能用。本轮按「完整支持洛雪脚本」重构建，版本号不变。

### 为什么是脚本，不是配置

这份 1.4 MB / 14 行的文件是 obfuscator 混淆的 **LX Music 自定义源脚本**：头部 `@name 六音音源` 等元信息，`_0x4547()` 是字符串表，`_0x264d()` 做 base64 + RC4 运行时解密，接口地址、签名与字段映射都在运行时还原，静态提取不到。它还依赖 `window` 与 `document.getElementsByTagName('script')[0].innerText`（混淆自检），并注册 `globalThis.lx.on('request', handler)`。

沙盒里用 Node 注入 `lx` 宿主后完整执行，拿到它 `send('inited')` 的声明：

```
status:false, sources: kw / kg / tx / wy / mg
每个源的 actions 都只有 ["musicUrl"]，qualitys 为 128k / 320k / flac / flac24bit 的子集
```

即：**脚本不提供搜索，只负责按歌曲信息补播放直链**，与官方自定义源协议一致。

### 实现

- 新增 `LxScriptHost`：用 Android 系统 WebView 作为运行时（零新增依赖、包体积不变、V8 与脚本目标环境同源）。宿主页面自带 `<script>` 标签满足自检；所有 WebView 操作在主线程，`@JavascriptInterface` 回调跨线程回 JS，网络请求在 IO 线程池。
- 按官方规范注入 `globalThis.lx`：`EVENT_NAMES`、`env='mobile'`、`version`、`on`、`send`、`request`、`utils`、`currentScriptInfo`。`on('request')` 的 handler 返回 Promise，由 JS 层 `__nbInvoke` 的 `.then` 把结果回传宿主；`send('inited', { sources })` 用于判定脚本有效并展示它支持的平台与动作。
- `lx.request` 支持 `method` / `headers` / `body` / `timeout`，`lx.utils` 提供 `buffer.from` / `bufToString` 与 `md5` / `randomBytes` / `aesEncrypt` 纯本地计算。`rsaEncrypt` 未实现公钥解析，如实返回空。
- 新增 `LxSourceStore`：脚本正文写 `<id>.js`，元信息写 `index.json`，设置里可启用/停用、选默认平台（wy/tx/kg/kw/mg）与音质（128k/320k/flac/flac24bit）、移除脚本。
- 导入流程：`.json` 严格配置 → `.js` 声明式配置（`JsConfigParser`，不执行代码）→ 命中 `@name` + `EVENT_NAMES`/`musicUrl` 特征的按 LX 脚本装载；进度卡片新增「初始化脚本运行时（WebView）」阶段，成功显示脚本名、版本、支持平台与动作，失败给出具体原因。
- 取流：新增 `scriptResolve()` 作为**第三条并行通道**，把 NovaBeat 搜索到的 Track 映射成洛雪 `musicInfo`（`songmid` 优先用平台原始 id，`source` 按来源映射到 wy/tx/...），调用 `action:'musicUrl'`。脚本取不到链时自动回退现有音源，不阻塞起播。
- R8 补 `@JavascriptInterface` 方法名与 `LxScriptSource` 反射字段的 keep 规则。

### 能力边界（如实）

- 脚本是用户主动导入的第三方代码，只获得「按它指定的 URL 发 HTTP 请求」与本地计算能力；不接触文件、账号、Cookie 或应用内部对象，`allowFileAccess` / `allowContentAccess` 关闭。
- 脚本自己的服务端是否在线、是否需要签名或会员、返回什么码率，由服务方决定。应用不提供密钥、账号或规避付费 / DRM / 地区限制的方案。
- `songmid` 对网易云数字 id 最可靠；其它平台的 id 不是洛雪体系的 songmid，脚本可能取不到链，这是预期回退而不是故障。
- 验证止于编译、R8、打包、签名一致性与包内容校验。构建环境无真机、连不上音源服务端：**脚本是否真的能出声、WebView 在各厂商 ROM 上的初始化、1.4 MB 脚本经 `evaluateJavascript` 的装载耗时**都需实机确认。

