#!/usr/bin/env bash
# Build the Google Play release bundle (.aab, signed with the Taa Dee upload key) for Play Console.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/devtools/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
grep -q '^play.storeFile=' keystore.properties || { echo "No play.* upload key in keystore.properties"; exit 1; }
VERSION=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
./gradlew bundlePlayRelease --console=plain -q
OUT="build/BedtimeModeReworked-play-$VERSION.aab"
mkdir -p build && cp app/build/outputs/bundle/playRelease/app-play-release.aab "$OUT"
echo "Upload to Play Console: $OUT"
