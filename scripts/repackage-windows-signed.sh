#!/usr/bin/env bash
# Replaces ZeitPlaner.exe in an already built Windows staging folder with a signed EXE
# (for example from SignPath Foundation), checks the PE header and embedded JAR, and
# rebuilds dist/ZeitPlaner-v<version>-windows-x64.zip plus its .sha256 file.
#
# Usage:
#   ./scripts/repackage-windows-signed.sh <signed-ZeitPlaner.exe> [version]
# Run ./scripts/build-windows.sh first; local unsigned builds skip this script.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

SIGNED_EXE="${1:-}"
VERSION="${2:-1.7.0}"

fail() {
    echo "Fehler: $*" >&2
    exit 1
}

[ -n "$SIGNED_EXE" ] && [ -f "$SIGNED_EXE" ] || fail "Aufruf: ./scripts/repackage-windows-signed.sh <signed-ZeitPlaner.exe> [version]"
command -v zip >/dev/null 2>&1 || fail "zip fehlt."
command -v unzip >/dev/null 2>&1 || fail "unzip fehlt."
command -v python3 >/dev/null 2>&1 || fail "python3 fehlt."

PACKAGE_NAME="ZeitPlaner-v${VERSION}-windows-x64"
BUILD_DIR="$ROOT_DIR/desktop/build/windows"
STAGE_DIR="$BUILD_DIR/$PACKAGE_NAME"
[ -d "$STAGE_DIR" ] || fail "Staging-Ordner fehlt: $STAGE_DIR. Bitte zuerst ./scripts/build-windows.sh ausführen."

echo "==> Signierte EXE übernehmen ..."
cp -f "$SIGNED_EXE" "$STAGE_DIR/ZeitPlaner.exe"

echo "==> PE-Header und eingebettetes JAR prüfen ..."
python3 - "$STAGE_DIR/ZeitPlaner.exe" <<'PY'
import struct, sys, zipfile
path = sys.argv[1]
with open(path, 'rb') as f:
    dos = f.read(64)
    if dos[:2] != b'MZ':
        sys.exit('Keine gültige PE-Datei (MZ fehlt).')
    pe_offset = struct.unpack_from('<I', dos, 0x3c)[0]
    f.seek(pe_offset)
    if f.read(4) != b'PE\0\0':
        sys.exit('Keine gültige PE-Datei (PE-Signatur fehlt).')
    machine = struct.unpack('<H', f.read(2))[0]
    if machine not in (0x14c, 0x8664):
        sys.exit(f'Unerwartete PE-Architektur: 0x{machine:04x}')
print(f'    ZeitPlaner.exe: gültige Windows-PE-Datei (Machine 0x{machine:04x})')
try:
    with zipfile.ZipFile(path) as z:
        names = set(z.namelist())
        ok = (
            'de/zeitplaner/desktop/MainKt.class' in names
            and 'META-INF/MANIFEST.MF' in names
            and any(n.startswith('com/formdev/flatlaf/') for n in names)
            and any(n.startswith('kotlinx/serialization/') for n in names)
        )
except Exception:
    ok = False
if not ok:
    sys.exit('Eingebettetes JAR fehlt oder ist unvollständig.')
print('    Eingebettetes JAR: OK (MainKt, FlatLaf und kotlinx.serialization gefunden)')
PY

if command -v osslsigncode >/dev/null 2>&1; then
    echo "==> Authenticode-Signatur prüfen ..."
    osslsigncode verify -in "$STAGE_DIR/ZeitPlaner.exe"
else
    echo "Hinweis: osslsigncode nicht gefunden – Authenticode-Signatur wurde hier nicht geprüft."
fi

mkdir -p "$ROOT_DIR/dist"
OUT_ZIP="$ROOT_DIR/dist/${PACKAGE_NAME}.zip"
TMP_ZIP="$OUT_ZIP.tmp.zip"
rm -f "$TMP_ZIP" "$OUT_ZIP"
(cd "$BUILD_DIR" && zip -r -9 -q "$TMP_ZIP" "$PACKAGE_NAME")
mv "$TMP_ZIP" "$OUT_ZIP"
[ -s "$OUT_ZIP" ] || fail "ZIP wurde nicht erstellt."
unzip -t "$OUT_ZIP" >/dev/null || fail "ZIP-Integritätsprüfung fehlgeschlagen."

SHA="$(sha256sum "$OUT_ZIP" | cut -d' ' -f1)"
printf '%s  %s\n' "$SHA" "$(basename "$OUT_ZIP")" > "$OUT_ZIP.sha256"

echo "==> Fertig"
echo "    Paket:  $OUT_ZIP"
echo "    Größe:  $(stat -c %s "$OUT_ZIP") Bytes"
echo "    SHA256: $SHA"
