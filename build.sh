#!/data/data/com.termux/files/usr/bin/bash
set -e

ANDROID_JAR="${HOME}/.android/android.jar"
FRAMEWORK_RES="${HOME}/.android/framework-res.apk"

KEYSTORE="${HOME}/.android/debug.keystore"
KEYSTORE_ALIAS="androiddebugkey"
KEYSTORE_PASS="android"
KEY_PASS="android"

APK_OUT="ContactFix.apk"
BUILD_DIR="build"

# ── Sanity checks ──────────────────────────────────────────────────────────
fail() { echo "✗ $1"; [ -n "$2" ] && echo "  $2"; exit 1; }

command -v aapt2     >/dev/null || fail "aapt2 not found"     "pkg install aapt2"
command -v ecj       >/dev/null || fail "ecj not found"       "pkg install ecj"
command -v d8        >/dev/null || fail "d8 not found"        "pkg install d8"
command -v apksigner >/dev/null || fail "apksigner not found" "pkg install apksigner"
[ -f "$ANDROID_JAR"   ] || fail "android.jar not found at: $ANDROID_JAR"
[ -f "$FRAMEWORK_RES" ] || fail \
    "framework-res.apk not found at: $FRAMEWORK_RES" \
    "cp /system/framework/framework-res.apk ~/.android/"
[ -f "$KEYSTORE"      ] || fail "Keystore not found at: $KEYSTORE"

echo "════════════════════════════════════"
echo "  Building ContactFix"
echo "════════════════════════════════════"

# ── 0. Clean ───────────────────────────────────────────────────────────────
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

# ── 1. Compile resources with aapt2 ───────────────────────────────────────
echo "[1/5] Compiling resources..."
aapt2 compile --dir res/ -o "$BUILD_DIR/resources.zip"

# ── 2. Link resources (use framework-res.apk, not android.jar) ────────────
echo "[2/5] Linking resources..."
aapt2 link \
    -o "$BUILD_DIR/app_res.apk" \
    --manifest AndroidManifest.xml \
    -I "$FRAMEWORK_RES" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 21 \
    --target-sdk-version 35 \
    --version-code 1 \
    --version-name "1.0" \
    "$BUILD_DIR/resources.zip"

# ── 3. Compile Java with ecj (android.jar as classpath) ───────────────────
echo "[3/5] Compiling Java..."
find src/ "$BUILD_DIR/gen/" -name "*.java" > "$BUILD_DIR/sources.txt"
ecj \
    -cp "$ANDROID_JAR" \
    -d "$BUILD_DIR/classes" \
    @"$BUILD_DIR/sources.txt"

# ── 4. Dex with d8 ────────────────────────────────────────────────────────
echo "[4/5] Dexing..."
CLASS_FILES=$(find "$BUILD_DIR/classes" -name "*.class" | tr '\n' ' ')
d8 \
    --output "$BUILD_DIR/dex" \
    --lib "$ANDROID_JAR" \
    --min-api 21 \
    $CLASS_FILES

# ── 5. Pack + sign ────────────────────────────────────────────────────────
echo "[5/5] Packaging and signing..."
cp "$BUILD_DIR/app_res.apk" "$BUILD_DIR/app_unsigned.apk"
(cd "$BUILD_DIR/dex" && zip -j "../app_unsigned.apk" classes.dex)

apksigner sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEYSTORE_ALIAS" \
    --ks-pass "pass:$KEYSTORE_PASS" \
    --key-pass "pass:$KEY_PASS" \
    --out "$APK_OUT" \
    "$BUILD_DIR/app_unsigned.apk"

rm -f "${APK_OUT}.idsig"

echo ""
echo "════════════════════════════════════"
echo "  ✓  ${APK_OUT}"
echo "════════════════════════════════════"
echo "Install via ADB:   adb install -r ${APK_OUT}"
echo "Install locally:   cp ${APK_OUT} /sdcard/"
