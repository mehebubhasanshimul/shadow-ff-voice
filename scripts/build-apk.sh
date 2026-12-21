#!/usr/bin/env bash
# Manual APK build (no Gradle daemon). CRITICAL: aapt2 link must receive
# --min-sdk-version/--target-sdk-version, otherwise <uses-sdk> is missing,
# targetSdk defaults <23 and Android 14 refuses install ("isn't compatible").
set -euo pipefail
cd "$(dirname "$0")/.."
TC="$HOME/workspace/.toolchain"
export JAVA_HOME="$TC/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$TC/sdk/build-tools/34.0.0:$TC/kotlinc/bin:$PATH"
AJAR="$TC/sdk/platforms/android-34/android.jar"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
# decode image assets if missing
mkdir -p app/src/main/res/drawable-nodpi
for n in bg_main.jpg banner.jpg logo.png; do
  [ -f "app/src/main/res/drawable-nodpi/$n" ] || base64 -d "assets-base64/$n.b64" > "app/src/main/res/drawable-nodpi/$n"
done
aapt2 compile --dir app/src/main/res -o "$WORK/res.zip"
# Inject package + uses-sdk into a temp manifest (Gradle does this from
# defaultConfig; aapt2 does not). Missing uses-sdk = Android 14 install block.
sed 's|<manifest xmlns:android="http://schemas.android.com/apk/res/android">|<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.cyberteamhelp.shadowffvoice">\n    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34" />|' \
  app/src/main/AndroidManifest.xml > "$WORK/AndroidManifest.xml"
grep -q uses-sdk "$WORK/AndroidManifest.xml" || { echo "uses-sdk injection failed"; exit 1; }
# Version comes from app/build.gradle so the two can never drift apart.
VCODE=$(grep -o "versionCode [0-9]*" app/build.gradle | head -1 | awk '{print $2}')
VNAME=$(grep -o "versionName '[^']*'" app/build.gradle | head -1 | cut -d"'" -f2)
[ -n "$VCODE" ] && [ -n "$VNAME" ] || { echo "version parse failed"; exit 1; }
aapt2 link -o "$WORK/unsigned.apk" -I "$AJAR" --manifest "$WORK/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VCODE" --version-name "$VNAME" \
  --java "$WORK/gen" "$WORK/res.zip"
mkdir -p "$WORK/classes"
kotlinc -classpath "$AJAR" -d "$WORK/classes" $(find app/src/main/java "$WORK/gen" -name '*.kt' -o -name '*.java')
d8 --lib "$AJAR" --output "$WORK" $(find "$WORK/classes" -name '*.class') "$TC/kotlinc/lib/kotlin-stdlib.jar"
cd "$WORK" && zip -q unsigned.apk classes.dex && cd - >/dev/null
zipalign -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out app-debug.apk "$WORK/aligned.apk"
apksigner verify --verbose app-debug.apk
aapt2 dump badging app-debug.apk | grep -E "^(package|sdkVersion|targetSdkVersion|native-code|launchable)"
echo "OK: $(stat -c%s app-debug.apk) bytes  sha256=$(sha256sum app-debug.apk | cut -d' ' -f1)"
