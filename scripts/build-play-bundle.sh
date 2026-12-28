#!/usr/bin/env bash
# Builds the signed release Android App Bundle (AAB) for Google Play and copies it to
# dist/ZeitPlaner-v1.7.0-release.aab.
#
# Requirements:
#   - JDK 17 (JAVA_HOME or PATH) with jar/keytool
#   - Android SDK (ANDROID_HOME, ANDROID_SDK_ROOT or local.properties)
#   - keystore.properties + upload keystore (same release key as the APK; keep it safe).
#     The first upload to Google Play must be done manually in Play Console, see
#     docs/play/PUBLISHING.md.
#
# Usage:
#   ./scripts/build-play-bundle.sh [extra Gradle arguments, e.g. --no-daemon]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

fail() {
    echo "Fehler: $*" >&2
    exit 1
}

VERSION="1.7.0"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK_DIR" ] && [ -f local.properties ]; then
    SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties | head -n 1)"
fi
if [ -n "$SDK_DIR" ]; then
    export ANDROID_HOME="$SDK_DIR"
    export ANDROID_SDK_ROOT="$SDK_DIR"
fi

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/jarsigner" ]; then
    JARSIGNER="$JAVA_HOME/bin/jarsigner"
    KEYTOOL="$JAVA_HOME/bin/keytool"
else
    JARSIGNER="$(command -v jarsigner || true)"
    KEYTOOL="$(command -v keytool || true)"
fi
[ -n "$JARSIGNER" ] || fail "jarsigner nicht gefunden. Bitte JAVA_HOME auf ein JDK 17 setzen."
[ -n "$KEYTOOL" ] || fail "keytool nicht gefunden. Bitte JAVA_HOME auf ein JDK 17 setzen."

if [ ! -f keystore.properties ]; then
    fail "keystore.properties fehlt. Für Google Play wird der bestehende Upload-Key benötigt (keystore/zeitplaner-release.jks); siehe docs/play/PUBLISHING.md."
fi

if [ -x ./gradlew ]; then
    GRADLE="./gradlew"
else
    GRADLE="gradle"
fi

echo "==> Android-Unit-Tests und Release-App-Bundle ..."
"$GRADLE" testDebugUnitTest bundleRelease --console=plain "$@"

AAB_SRC="app/build/outputs/bundle/release/ZeitPlaner-v${VERSION}-release.aab"
[ -f "$AAB_SRC" ] || fail "Kein Release-AAB unter $AAB_SRC gefunden."

mkdir -p dist
OUT_AAB="dist/ZeitPlaner-v${VERSION}-release.aab"
cp -f "$AAB_SRC" "$OUT_AAB"

echo "==> Signaturprüfung des AAB ..."
# Hinweis: -strict scheitert bei AABs an einer bekannten jarsigner-Inkonsistenz zwischen
# JarFile und JarInputStream (BUNDLE-METADATA-Einträge), obwohl das Bundle gültig signiert ist.
# Deshalb prüfen wir die Positiv-Meldung von jarsigner und das Zertifikat per keytool.
if ! JARSIGNER_OUTPUT="$("$JARSIGNER" -verify "$OUT_AAB" 2>&1)"; then
    rm -f "$OUT_AAB"
    echo "$JARSIGNER_OUTPUT" >&2
    fail "Das AAB ist nicht korrekt signiert und wurde nicht nach dist/ übernommen."
fi
if ! grep -q "jar verified\." <<< "$JARSIGNER_OUTPUT"; then
    rm -f "$OUT_AAB"
    echo "$JARSIGNER_OUTPUT" >&2
    fail "Das AAB ist nicht vollständig signiert und wurde nicht nach dist/ übernommen."
fi

if ! CERT_OUTPUT="$("$KEYTOOL" -printcert -jarfile "$OUT_AAB" 2>&1)"; then
    rm -f "$OUT_AAB"
    echo "$CERT_OUTPUT" >&2
    fail "Das Signaturzertifikat des AAB konnte nicht gelesen werden."
fi
echo "$CERT_OUTPUT" | sed -n '1,8p'
if grep -q "CN=Android Debug" <<< "$CERT_OUTPUT"; then
    rm -f "$OUT_AAB"
    fail "Das AAB ist mit dem Debug-Schlüssel signiert und wurde nicht nach dist/ kopiert."
fi
if ! grep -q "CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE" <<< "$CERT_OUTPUT"; then
    rm -f "$OUT_AAB"
    fail "Unerwartetes Signaturzertifikat – erwartet CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE."
fi

echo "==> Berechtigungsprüfung im zusammengeführten Manifest ..."
MERGED_MANIFEST="$(find app/build/intermediates/merged_manifests/release -type f -name AndroidManifest.xml 2>/dev/null | head -n 1 || true)"
[ -n "$MERGED_MANIFEST" ] || fail "Zusammengeführtes Release-Manifest nicht gefunden."
if grep -Eq 'android\.permission\.(INTERNET|CAMERA)' "$MERGED_MANIFEST"; then
    rm -f "$OUT_AAB"
    fail "Release-AAB enthält INTERNET- oder CAMERA-Berechtigung und wurde nicht nach dist/ übernommen."
fi
echo "OK: kein INTERNET, kein CAMERA"
if ! grep -q 'android:targetSdkVersion="36"' "$MERGED_MANIFEST"; then
    rm -f "$OUT_AAB"
    fail "Release-AAB hat nicht targetSdkVersion 36 und wurde nicht nach dist/ übernommen."
fi
if ! grep -q 'android:versionCode="9"' "$MERGED_MANIFEST"; then
    rm -f "$OUT_AAB"
    fail "Release-AAB hat nicht versionCode 9 und wurde nicht nach dist/ übernommen."
fi
echo "OK: targetSdk 36, versionCode 9"

echo "==> Fertig: $OUT_AAB"
ls -lh "$OUT_AAB"
sha256sum "$OUT_AAB"
