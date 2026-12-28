#!/bin/bash
set -e
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk
ANDROID_JAR=$SDK/platforms/android-23/android.jar
D8_JAR=/tmp/r8.jar
rm -rf build/classes build/gen build/dex build/compiled.zip build/base.apk build/app-unsigned.apk build/app-aligned.apk build/final
mkdir -p build/classes build/gen build/dex
aapt2 compile --dir res -o build/compiled.zip
aapt2 link -o build/base.apk --manifest AndroidManifest.xml -I "$ANDROID_JAR" -A assets --java build/gen -R build/compiled.zip --auto-add-overlay
javac -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR" -d build/classes $(find src build/gen -name '*.java')
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 21 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/app-unsigned.apk
(cd build/dex && zip -q -j ../app-unsigned.apk classes.dex)
zipalign -f 4 build/app-unsigned.apk build/app-aligned.apk
mkdir -p build/final
KS="${KS:-/root/workspace/dypxc.jks}"
KS_ALIAS="${KS_ALIAS:-dypxc}"
KS_PASS="${KS_PASS:-android}"
apksigner sign --ks "$KS" --ks-key-alias "$KS_ALIAS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" --out build/final/TomatoLite.apk build/app-aligned.apk
apksigner verify --print-certs build/final/TomatoLite.apk
ls -la build/final/TomatoLite.apk
