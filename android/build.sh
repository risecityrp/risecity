#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -z "${ANDROID_HOME:-}" && -f ../.toolchain/activate.sh ]]; then source ../.toolchain/activate.sh; fi
: "${ANDROID_HOME:?Configure ANDROID_HOME to Android SDK}"
: "${JAVA_HOME:?Configure JAVA_HOME to JDK 21}"
BT="$ANDROID_HOME/build-tools/35.0.0"
JAR="$ANDROID_HOME/platforms/android-35/android.jar"
OUT="$PWD/build"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen" "$OUT/artifacts" app/src/main/assets
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/resources.zip"
"$BT/aapt2" link -I "$JAR" --manifest app/src/main/AndroidManifest.xml --java "$OUT/gen" -A app/src/main/assets -o "$OUT/base.apk" "$OUT/resources.zip"
rm -rf "$OUT/classes" "$OUT/dex";mkdir -p "$OUT/classes" "$OUT/dex"
find app/src/main/java "$OUT/gen" -name '*.java' -print > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" --release 8 -Xlint:-options -classpath "$JAR" -d "$OUT/classes" @"$OUT/sources.txt"
find "$OUT/classes" -name '*.class' -print > "$OUT/classes.txt"
"$BT/d8" --release --min-api 24 --lib "$JAR" --output "$OUT/dex" @"$OUT/classes.txt"
python3 - "$OUT" <<'PY'
import sys, pathlib, zipfile
out=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(out/'base.apk','a') as z:
 for d in sorted((out/'dex').glob('*.dex')): z.write(d,d.name,compress_type=zipfile.ZIP_DEFLATED)
PY
"$BT/zipalign" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"
KEY="${RISE_KEYSTORE:-$OUT/rise-test.keystore}"
if [[ ! -f "$KEY" && -z "${RISE_KEYSTORE:-}" ]]; then
 "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEY" -storepass android -keypass android -alias rise-test -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Rise City Development"
fi
if [[ -n "${RISE_KEYSTORE:-}" ]]; then
 : "${RISE_KEY_ALIAS:?Set RISE_KEY_ALIAS}"; : "${RISE_KEY_PASS:?Set RISE_KEY_PASS}"; : "${RISE_STORE_PASS:?Set RISE_STORE_PASS}"
 "$BT/apksigner" sign --ks "$KEY" --ks-key-alias "$RISE_KEY_ALIAS" --ks-pass env:RISE_STORE_PASS --key-pass env:RISE_KEY_PASS --out "$OUT/artifacts/Rise_City_v1.0.0.apk" "$OUT/aligned.apk"
else
 "$BT/apksigner" sign --ks "$KEY" --ks-key-alias rise-test --ks-pass pass:android --key-pass pass:android --out "$OUT/artifacts/Rise_City_v1.0.0.apk" "$OUT/aligned.apk"
fi
"$BT/apksigner" verify --verbose "$OUT/artifacts/Rise_City_v1.0.0.apk"
"$BT/zipalign" -c -v 4 "$OUT/artifacts/Rise_City_v1.0.0.apk" | tail -1
"$BT/aapt2" dump badging "$OUT/artifacts/Rise_City_v1.0.0.apk" | head -18
