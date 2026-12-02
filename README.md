# NovaBeat

音乐与播客汇于同一处聆听的 Android 应用。以 Material 3 Expressive 为设计体系，聚合本地音频、网易云音乐、哔哩哔哩与备用音源，并提供 RSS 播客订阅与离线收听。

## 目录

- [项目简介](#项目简介)
- [功能](#功能)
- [前置条件](#前置条件)
- [构建与安装](#构建与安装)
- [使用](#使用)
- [配置](#配置)
- [项目结构](#项目结构)
- [技术栈](#技术栈)
- [持续集成](#持续集成)
- [测试与验证](#测试与验证)
- [已知边界](#已知边界)
- [获取帮助](#获取帮助)
- [贡献](#贡献)
- [致谢](#致谢)
- [许可证](#许可证)

## 项目简介

NovaBeat 27.0.0 是在本仓库中从零重写的版本：旧的 ViewBinding 界面、XML 布局、旧依赖与旧播放服务全部移除，工程按 UI、ViewModel、Repository、Service 四层重建，沿用仓库容器、`applicationId` 与固定签名，因此可直接覆盖安装。

应用同时服务两条内容线。音乐侧把四个音源收进同一个搜索与播放队列；播客侧由用户自行添加公开 RSS 或 Atom 订阅地址，解析节目与单集并支持下载。界面遵循 Material 3 Expressive：表达性主题、弹簧动效、八档形状、四十八个语义颜色角色、强调排版与 Android 12 以上的 Monet 动态取色。

## 功能

- 音乐播放：本地 MediaStore、网易云官方接口、哔哩哔哩 WBI 签名检索与 dash 音频、备用音源；统一队列、后台播放、通知与锁屏控制、倍速、循环、随机、LRC 歌词。
- 播客：自行添加 RSS 或 Atom 源、节目详情与单集列表、订阅、播放历史、断点续听、单集下载、倍速 0.5 至 2.0、快退 15 秒、快进 30 秒、睡眠定时。
- 音乐库：收藏、歌单、订阅、下载、最近播放、本地音乐、播放历史，均由 Room 持久化。
- 发现与搜索：排行榜、最新发行、编辑精选、分类、播客榜单、搜索历史、热门搜索、实时建议与音源筛选。
- 外观：浅色、深色、跟随系统，Monet 动态取色，减弱动态效果，宽屏导航栏与双栏结构。
- 全局迷你播放器，点击展开对应的全屏音乐或播客播放页。

## 前置条件

- Android Studio 与 Android Gradle Plugin 9.1.1
- Gradle 9.3.1
- JDK 17
- Android SDK Platform 37、Build Tools 36.0.0
- 设备或模拟器 Android 9（API 28）及以上

## 构建与安装

```bash
git clone https://github.com/Moirania/NovaBeat.git
cd NovaBeat
./gradlew assembleDebug
```

产物位于 `app/build/outputs/apk/debug/`。debug 包使用仓库内固定签名，可与 26.4.0 及之后的版本覆盖安装，无需卸载。

也可直接下载 Releases 中的 APK。首次启动会请求音频读取权限；Android 13 及以上还会请求通知权限，用于前台播放服务。

## 使用

1. 在首页搜索框或发现页发起检索，可指定音源或跨音源聚合。
2. 点选结果开始播放；示例条目会明确标注且不带真实音频，不伪装成在线内容。
3. 播客页点「添加订阅」填入公开 RSS 或 Atom 地址，解析成功后进入节目详情查看单集。
4. 音乐库可扫描本地音频、创建歌单、收藏曲目、管理下载与查看历史。
5. 点底部迷你播放器展开全屏播放页；播客播放页与音乐播放页结构不同，分别提供章节式控制与歌词、队列、设备输出提示。

## 配置

设置位于首页右上角，写入 DataStore，仅保存在本机。

| 项 | 用途 |
| --- | --- |
| 网易云 Cookie | 可选，用于提高检索与音频链接可用率 |
| 哔哩哔哩 SESSDATA | 可选，用于提高音频码率与降低风控拦截 |
| 备用音源地址 | 第三方 HTTP 接口，默认 `http://qqfun.cn/api/`，可替换 |
| 主题与动态取色 | 浅色、深色、跟随系统；Android 12 以上 Monet |
| 减弱动态效果 | 非必要动画退化为即时状态 |

在线内容遵循对应平台规则。应用不提供密钥、账号、规避付费、DRM 或地区限制的方案；会员与独家内容可能返回空链接，界面会给出中文提示并尝试备用地址。

## 项目结构

```
app/src/main/kotlin/com/novabeat/music/
├── core/model/         领域模型与明确标注的示例数据
├── data/
│   ├── local/          Room 数据库与通用记录表
│   ├── remote/         四个音源协议与 RSS 解析
│   ├── repository/     音乐、播客、音乐库三个 Repository
│   └── settings/       DataStore 用户设置
├── di/                 手动依赖容器
├── download/           下载到应用私有目录
├── service/            Media3 前台播放服务
└── ui/
    ├── theme/          颜色、排版、形状、Expressive 主题
    ├── components/     封面、区块标题、表达性容器、迷你播放器
    ├── screens/        首页、发现、播客、详情、音乐库、搜索、双播放页、弹层
    └── NovaBeatViewModel.kt
```

## 技术栈

Kotlin、Jetpack Compose、Material 3 1.5.0、AndroidX Media3、Room、DataStore、Coil、Kotlin Coroutines、Gson、KSP。架构为 MVVM，UI 与业务逻辑分离，数据层经 Repository 进入 ViewModel。

工具链说明：Material 3 Expressive 的完整组件集要求 material3 1.5.0 及以上，其 AAR 元数据要求 AGP 9.1.0 与 compileSdk 37，因此本版本使用 AGP 9.1.1、Gradle 9.3.1、Compose BOM 2026.11.01。AGP 9 内置 Kotlin 支持，工程不再单独应用 `org.jetbrains.kotlin.android`。

## 持续集成

push 到 `apk/**` 分支或手动触发时运行 `assembleDebug`。产物只上传为 Actions artifacts，工作流权限为 `contents: read`，不回写 APK 到 git 分支。

## 测试与验证

当前验证覆盖：Gradle 编译、Kotlin 编译、Room KSP 代码生成、资源合并、APK 打包与 v2 签名一致性、包内资源完整性。

尚未覆盖：真机听音、动画手感、四音源 CDN 连通性、播客订阅源兼容性、200% 字号与屏幕阅读器遍历。构建环境没有设备，也连不上国内音源 CDN，因此这些结论不能由编译结果推导。

## 已知边界

- 示例数据全部标注「示例」，没有虚构接口；无真实接口时的分类、推荐位与排行榜使用本地示例。
- 播客内容只来自用户自行填写的公开 RSS 或 Atom 地址，不内置节目目录或第三方聚合接口。
- 推荐位当前为静态示例，尚未接入基于收藏与历史的推荐算法。
- 设备切换、音量入口在界面中给出状态提示，未接入投屏设备发现。
- 共享元素过渡以容器转场与封面淡入淡出实现，未使用实验性共享元素 API。
- 未启用 R8，debug 包体积偏大；release 混淆与裁剪需要补齐 keep 规则后另行验证。
- Hilt 未接入，使用手动依赖容器；这是工程决策，不是设计规范要求。

## 获取帮助

在 Issues 中说明设备型号、Android 版本、所用音源或订阅地址、曲目与复现步骤。音源相关问题请同时说明是否为会员或受限内容。

## 贡献

欢迎提交问题与改进。涉及设计数值时，请先阅读 `AGENTS.md` 中的来源契约：Material 规范未发布的数值须标注为设计决策，不得作为规范值陈述。

## 致谢

设计数值与组件契约参照 `mfskys/M3E-Skills`（Apache-2.0）与 `abhixv/google-m3-expressive-design-skill`（MIT），仅作为开发期参考，未随应用分发。播客与多源播放器的产品形态参考 `cwuom/NeriPlayer`（GPL-3.0）的公开说明。界面布局的产品语义参考音乐流媒体播客板块的结构，不含其品牌资产、封面与真实艺人数据。

## 许可证

GPL-3.0-only，详见 [LICENSE](LICENSE)。
