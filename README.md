# NovaBeat

以 Material 3 为骨、以聚合音源为脉的 Android 音乐播放器：本地、网易云、哔哩哔哩与备用音源，归于同一处聆听。

> 音乐很少只住在一个地方。旧专辑躺在存储的角落，歌单寄存在云端，一段现场演出藏在视频的音频轨里。NovaBeat 不打算再建一座仓库，它做的是把门打开：同一处搜索框，同一条进度条，同一份最近播放。

## 目录

- [项目简介](#项目简介)
- [快速链接](#快速链接)
- [功能概览](#功能概览)
- [安装](#安装)
- [使用](#使用)
- [配置](#配置)
- [音源说明](#音源说明)
- [仓库结构](#仓库结构)
- [技术栈](#技术栈)
- [持续集成](#持续集成)
- [测试与已知边界](#测试与已知边界)
- [获取帮助](#获取帮助)
- [参与贡献](#参与贡献)
- [致谢](#致谢)
- [许可证](#许可证)

---

## 项目简介

NovaBeat 是一款完全使用 Kotlin 与 Jetpack Compose 编写的 Android 原生音乐播放器，当前版本 **26.5.0**（`versionCode = 5`），处于持续维护状态。它把彼此分散的音频来源收敛到同一套搜索、队列与播放状态中，同时保留完整的本地曲库管理。

界面遵循 Material 3 的语义体系，而不是一层圆角与阴影。颜色由角色定义，层级交由排版与留白承担，动效只在状态真正改变时出现。它不追求第一眼的喧哗，而追求第一百次打开时依然顺手。

仓库内附两份 Material 3 设计技能包作为设计契约，见 [`skills/`](skills/)；工程的协作约定见 [`AGENTS.md`](AGENTS.md)。

### 设计取向

- **组件按行为选择，不按外观**。导航、反馈、输入各有其语义归属，形状相似不构成混用的理由。
- **屏幕只依赖语义角色**。色值、字号、圆角与间距收拢在主题层，不在页面里散落魔法数字。
- **无障碍与状态是发布条件**。触控区域、内容描述、明暗适配、缓冲与失败提示，与布局同时完成，而非事后补齐。
- **动效服务于理解**。过渡说明发生了什么；装饰性的喧闹被有意克制。

---

## 快速链接

| 资源 | 位置 |
| --- | --- |
| 版本固化 | [`v26.4.0`](https://github.com/Moirania/NovaBeat/tree/v26.4.0)、[`v26.3.0`](https://github.com/Moirania/NovaBeat/tree/v26.3.0) |
| 设计与修复记录 | [`docs/`](docs/) |
| 构建配置 | [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) |

其中 [`docs/26.4.0-修复清单与备用音源协议.md`](docs/26.4.0-修复清单与备用音源协议.md) 记录了逐条真机反馈的成因与处理，以及备用音源所依据的接口协议。

---

## 功能概览

### 收听

- 四个音源汇入同一搜索与播放链路：本地曲库、网易云音乐、哔哩哔哩、备用音源。
- 本地音乐改由 `DefaultDataSource` 按 URI scheme 分派，`content://` 走 ContentDataSource，不再被当成网络请求。
- 网易云封面经搜索字段、官方详情、weapi、按歌名匹配与备用音源多通道补齐；图片请求带 Referer 与 UA。
- 备用音源、B站与本地歌曲均可显示歌词：先读服务方可能返回的 LRC，再按歌名匹配网易云官方歌词。
- 播放前先解析真实地址，失败时按候选地址逐个重试；主音源不可用时自动回落到备用音源。
- 网易云封面经搜索字段、官方详情与 weapi 多通道补齐，仍缺失时由备用音源的封面兜底，图片淡入显示。
- B 站音频请求携带按域名注入的 Referer、UA 与 Cookie，规避常见的 403 拦截。

### 界面

- 纯 Compose 实现，首页、搜索、音乐库、我的四处导航，配底部迷你播放器与可展开的全屏唱片播放器。
- 状态栏与导航栏透明，图标随明暗模式自动反转，页面切换与唱片旋转采用可中断的平滑过渡。
- 最近播放、播放队列、搜索历史与收藏均写入本机，重启后仍在；音乐库提供现场申请音频权限与重新扫描入口。

### 主题与动效

- 八套内置配色（含动态取色）以两列呈现，另有自定义主题色：HSV 滑块、快捷色板与 HEX 输入均可实时预览。
- 切换明暗模式或配色时，对全部 Material 3 语义色角色做颜色插值，整棵树平滑过渡。
- 进度条提供六种外观与五种动画预设，可自由组合；拖动时只更新本地值，松手才跳转，避免逐帧 seek 造成的卡顿。
- 歌词提供六种呈现方式，含逐字高亮与打字机；点击任意一行即可跳转。
- 倍速 0.5× 至 2.0×、顺序／列表／单曲循环与随机播放，偏好一并持久化。

---

## 安装

### 前置条件

- JDK 17
- Android SDK Platform 36 与 Build Tools 36.0.0
- Android 7.0（API 24）及以上设备
- 仓库自带 Gradle Wrapper，无须另行安装 Gradle

### 构建步骤

```bash
git clone https://github.com/Moirania/NovaBeat.git
cd NovaBeat
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

首次启动请在系统弹窗中授予音频读取权限，也可在「我的」页的音乐库入口点击重新扫描并现场授权。

### 关于签名与覆盖安装

从 26.4.0 起，debug 与 release 构建统一使用仓库内的固定密钥 `app/novabeat-debug.jks`，以保证后续版本可以直接覆盖安装。26.3.0 及更早版本使用的是另一把证书，Android 不允许跨签名覆盖，因此**从旧版升级时必须先卸载旧版**。该密钥仅用于自测分发，请勿用于正式发布。

---

## 使用

1. 在搜索页选择音源并输入关键词；备用音源可进一步选择平台。
2. 点击结果中的歌曲，应用解析地址后开始播放，底部出现迷你播放器。
3. 展开全屏播放器，可切换歌词、调整倍速与循环模式，并在底部一键轮换进度条、动效与歌词预设。
4. 在「我的」页更换配色、开启纯黑模式、自定义主题色，或填写音源凭据以提升可用率。

网易云与 B 站均可匿名使用。Cookie 仅保存在本机，保存后下一次请求即生效；应用不内置任何账号或密钥。

---

## 配置

以下设置均位于「我的」页，保存在本机 `SharedPreferences` 中。

| 设置项 | 默认值 | 说明 |
| --- | --- | --- |
| 明暗模式 | 跟随系统 | 可固定为浅色或深色，深色下可启用纯黑背景 |
| 配色方案 | 动态取色 | 八套预设之一，或自定义 HEX 色值 |
| 备用音源平台 | QQ 音乐 | 对应 `qq`、`wy`、`kg` 三种参数 |
| 备用 API 地址 | `http://qqfun.cn/api/` | 服务方地址可自行替换 |
| 主音源失败自动兜底 | 开启 | 解析失败时按歌名向备用音源重试 |
| 播放倍速 | 1.0× | 0.5× 至 2.0× 共七档 |
| 音源 Cookie | 空 | 网易云 Cookie、B 站 SESSDATA |

---

## 音源说明

| 音源 | 来源 | 说明 |
| --- | --- | --- |
| 本地音乐 | MediaStore | 离线播放，扫描时可现场授权 |
| 网易云音乐 | 官方接口 | 搜索、详情、歌词与 weapi 播放地址解析 |
| 哔哩哔哩 | 官方接口 | WBI 签名、buvid3 指纹、`dash.audio` 音轨与 CDN 请求头注入 |
| 备用音源 | 第三方 `diang` 协议 | 搜索返回列表，按序号取真实播放地址；主音源失败时自动兜底 |

备用音源为第三方公开 HTTP 接口，可用性、稳定性与合规性由服务方决定。应用只做客户端解析，不内置账号或密钥；如服务方返回结构发生变化，请附一条真实响应提交 Issue 以便适配。协议细节见 [`docs/26.4.0-修复清单与备用音源协议.md`](docs/26.4.0-修复清单与备用音源协议.md)。

各平台的版权限制依然存在：网易云的 VIP 与独家曲目可能无法取到链接，B 站少数视频没有独立音轨。此时应用会切换候选地址或提示改用其他音源。

---

## 仓库结构

```text
NovaBeat/
├── .github/workflows/build-apk.yml   # 构建与产物上传
├── app/
│   ├── build.gradle.kts              # 模块配置、版本与固定签名
│   ├── novabeat-debug.jks            # 自测分发用固定密钥
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/donations/         # 收款码原图
│       ├── kotlin/com/novabeat/music/
│       │   ├── data/                 # 模型、音源服务、仓库层
│       │   ├── service/              # 前台播放服务
│       │   └── ui/compose/           # 页面、组件、主题与状态
│       └── res/                      # 图标、字符串、网络安全配置
├── docs/                             # 重构说明与逐版修复记录
├── gradle/libs.versions.toml         # 版本目录
├── samples/compose/                  # 未参与编译的参考实现
├── skills/                           # 两份 Material 3 设计技能包
├── AGENTS.md                         # 协作约定
└── LICENSE
```

`samples/compose/` 是早期工具链评估时留下的参考代码，未接入构建，不作为运行状态依据。

---

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言与构建 | Kotlin 2.1.0、AGP 8.13.0、Gradle Kotlin DSL、JDK 17 |
| 界面 | Jetpack Compose（BOM 2024.12.01）、Material 3、Navigation Compose |
| 图像 | Coil 2.7.0 |
| 播放 | Media3 ExoPlayer 1.2.1、前台服务、StateFlow |
| 异步与序列化 | Kotlin Coroutines 1.9.0、Gson 2.11.0、`HttpURLConnection` |
| 平台范围 | `minSdk 24`、`targetSdk 36`、`compileSdk 36` |

架构保持轻量分层：仓库层统一音源差异，前台服务持有播放器并发布状态，`MusicViewModel` 负责界面状态与本机持久化，Compose 页面只消费语义角色。

---

## 持续集成

推送至 `apk/**` 分支或手动触发时执行 [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)：准备 Android SDK、执行 `assembleDebug`，并把 APK 与构建日志上传为 Actions artifacts。工作流权限为 `contents: read`，产物不再回写仓库分支。

---

## 测试与已知边界

目前的验证由 CI 编译、APK 签名比对与包内容校验构成；仓库尚未引入单元测试、仪器测试或真机自动化。构建环境无法访问国内音源 CDN，也没有可用设备，因此听音结果、拖动手感与动画观感仍需实机确认。

另外需要说明：产物为 debug 签名包，非正式发布版本；备用音源走明文 HTTP，其网络策略在 `network_security_config.xml` 中放开，正式发布前应收敛为仅放行可信域名。

---

## 获取帮助

使用中遇到问题，请在 [Issues](https://github.com/Moirania/NovaBeat/issues) 中说明机型、系统版本、所用音源与复现步骤；若涉及播放失败，附上界面给出的中文提示会更快定位。项目由 [Moirania](https://github.com/Moirania) 维护。

---

## 参与贡献

1. Fork 仓库并创建特性分支。
2. 界面改动请先阅读 [`skills/`](skills/) 中的设计契约与 [`AGENTS.md`](AGENTS.md)。
3. 提交前确保 `./gradlew assembleDebug` 通过。
4. 发起 Pull Request，说明改动动机与验证方式。

音源接口的改动请一并附上真实响应样例；设计改动请说明它改善了层级、可用性还是识别度。

---

## 致谢

界面结构、几何常量与动效语汇取自 [cwuom/NeriPlayer](https://github.com/cwuom/NeriPlayer)（GPL-3.0）：首页分区与歌单卡片、迷你播放器浮动卡片、播放页的封面与歌词分区、底部导航的选中态切换，以及连续曲率圆角形状，均按其源码移植，仅去掉了原工程中与本项目无关的模块依赖。相关文件在源码头部标注了来源。

设计规则参考 [hamen/material-3-skill](https://github.com/hamen/material-3-skill) 与 [skydashnet/material-design-3-ui-skill](https://github.com/skydashnet/material-design-3-ui-skill)，两份技能包以各自许可证收录于 `skills/`。界面图标取自 Google Material Icons，品牌标识取自 Simple Icons，收款码图片由项目自行提供。

---

## 许可证

本项目采用 [GPL-3.0](LICENSE)（SPDX: `GPL-3.0`）。第三方资源与技能包各自遵循其原始许可证，详见 `skills/` 目录。
