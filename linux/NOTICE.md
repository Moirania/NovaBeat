# 署名与许可说明 · NovaBeat Linux

## 本项目

NovaBeat Linux 是 [Moirania/NovaBeat](https://github.com/Moirania/NovaBeat)（GPL-3.0）的
桌面分支，与 Android 版 `Fix-26.5.20-Beta.20261203.2` 同源。本分支同样以 **GPL-3.0-or-later**
发布，源码随分发包一并提供。

## 使用的第三方源码

### NeriPlayer（GPL-3.0-or-later）

- 项目：https://github.com/cwuom/NeriPlayer
- 原作者：cwuom / ouom
- 使用的部分：
  - `NeteaseCrypto` 的 weapi 加解密（AES-CBC 双层 + RSA 无填充、公钥与常量、BASE62 随机密钥）
    移植到 `Netease.java`，仅把 `org.json` 换成本工程的 `Core.Json`。
  - `BiliStreamHeaders` 的 B站拉流请求头规则（PC Chrome 124 UA、无斜杠 Referer、Range 保留、
    Akamai 域不携带 Cookie、镜像域名判定）移植到 `Core.StreamProxy` / `Bili.java`。
  - `BiliStreamUrls.prioritizeBiliStreamUrls` 的候选排序（upos 主站优先于 mcdn / mountaintoys 镜像）
    移植到 `Bili.prioritize`。
- 上游明确声明：项目仅供学习研究，不提供媒体内容、密钥、规避付费 / DRM / 地区限制的方案，
  在线功能依赖用户在对应平台的账号授权，会员或受限内容须遵循原平台规则。本分支沿用该边界。
- NeriPlayer 及原作者不为本项目提供背书、认证或担保。

### MusicFree 插件订阅

- 索引：https://gitee.com/maotoumao/MusicFreePlugins/raw/master/plugins.json
- 由用户自行导入，应用不内置、不分发插件脚本，不对插件内容的合法性、真实性、安全性及
  权属状态作任何明示或暗示的保证。首次导入前会展示权属声明。

## 设计参考

Material 3 / M3 Expressive 的组件语义参考 `mfskys/M3E-Skills`（Apache-2.0）与
`abhixv/google-m3-expressive-design-skill`（MIT）。这两份资料仅作开发期参考，未随应用分发。
Web 端只用基础 M3 语义（成对颜色角色、容器分组、组件按行为选择、48dp 触控区），
不宣称实现了 Android 专属的 Expressive 组件；具体 dp / 圆角 / 间距为设计决策，非 M3 规范值。

## 运行时依赖

零第三方依赖。仅需 JDK/JRE 11+（用到 `jdk.httpserver`、`java.net.http`、`java.crypto`）。
`ffmpeg` 与 `qrencode` 为可选外部命令，缺失时分别降级为「双文件」与「链接文本」。
MPRIS 桥需要 `python3-dbus` / `python3-gi`，不可用时静默跳过。
