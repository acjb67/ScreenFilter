#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:?set ANDROID_HOME to your SDK root}
bt=${BUILD_TOOLS:-$sdk/build-tools/35.0.0}
jar="$sdk/platforms/android-35/android.jar"
out=build/manual
mkdir -p "$out"
work=$(mktemp -d "$out/run.XXXXXX")
src=app/src/main
"$bt/aapt2" compile --dir "$src/res" -o "$work/res.zip"
sed 's/<manifest /<manifest package="com.dsh.screenfilter.studio" /' "$src/AndroidManifest.xml" > "$work/AndroidManifest.xml"
"$bt/aapt2" link -o "$work/base.apk" -I "$jar" --manifest "$work/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 --version-code 9 --version-name 1.0 -A "$src/assets" "$work/res.zip"
mkdir "$work/classes"
javac --release 17 -encoding UTF-8 -cp "$jar" -d "$work/classes" $(find "$src/java" -name '*.java')
java -Xmx1g -cp "$bt/lib/d8.jar" com.android.tools.r8.R8 \
    --release --min-api 26 --lib "$jar" --output "$work" \
    --pg-conf app/rules.pro --pg-map-output "$out/mapping.txt" \
    $(find "$work/classes" -name '*.class')
(cd "$work"; zip -9q base.apk classes.dex)
"$bt/zipalign" -f 4 "$work/base.apk" "$work/aligned.apk"
ks="$out/local.p12"
if [[ ! -f "$ks" ]]; then
    keytool -genkeypair -alias test -keyalg RSA -keysize 3072 -validity 7300 -storepass android -keystore "$ks" -dname "CN=ScreenFilter Studio Test"
fi
"$bt/apksigner" sign --ks "$ks" --ks-pass pass:android --out "$out/ScreenFilter.apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$out/ScreenFilter.apk"
"$bt/zipalign" -c 4 "$out/ScreenFilter.apk"
