#!/usr/bin/env bash
# Rebuild helper: toolchain lives in ~/android-tools on this machine.
set -e
export JAVA_HOME=$HOME/android-tools/jdk17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=$HOME/android-tools/sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
echo "sdk.dir=$ANDROID_HOME" > local.properties
GRADLE=$HOME/android-tools/gradle-8.7/bin/gradle
"$GRADLE" --console=plain assembleDebug
"$GRADLE" --console=plain testDebugUnitTest
cp app/build/outputs/apk/debug/app-debug.apk /downloads/WallFlow-1.0.0-debug.apk
cp app/build/screenshots/*.png /downloads/ 2>/dev/null || true
