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
