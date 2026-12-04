#!/usr/bin/env bash
# 构建 NovaBeat Linux（纯 JDK 11，无 Gradle / Maven / 第三方依赖）
set -euo pipefail
cd "$(dirname "$0")"
VER="$(grep -oP 'VERSION = "\K[^"]+' src/com/novabeat/desktop/Core.java)"
OUT="build/classes"
JAR="dist/NovaBeat-Linux-${VER}.jar"
rm -rf "$OUT" && mkdir -p "$OUT" dist

SRCS=$(find src -name '*.java')
if command -v javac >/dev/null 2>&1; then
  javac -encoding UTF-8 --release 11 -d "$OUT" $SRCS
elif java --list-modules 2>/dev/null | grep -q '^jdk.compiler@'; then
  # 只有 JRE 但带 compiler 模块时，走模块入口
  java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 --release 11 -d "$OUT" $SRCS
else
  echo "需要 JDK 11+（javac 或 jdk.compiler 模块）" >&2; exit 1
fi

cp -r web "$OUT/web"
python3 - "$OUT" "$JAR" <<'PY'
import sys, zipfile, os
root, out = sys.argv[1], sys.argv[2]
if os.path.exists(out): os.remove(out)
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    zi = zipfile.ZipInfo('META-INF/MANIFEST.MF'); zi.compress_type = zipfile.ZIP_DEFLATED
    z.writestr(zi, 'Manifest-Version: 1.0\nMain-Class: com.novabeat.desktop.Main\n\n')
    for base, _, files in os.walk(root):
        for f in files:
            p = os.path.join(base, f)
            arc = os.path.relpath(p, root).replace(os.sep, '/')
            zi = zipfile.ZipInfo(arc); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, open(p, 'rb').read())
print('jar:', out, os.path.getsize(out), 'bytes')
PY
echo "构建完成：$JAR"
