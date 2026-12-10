#!/usr/bin/env bash
# Everything the GitHub build does, kept here so it can be changed without
# touching .github/workflows (which only the repo owner can edit).
set -euo pipefail

echo "== Word list"
sudo apt-get update -qq
sudo apt-get install -y -qq hunspell-en-us
python3 tools/make_words.py app/src/main/assets/words.txt

echo "== Signing key (same every build so updates install over the old app)"
mkdir -p ~/.android
base64 -d tools/debug.keystore.b64 > ~/.android/debug.keystore || true
keytool -list -keystore ~/.android/debug.keystore -storepass android > /dev/null 2>&1 \
  || rm -f ~/.android/debug.keystore

echo "== Android SDK"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
echo "ANDROID_HOME=$ANDROID_HOME"
SDKMANAGER="$(ls "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager 2>/dev/null | head -1 || true)"
if [ -n "$SDKMANAGER" ]; then
  yes | "$SDKMANAGER" --licenses > /dev/null 2>&1 || true
fi

echo "== Build"
gradle :app:assembleDebug --stacktrace
ls -la app/build/outputs/apk/debug/
