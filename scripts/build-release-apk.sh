#!/usr/bin/env bash
# Builds the signed release APK for ZeitPlaner and copies it to
# dist/ZeitPlaner-v1.4.1-release.apk.
#
# Signing:
#   - If keystore.properties exists in the project root, Gradle uses it.
#   - Otherwise this script creates a local keystore under keystore/ and a
#     gitignored keystore.properties on first run. Keep both files safe: they
#     are needed for every future update of the app.
#   - Environment variables ZEITPLANER_KEYSTORE_PASSWORD and ZEITPLANER_KEY_ALIAS
#     can override the generated values when a new keystore is created.
#
# Usage:
#   ./scripts/build-release-apk.sh [extra Gradle arguments, e.g. --no-daemon]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

# Locate the Android SDK (ANDROID_HOME, ANDROID_SDK_ROOT or local.properties).
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK_DIR" ] && [ -f local.properties ]; then
    SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties | head -n 1)"
fi
if [ -n "$SDK_DIR" ]; then
    export ANDROID_HOME="$SDK_DIR"
    export ANDROID_SDK_ROOT="$SDK_DIR"
fi

# Locate keytool via JAVA_HOME (falls back to PATH).
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool" ]; then
    KEYTOOL="$JAVA_HOME/bin/keytool"
else
    KEYTOOL="$(command -v keytool || true)"
fi
if [ -z "$KEYTOOL" ]; then
    echo "Fehler: keytool nicht gefunden. Bitte JAVA_HOME auf ein JDK 17 setzen." >&2
    exit 1
fi

KEYSTORE_DIR="$ROOT_DIR/keystore"
KEYSTORE_FILE="$KEYSTORE_DIR/zeitplaner-release.jks"
KEY_PROPS="$ROOT_DIR/keystore.properties"
KEY_ALIAS="${ZEITPLANER_KEY_ALIAS:-zeitplaner}"

if [ ! -f "$KEY_PROPS" ]; then
    if [ -f "$KEYSTORE_FILE" ]; then
        echo "Fehler: $KEYSTORE_FILE existiert, aber keystore.properties fehlt." >&2
        echo "Bitte keystore.properties mit storeFile, storePassword, keyAlias und keyPassword anlegen." >&2
        exit 1
    fi
    echo "Kein keystore.properties gefunden – erzeuge lokalen Release-Keystore ..."
    mkdir -p "$KEYSTORE_DIR"
    KEY_PASS="${ZEITPLANER_KEYSTORE_PASSWORD:-$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')}"
    "$KEYTOOL" -genkeypair -noprompt \
        -keystore "$KEYSTORE_FILE" \
        -alias "$KEY_ALIAS" \
        -keyalg RSA -keysize 4096 -validity 10000 \
        -storepass "$KEY_PASS" -keypass "$KEY_PASS" \
        -dname "CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE" >/dev/null
    umask 077
    cat > "$KEY_PROPS" <<EOF
storeFile=keystore/zeitplaner-release.jks
storePassword=$KEY_PASS
keyAlias=$KEY_ALIAS
keyPassword=$KEY_PASS
EOF
    chmod 600 "$KEY_PROPS"
    echo "Keystore erstellt: $KEYSTORE_FILE"
    echo "Signing-Daten gespeichert in: $KEY_PROPS (gitignored – bitte sicher aufbewahren!)"
fi

if [ -x ./gradlew ]; then
    GRADLE="./gradlew"
else
    GRADLE="gradle"
fi

echo "==> Unit-Tests und Release-Build ..."
"$GRADLE" testDebugUnitTest assembleRelease --console=plain "$@"

APK_SRC="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*-release*.apk' ! -name '*unsigned*' | sort | tail -n 1)"
if [ -z "$APK_SRC" ]; then
    APK_SRC="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' ! -name '*unsigned*' | sort | tail -n 1)"
fi
if [ -z "$APK_SRC" ]; then
    echo "Fehler: Keine Release-APK unter app/build/outputs/apk/release gefunden." >&2
    exit 1
fi

mkdir -p dist
OUT_APK="dist/ZeitPlaner-v1.4.1-release.apk"
cp -f "$APK_SRC" "$OUT_APK"

APKSIGNER="$(find "${SDK_DIR:-/nonexistent}/build-tools" -maxdepth 2 -type f -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -z "$APKSIGNER" ] || [ ! -x "$APKSIGNER" ]; then
    rm -f "$OUT_APK"
    echo "Fehler: apksigner nicht gefunden – die Signatur der Release-APK kann nicht geprüft werden." >&2
    exit 1
fi

echo "==> Signaturprüfung ..."
if ! CERT_OUTPUT="$("$APKSIGNER" verify --verbose --print-certs "$OUT_APK" 2>&1)"; then
    rm -f "$OUT_APK"
    echo "$CERT_OUTPUT" >&2
    echo "Fehler: Signaturprüfung fehlgeschlagen – die APK wurde nicht nach dist/ übernommen." >&2
    exit 1
fi
echo "$CERT_OUTPUT" | sed -n '1,12p'
if echo "$CERT_OUTPUT" | grep -q "CN=Android Debug"; then
    rm -f "$OUT_APK"
    echo "Fehler: Release-APK ist mit dem Debug-Schlüssel signiert und wurde nicht nach dist/ kopiert." >&2
    exit 1
fi
if ! echo "$CERT_OUTPUT" | grep -q "Signer #1 certificate DN: CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE"; then
    rm -f "$OUT_APK"
    echo "Fehler: Unerwartetes Signaturzertifikat – erwartet CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE." >&2
    exit 1
fi

echo "==> Berechtigungsprüfung ..."
AAPT="$(find "${SDK_DIR:-/nonexistent}/build-tools" -maxdepth 2 -type f \( -name aapt2 -o -name aapt \) 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -z "$AAPT" ] || [ ! -x "$AAPT" ]; then
    rm -f "$OUT_APK"
    echo "Fehler: aapt2/aapt nicht gefunden – die Berechtigungen der Release-APK können nicht geprüft werden." >&2
    exit 1
fi
if [ "$(basename "$AAPT")" = "aapt2" ]; then
    PERMISSIONS_OUTPUT="$("$AAPT" dump badging "$OUT_APK")"
else
    PERMISSIONS_OUTPUT="$("$AAPT" dump permissions "$OUT_APK")"
fi
if echo "$PERMISSIONS_OUTPUT" | grep -Eq "android\.permission\.(INTERNET|CAMERA)"; then
    rm -f "$OUT_APK"
    echo "Fehler: Release-APK enthält INTERNET- oder CAMERA-Berechtigung und wurde nicht nach dist/ übernommen." >&2
    exit 1
fi
echo "OK: kein INTERNET, kein CAMERA"

echo "==> Fertig: $OUT_APK"
ls -lh "$OUT_APK"
