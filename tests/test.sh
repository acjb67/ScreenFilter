#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
out=build/checks
src=app/src/main/java/com/dsh/screenfilter
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p "$out"
javac --release 17 -cp "$jar" -d "$out" "$src"/{Params,Presets,FramePacer,Cadence,FrameGeometry}.java tests/Regression.java
java -cp "$out:${JSON_JAR:?set JSON_JAR to org.json json-20240303.jar}:$jar" com.dsh.screenfilter.Regression
