#!/usr/bin/env bash
set -ex
APK=$(ls -1 app/build/outputs/apk/release/*.apk | head -1)
OUT="$GITHUB_WORKSPACE/ci-out"
mkdir -p "$OUT"
NAME="NovaBeat-Fix-26.5.20-Beta.20261203.4.apk"
cp "$APK" "$OUT/$NAME"
{
  echo "=== build info ==="
  sha256sum "$APK"
  ls -l "$APK"
  unzip -l "$APK" | tail -3
  echo "=== signing certificate ==="
  keytool -printcert -jarfile "$APK" 2>/dev/null | grep -E 'Owner:|SHA256:' || true
} > "$OUT/build-info.txt" 2>&1
git config user.name "ci-bot"
git config user.email "ci-bot@users.noreply.github.com"
git checkout -q -B ci/artifact
git add -f ci-out/
git commit -q -m "ci: 回传 Beta.20261203.4 设置页排版版构建产物"
git push -f origin HEAD:refs/heads/ci/artifact
