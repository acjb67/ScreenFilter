#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
out=build/device
src=app/src/main/java/com/dsh/screenfilter
jar="$ANDROID_HOME/platforms/android-35/android.jar"
bt=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
mkdir -p "$out"
javac --release 17 -cp "$jar" -d "$out" "$src"/{Params,Shaders,Program,SelfTest,FramePacer,Cadence,FrameGeometry,GlRenderer}.java tests/DeviceTest.java tests/StreamTest.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$out/test.jar" $(find "$out" -name '*.class')
adb push "$out/test.jar" /data/local/tmp/screenfilter-test.jar
adb shell 'CLASSPATH=/data/local/tmp/screenfilter-test.jar app_process / com.dsh.screenfilter.DeviceTest'
adb shell 'CLASSPATH=/data/local/tmp/screenfilter-test.jar app_process / com.dsh.screenfilter.StreamTest'
