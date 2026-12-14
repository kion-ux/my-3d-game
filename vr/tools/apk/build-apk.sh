#!/usr/bin/env bash
# Builds the Meta Quest sideload APK (MagiaFracta.apk) from the web build.
# The APK bundles the game, serves it on http://127.0.0.1:47615 and opens it in Meta Quest Browser (WebXR runs there).
# Needs: JDK 8+ (javac, keytool), python3 + Pillow, node, and the Ubuntu/Debian packages
#   aapt apksigner zipalign android-sdk-platform-23 dalvik-exchange
# Usage (from vr/): npm run build:apk          output: ../apk/MagiaFracta.apk (override with APK_OUT=...)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
VR="$(cd "$HERE/../.." && pwd)"
OUT="$HERE/build"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
DX="${DX:-dalvik-exchange}"
KS="$HERE/magiafracta-debug.keystore"   # sideload signing key (not a secret; keeps updates installable over older builds)
KSPASS="magiafracta"
APK_OUT="${APK_OUT:-$(cd "$VR/.." && pwd)/apk/MagiaFracta.apk}"

for t in javac keytool node python3 aapt zipalign apksigner "$DX"; do
  command -v "$t" >/dev/null || { echo "missing tool: $t (see the header of this script)" >&2; exit 1; }
done
[ -f "$ANDROID_JAR" ] || { echo "missing $ANDROID_JAR (apt install android-sdk-platform-23)" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/res/drawable" "$OUT/assets"

echo "== web build"
(cd "$VR" && npx vite build --outDir "$OUT/assets/www" --emptyOutDir --logLevel warn)
node "$HERE/prepare-www.mjs" "$OUT/assets/www" "$OUT/assets/www.idx" "$HERE/sw.template.js"

echo "== icon + manifest"
python3 "$HERE/make-icon.py" "$OUT/res/drawable/icon.png"
VC="$(git -C "$VR" rev-list --count HEAD 2>/dev/null || echo 1)"
# versionName = <major>.<minor> of vr/package.json + commit count (versionCode only grows, so updates install over older builds)
VMM="$(node -p "require('$VR/package.json').version.split('.').slice(0,2).join('.')")"
VN="$VMM.$VC"
sed -e "s/VERSION_CODE/$VC/" -e "s/VERSION_NAME/$VN/" "$HERE/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

echo "== compile"
javac --release 8 -nowarn -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR" -d "$OUT/classes" $(find "$HERE/java" -name '*.java')
(cd "$OUT" && "$DX" --dex --output=classes.dex classes)

echo "== package"
aapt package -f -M "$OUT/AndroidManifest.xml" -S "$OUT/res" -A "$OUT/assets" -I "$ANDROID_JAR" -F "$OUT/unsigned.apk"
(cd "$OUT" && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "== sign"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$KSPASS" -keypass "$KSPASS" -alias magiafracta \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=MAGIA FRACTA sideload" 2>/dev/null
fi
mkdir -p "$(dirname "$APK_OUT")"
apksigner sign --ks "$KS" --ks-pass "pass:$KSPASS" --key-pass "pass:$KSPASS" --ks-key-alias magiafracta \
  --min-sdk-version 23 --out "$APK_OUT" "$OUT/aligned.apk"
rm -f "$APK_OUT.idsig"
apksigner verify "$APK_OUT"
aapt dump badging "$APK_OUT" | grep -E "^(package|sdkVersion|targetSdkVersion|application-label|launchable-activity)" || true
ls -l "$APK_OUT"
echo "built $APK_OUT (version $VN)"
