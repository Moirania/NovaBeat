#!/usr/bin/env bash
# 临时脚本：CI 内直发 Release（沙盒出口拦 Azure blob，artifact 下载不可用）。
set -e
APK=$(ls -1 app/build/outputs/apk/release/*.apk | head -1)
TAG="vFix-26.5.20-Beta.20261203.4"
NAME="NovaBeat-Fix-26.5.20-Beta.20261203.4.apk"
REPO="${GITHUB_REPOSITORY}"
API="https://api.github.com/repos/$REPO"
echo "=== APK ==="
ls -l "$APK"
sha256sum "$APK"
unzip -l "$APK" | tail -3
echo "=== signing certificate ==="
keytool -printcert -jarfile "$APK" 2>/dev/null | grep -E 'Owner:|SHA256:' || true

python3 - <<'PYJ' > /tmp/rel.json
import json
body = """## Fix-26.5.20-Beta.20261203.4

`versionCode 21 → 22`，固定签名不变，可直接覆盖安装。

### 歌词：多格式、点行跳转、自定义字体
- 修 `.lrc.txt` 后缀：导出改用 `application/octet-stream` 不推断扩展名，写完校正显示名。
- 导入 / 导出 7 种格式：`.lrc / .ttml / .vtt / .qrc / .yrc / .krc / 纯文本`，统一落到同一套「行 + 音节」模型，逐字高亮、振假名、罗马音与翻译轨行为一致。QRC / KRC 只解析明文或已解密文本，不提供解密。
- 点击歌词行跳到该行起始时间，长按仍是复制 / 保存菜单；设置里可关。
- 导入 `.ttf / .otf` 自定义歌词字体，只作用于歌词正文与高亮行，存应用私有目录。

### 播放页快捷按钮栏
底部那一排可整行隐藏、逐项勾选、按勾选顺序排列，位置可选「控制区下方 / 上方 / 顶栏下方」。

### 首启一次性提示
「免费开源、请勿倒卖商用、更新与反馈交流群」弹窗，内置群二维码（扫码或复制群号 1128443365），关闭后写本机标志不再自动弹；与音源权属声明排队，不叠窗。设置 → 关于 里可再次查看。

### 验证边界
以仓库 CI `assembleRelease` / R8 为准，**无真机**：扫码识别、字体渲染、7 种格式导入导出与动作栏三档位置仍需实机确认。音源由用户自行导入，不内置媒体内容，不提供绕过付费 / DRM / 地区限制的方案。"""
print(json.dumps({
    "tag_name": TAG,
    "target_commitish": "main",
    "name": "NovaBeat Fix-26.5.20-Beta.20261203.4",
    "body": body,
    "draft": False,
    "prerelease": False,
    "make_latest": "true",
}, ensure_ascii=False))
PYJ

OLD=$(curl -s -H "Authorization: Bearer $GH_TOKEN" "$API/releases/tags/$TAG" | python3 -c "import sys,json;d=json.load(sys.stdin);print(d.get('id',''))")
if [ -n "$OLD" ]; then
  echo "removing old release $OLD"
  curl -s -X DELETE -H "Authorization: Bearer $GH_TOKEN" "$API/releases/$OLD" >/dev/null
  curl -s -X DELETE -H "Authorization: Bearer $GH_TOKEN" "$API/git/refs/tags/$TAG" >/dev/null || true
fi
R=$(curl -s -X POST -H "Authorization: Bearer $GH_TOKEN" -H 'Content-Type: application/json' --data-binary @/tmp/rel.json "$API/releases")
RID=$(echo "$R" | python3 -c "import sys,json;d=json.load(sys.stdin);print(d.get('id',''))")
if [ -z "$RID" ]; then echo "$R"; exit 1; fi
echo "release id=$RID"
curl -sS -X POST -H "Authorization: Bearer $GH_TOKEN" \
  -H 'Content-Type: application/vnd.android.package-archive' \
  --data-binary "@$APK" \
  "https://uploads.github.com/repos/$REPO/releases/$RID/assets?name=$NAME" | \
  python3 -c "import sys,json;d=json.load(sys.stdin);print('asset',d.get('id'),'name',d.get('name'),'size',d.get('size'),'digest',d.get('digest'),'state',d.get('state'),'err',d.get('message'))"
