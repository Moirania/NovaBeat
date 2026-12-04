# NovaBeat Linux

> 本地 JVM 服务 + 网页壳 · 纯 Java 11 零第三方依赖 · 与 Android 版 `Fix-26.5.20-Beta.20261203.2` 同源

把 Android 侧已验证的音源逻辑搬到 Linux：**本地 JVM 服务**负责所有网络请求、加解密、
取流代理与下载，**网页壳**负责界面与播放。浏览器不直连任何音源 CDN，因此不会被 CORS、
Referer 校验和登录 Cookie 拦住。

```
./build.sh && ./novabeat
# 或 java -jar dist/NovaBeat-Linux-*.jar --no-browser --port 18732
```

服务只绑 `127.0.0.1`，默认端口 `18732`，启动后自动打开浏览器（无桌面会话时退回 `xdg-open`）。
`Ctrl+C` 退出。

---

## 为什么是这条路

Android 版深度依赖 Media3 前台服务、MediaStore / SAF、Room / DataStore、系统 WebView 脚本运行时
与 SurfaceView，构建链是 AGP → 只能出 APK。完整 Compose Desktop（A 路线）要重写播放层、数据层
和 JS 运行时，工程量接近重写。本版把**几乎能直接搬的部分**（音源解析、weapi 加密、WBI 签名、
LRC 清洗、B站取流头与候选排序、推荐/下载逻辑）抽到本地服务，UI 换成网页，是能最快在 Linux 上
真正出声的形态。

A 路线的 Compose Desktop 工程骨架仍可后续叠加：本分支 `com.novabeat.desktop.*` 不引用任何
Android API，可直接作为 `commonMain` 的业务层复用。

---

## 功能

### 音源

| 源 | 搜索 | 播放 | 说明 |
|---|---|---|---|
| 本地音乐 | ✅ | ✅ | 扫描 `~/Music` 与自定目录，`file://` 走本地代理，支持拖动进度 |
| 网易云 | ✅ | ✅ | weapi 加密（NeriPlayer 源码移植）、`/api/song/url` + `/weapi/.../player/url` 双通道、在线 LRC |
| 哔哩哔哩 | ✅ | ✅ | 见下节 |
| 自定义音源 | ✅ | ✅ | 声明式 JSON / `.js` 配置：`{query}` 模板 + `list` 数组路径 + `fields` 字段映射，**真正可搜** |
| 自建服务器 | ✅ | ✅ | Subsonic REST `search3` + `stream`，适配 Navidrome 等 |
| 网易云 CLI | ✅ | ✅ | 调用本机 `ncm-cli`（官方开放平台）；需用户自行安装/入驻，详见下节 |
| MusicFree 插件 | ⚠️ | ❌ | 订阅索引导入、脚本下载与**连接测试**可用；Linux 版未接 JS 运行时，**不执行插件检索** |

「全部」搜索并行请求各源并在结果里标注来源与耗时。

### B站（整包带过来）

- **WBI 签名**：`nav` 取 `img_key/sub_key` → MIXIN 表重排 → `w_rid`；失败回退旧 `search/type` 端点
- **匿名指纹**：`buvid3` / `buvid4` / `b_nut` / `_uuid`
- **扫码登录**：`qrcode/generate` + 1.5s 轮询 `qrcode/poll`，成功把 SESSDATA 等写本机；
  也可手动粘 Cookie。检测到 `qrencode` 时直接在页面画终端二维码
- **BV / 收藏夹导入**：识别 `BV…`、`fid=`/`media_id=`、纯数字收藏夹 ID，展开 `view` 全部分 P，
  按 `cid` 精确取流，不会永远播 P1
- **四档 playurl**：`(16,1,127) → (16,0,80) → (0,0,64) → (0,0,16)`，WBI 端点优先、旧端点兜底
- **收齐 backup**：`durl` / `dash.video` / `dash.audio` 的 `baseUrl` + 全部 `backupUrl`，
  按上游规则把 `upos-*` 主站排到 `mcdn` / `edge.mountaintoys.cn` 镜像之前
