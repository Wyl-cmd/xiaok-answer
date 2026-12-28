#!/usr/bin/env bash
# 小K答题 构建脚本（无 gradle：aapt2 + javac + d8 + zipalign + apksigner）
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK:-/home/kali/android-sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-36/android.jar"
KS="${KEYSTORE:-/home/kali/work/jiugui-game/mod/keys/kxns-mod.keystore}"
KS_ALIAS="${KS_ALIAS:-kxns}"
KS_PASS="${KS_PASS:-kxnsmod2026}"

OUT_NAME="${OUT_NAME:-小K答题_v1.1.4.apk}"
B="$PROJ/build"
rm -rf "$B"
mkdir -p "$B/gen" "$B/classes" "$B/dex"

echo "[1/5] aapt2 compile"
"$BT/aapt2" compile --dir "$PROJ/res" -o "$B/res.zip"

echo "[2/5] aapt2 link"
"$BT/aapt2" link -o "$B/base.apk" \
  -I "$JAR" \
  --manifest "$PROJ/AndroidManifest.xml" \
  -R "$B/res.zip" \
  -A "$PROJ/assets" \
  --java "$B/gen" \
  --auto-add-overlay

echo "[3/5] javac"
find "$PROJ/java" "$B/gen" -name '*.java' > "$B/sources.txt"
if ! javac --release 11 -encoding UTF-8 -classpath "$JAR" -d "$B/classes" @"$B/sources.txt" > "$B/javac.log" 2>&1; then
  cat "$B/javac.log"; echo "JAVAC FAILED"; exit 1
fi

echo "[4/6] d8"
find "$B/classes" -name '*.class' > "$B/classes.txt"
"$BT/d8" --lib "$JAR" --min-api 26 --output "$B/dex" @"$B/classes.txt"

echo "[5/6] merge dex (OCR stack + kotlin stdlib from )"
mkdir -p "$B/dex_merge"
"$BT/d8" --lib "$JAR" --min-api 26 --output "$B/dex_merge" \
  "$B/dex/classes.dex" "$PROJ/thirdparty/classes0.dex" \
  "$PROJ/thirdparty/classes1.dex" "$PROJ/thirdparty/classes2.dex" \
  "$PROJ/thirdparty/classes4.dex" "$PROJ/thirdparty/kotlin-stdlib.jar" \
  "$PROJ/thirdparty/poi-3.17.jar" "$PROJ/thirdparty/commons-codec-1.11.jar" \
  "$PROJ/thirdparty/commons-collections4-4.1.jar"

# poi-scratchpad（.doc HWPF）单独 d8：一起合会触发 d8 NPE
mkdir -p "$B/dex_extra"
"$BT/d8" --lib "$JAR" --min-api 26 --output "$B/dex_extra" "$PROJ/thirdparty/poi-scratchpad-3.17.jar"
cp -f "$B/dex_extra/classes.dex" "$B/dex_merge/classes5.dex" 2>/dev/null || true

echo "[6/6] package + sign"
cp "$B/base.apk" "$B/unsigned.apk"
( cd "$B/dex_merge" && zip -q "$B/unsigned.apk" ./*.dex )
( cd "$PROJ" && zip -q -r "$B/unsigned.apk" lib )
"$BT/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-type PKCS12 \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" --ks-key-alias "$KS_ALIAS" \
  --out "$PROJ/$OUT_NAME" "$B/aligned.apk"
"$BT/apksigner" verify "$PROJ/$OUT_NAME"
ls -l "$PROJ/$OUT_NAME"
echo "OK -> $PROJ/$OUT_NAME"
