#!/usr/bin/env bash
# Prepares the upstream Telegram source tree for a HasFattohX build.
# Usage: scripts/prepare.sh <path-to-upstream-source>
# Env:   TELEGRAM_API_ID, TELEGRAM_API_HASH (required)
#        HFX_ABIS (optional, default "arm64-v8a")
set -euo pipefail

SRC="${1:?usage: prepare.sh <upstream-source-dir>}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$(cd "$SRC" && pwd)"

APP_NAME="HasFattohX"
APP_PACKAGE="uz.hasfattohx.app"
ABIS="${HFX_ABIS:-arm64-v8a}"

: "${TELEGRAM_API_ID:?TELEGRAM_API_ID secret is not set}"
: "${TELEGRAM_API_HASH:?TELEGRAM_API_HASH secret is not set}"
if ! [[ "$TELEGRAM_API_ID" =~ ^[0-9]+$ ]]; then
  echo "TELEGRAM_API_ID must be a number" >&2; exit 1
fi
if ! [[ "$TELEGRAM_API_HASH" =~ ^[0-9a-f]{32}$ ]]; then
  echo "TELEGRAM_API_HASH must be 32 hex characters" >&2; exit 1
fi

echo "==> Applying patches"
shopt -s nullglob
for p in "$ROOT"/patches/*.patch; do
  echo "   - $(basename "$p")"
  git -C "$SRC" apply --whitespace=nowarn "$p"
done

echo "==> Copying overlay files"
cp -a "$ROOT/overlay/." "$SRC/"
rm -f "$SRC/.gitkeep"

echo "==> API keys"
BV="$SRC/TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java"
sed -i -E "s/public static int APP_ID = [0-9]+;/public static int APP_ID = ${TELEGRAM_API_ID};/" "$BV"
sed -i -E "s/public static String APP_HASH = \"[0-9a-f]+\";/public static String APP_HASH = \"${TELEGRAM_API_HASH}\";/" "$BV"
grep -q "APP_ID = ${TELEGRAM_API_ID};" "$BV" || { echo "APP_ID replace failed" >&2; exit 1; }

echo "==> Package name and app name"
sed -i -E "s/^APP_PACKAGE=.*/APP_PACKAGE=${APP_PACKAGE}/" "$SRC/gradle.properties"
for f in "$SRC"/TMessagesProj*/google-services.json; do
  sed -i "s/\"package_name\": \"org\.telegram\.messenger/\"package_name\": \"${APP_PACKAGE}/g" "$f"
done
sed -i -E "s#<string name=\"AppName\">[^<]*</string>#<string name=\"AppName\">${APP_NAME}</string>#" \
  "$SRC/TMessagesProj/src/main/res/values/strings.xml"

echo "==> ABIs: ${ABIS}"
ABI_LIST=$(echo "$ABIS" | sed -E 's/[^ ]+/"&"/g; s/ /, /g')
sed -i -E "s/abiFilters \"armeabi-v7a\", \"arm64-v8a\", \"x86\", \"x86_64\"/abiFilters ${ABI_LIST}/" \
  "$SRC/TMessagesProj_App/build.gradle"

if [[ "${HFX_CCACHE:-0}" == "1" ]]; then
  echo "==> ccache launcher for native code"
  for g in "$SRC/TMessagesProj/build.gradle" "$SRC/TMessagesProj_App/build.gradle"; do
    sed -i "s/'-DANDROID_PLATFORM=android-23'/'-DANDROID_PLATFORM=android-23', '-DCMAKE_C_COMPILER_LAUNCHER=ccache', '-DCMAKE_CXX_COMPILER_LAUNCHER=ccache'/" "$g"
  done
  grep -q "CMAKE_CXX_COMPILER_LAUNCHER=ccache" "$SRC/TMessagesProj/build.gradle" || { echo "ccache inject failed" >&2; exit 1; }
fi

echo "==> Gradle memory for CI"
sed -i -E "s/^org.gradle.jvmargs=.*/org.gradle.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8/" "$SRC/gradle.properties"

echo "==> Done"