- **AVC(H.264) 优先**：HEVC / AV1 留作候选，避免部分设备硬解不支持导致黑屏
- **403 降档自愈**：并发 `Range` 预检只留 200/206 的直链；播放中失败自动切下一条候选
- **视频画面**：优先 `fnval=0` 合并流由网页 `<video>` 出画面；`自适应（不拉伸）` /
  `铺满裁剪（刷视频）` 两档，横屏 16:9、竖屏 9:16 自动由 `object-fit` 处理；
  只有 dash 分离流时明确提示改用「下载视频」由 ffmpeg 本地封装，不假装能播
- **下载**：音频落 `~/Music/NovaBeat`，视频落 `~/Videos/NovaBeat`；dash 分离流用
  `ffmpeg -c copy` 本地封装（只搬运样本、不解码），没有 ffmpeg 时降级为「画面 + 音频」两个文件；
  下载有可视化进度与逐条候选重试

## 网易云官方 CLI（ncm-cli）

参考 [NetEase/skills](https://github.com/NetEase/skills) 的三层 CLI 思路：App 不再自造一套音乐协议，
而是把**本机已装好的 ncm-cli** 当作可被任意语言 spawn 的原子工具——子进程 + stdout 解析，
`--help` 渐进发现命令，不把命令表写死。命令形态取自
[官方 CLI 页](https://music.163.com/st/ncmcli) 与[开放平台文档](https://developer.music.163.com/st/developer/document?docId=2327e302009c437eb02af48f63d6e514)。

**在你自己的机器上先做这三步（App 不代劳）**：

```bash
npm install -g @music163/ncm-cli     # Node.js >= 18
ncm-cli configure                    # 开放平台入驻后配置 App ID / Private Key
ncm-cli login                        # 网易云 App 扫码授权
# 可选：给你自己的 AI Agent 装官方技能包（与 App 无关）
npx skills add https://github.com/NetEase/skills
```

然后在设置 →「网易云 CLI」点**检测状态**，或在搜索页勾选「网易云 CLI」chips。

App 实际调用：`search song --keyword … [--output json]`、`song lyric --songId …`、
`state` / `--version` / `--help`。输出按**优先 JSON、失败降级 human 文本**双路解析
（human 样例 `1. 江南 - 林俊杰 [专辑: 第二天堂] 4:27`），不写死字段，CLI 升级也不容易断。

「为你推荐 · CLI」借鉴 `netease-music-assistant` 的**偏好分析 + 多关键词并行 + 去重**思路：
从本机最近播放（只存 `~/.local/share/novabeat/history.jsonl`，最多 200 条）统计艺人频次，
生成 2–4 个关键词并行检索、去重近期听过的曲目，「换一批」轮换结果。**这是本地频次启发式，
不是模型判断**，不读取红心歌单、不上传任何数据。

### 三条硬边界

1. **不内置凭证**。appId / privateKey / API Key 由你在网易云音乐开放平台入驻后自行配置；
   App 不索取、不代申请、不回显、不写日志（日志脱敏规则覆盖 appId / privateKey / token 等）。
2. **不调用 `ncm-cli play`**。CLI 会自己拉起 mpv / 内置播放器，和网页 `<audio>` 抢输出。
   App 只取检索、歌词、状态与推荐词，播放复用已验证的网易云取流链路（按曲名+艺人反查数字 id）。
3. **不执行 `npx skills add`**。那条命令是给支持 skills 的 **AI Agent** 装能力包
   （`netease-music-cli` 执行层 / `netease-music-assistant` 决策层），不是 App 功能；
   App 不安装、不加载、不执行第三方 Agent 技能。

> 验证限制：本沙盒能读到 npm 元数据（`@music163/ncm-cli` 0.1.7，Node >= 18），但安装包
> tarball 被网络策略拦为 403，**没真装成 CLI、也没真调过开放平台 API**。适配层按官方公开
> 命令与输出样例编写，并做了 6 项纯逻辑自测；真实凭证、扫码、检索出声需在你自己的 Linux 上复验。

### 其他

- 歌词：LRC 导入与解析、逐行高亮；移植 `LyricSanitizer` 规则——只删「块内不含汉字与假名、
  含拉丁字母」的全角括号块（如 `【LAN TING XU …】`），`【副歌】`、假名标注、半角
  `[00:12.34]` 时间标签与 TTML 结构一律保留
- 播放：列表循环（默认）/ 不循环 / 单曲循环、0.5×–2× 倍速（显示精确值，不用 `%.2g`）、
  拖动进度、失败自动换线路
- 全局调试日志：`~/.local/share/novabeat/logs/NovaBeat-<版本>-<主机名>-<yyyyMMdd_HHmmss>.log`，
  4000 行 / 4MB 轮转，设置里可导出 `.log`；**不记录完整直链与 Cookie 明文**（自动脱敏）
- 流体云在 Linux 没有对应物，换成 **MPRIS D-Bus**：`mpris_bridge.py` 轮询 `/api/state`
  推送标准媒体元数据。需要 `python3-dbus` / `python3-gi`，不可用时静默跳过，不伪造服务

---

## 边界（如实说明）

1. **插件不执行检索**。真实 MusicFree 插件是打包后的 CommonJS（axios / cheerio / crypto-js），
   需要 QuickJS / JCEF / Nashorn + 宿主协议模拟。本版只做登记、下载与连通性测试，连接测试里
   「脚本运行时」和 `search("热门")` 两行会明确显示 ✕，不包装成已解决。要真正可搜请用
   「自定义音源」配声明式 JSON 接口。
2. **YouTube Music 未接音源**。大陆网络到 `music.youtube.com` 通常不可达；Cookie 只登记，
   Innertube / poToken / EJS 链路没有移植到桌面分支。
3. **不内置任何音源接口或媒体内容**。星光订阅由用户自行导入，首次导入前展示权属声明；
   不提供破解、绕过付费 / DRM / 地区限制的方案。会员与受限内容遵循原平台规则。
4. **CDN 403 归 B站 决定**。多档 + backup + 预检只是提高命中率，不保证每个稿件都有可播线路。
5. **ffmpeg / qrencode / MPRIS 依赖可选**。缺失时分别降级为双文件、链接文本、无桌面媒体控制。
6. **验证范围**：本包在 CI/沙盒里完成 `javac --release 11` 编译、jar 打包、服务启动与
   HTTP 接口实测（健康检查、配置读写、JSON 解析、LRC 清洗、weapi 自测、本地文件 Range 代理、
   静态资源、日志导出）。**没有真机 GUI 与真实在线出声验证**，B站/网易云接口在受限网络下
   可能超时或返回空，日志会明确记录。
7. 网页只用基础 M3 语义，**不宣称实现 Android 专属的 Material 3 Expressive 组件**；
   容器圆角、间距等为设计决策，非 M3 规范值。

---

## 目录

```
src/com/novabeat/desktop/
  Core.java      JSON / HTTP（逐跳重定向、gzip、凭据不跨域）/ 日志 / 配置 / Range 流代理
  Netease.java   weapi 加密、搜索、双通道取流、在线歌词
  Bili.java      WBI、指纹、扫码、分 P、收藏夹、四档 playurl、候选排序、AVC 优先、403 预检
  Sources.java   本地库、声明式自定义音源、插件订阅、Subsonic、LRC 清洗、音频/视频下载
  NcmCli.java    官方 ncm-cli 子进程调用、状态检测、JSON/human 双路解析、最近播放与本地启发式推荐
  Main.java      HttpServer 路由、聚合搜索、取流、静态资源、启动浏览器
  SelfTest.java  纯逻辑自测（java -jar ... --self-test）
web/             index.html / app.js / style.css（打进 jar）
build.sh         编译 + 打 jar（有 javac 用 javac，否则走 jdk.compiler 模块入口）
novabeat         启动器（顺带拉起 MPRIS 桥）
mpris_bridge.py  可选 MPRIS D-Bus 桥
novabeat.desktop 桌面入口
NOTICE.md        GPL-3.0 与 NeriPlayer 署名
```

配置：`~/.config/novabeat/config.json`（CLI 路径覆盖：`~/.config/novabeat/ncm-cli.path`）　缓存：`~/.local/share/novabeat/`
下载：`~/Music/NovaBeat`、`~/Videos/NovaBeat`　日志：`~/.local/share/novabeat/logs/`

## 许可

GPL-3.0-or-later。使用了 NeriPlayer 的登录/取流源码，署名与边界见 [NOTICE.md](NOTICE.md)。
EOF