#!/usr/bin/env bash
# Builds the portable Windows x64 package of ZeitPlaner:
#   - runs the shared domain tests and the desktop store tests
#   - builds the fat jar (desktop/build/libs/ZeitPlaner-1.7.0.jar)
#   - bundles the Temurin 17 Windows x64 JRE and wraps the jar with Launch4j
#     into ZeitPlaner.exe (with icon and version info)
#   - writes dist/ZeitPlaner-v1.7.0-windows-x64.zip
#
# Requirements: bash, JDK 17 (JAVA_HOME or java on PATH), curl, unzip, zip, tar, python3.
# Downloads (cached under desktop/build/windows-cache):
#   - Launch4j 3.50 (BSD-3-Clause), https://launch4j.sourceforge.net/
#   - Eclipse Temurin 17.0.21.1+2 JRE for Windows x64 (GPLv2 + Classpath Exception), https://adoptium.net/
#
# The existing Android APKs in dist/ are not touched. Local builds are not code-signed;
# the SignPath signing workflow (see README / docs/SIGNING.md) signs the release EXE.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

VERSION="1.7.0"
PACKAGE_NAME="ZeitPlaner-v${VERSION}-windows-x64"
BUILD_DIR="$ROOT_DIR/desktop/build/windows"
CACHE_DIR="$ROOT_DIR/desktop/build/windows-cache"
STAGE_DIR="$BUILD_DIR/$PACKAGE_NAME"
DIST_DIR="$ROOT_DIR/dist"
OUT_ZIP="$DIST_DIR/${PACKAGE_NAME}.zip"

L4J_TGZ="$CACHE_DIR/launch4j-3.50-linux-x64.tgz"
L4J_DIR="$CACHE_DIR/launch4j"
JRE_ZIP="$CACHE_DIR/temurin-jre17-windows-x64.zip"
JRE_URL="https://api.adoptium.net/v3/binary/version/jdk-17.0.21.1%2B2/windows/x64/jre/hotspot/normal/eclipse"
L4J_URL="https://sourceforge.net/projects/launch4j/files/launch4j-3/3.50/launch4j-3.50-linux-x64.tgz/download"
L4J_SHA256="a6ad95c2fb6300410543288308b4eeae72ecd1df033928dfc524ba539bbc4d36"
JRE_SHA256="739d8f2fd286dc2736d55cc8c9260980baefd275ad48cda242335bb0f08e0795"

fail() {
    echo "Fehler: $*" >&2
    exit 1
}

# Locate Java 17 (JAVA_HOME preferred).
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA="$JAVA_HOME/bin/java"
else
    JAVA="$(command -v java || true)"
fi
[ -n "$JAVA" ] || fail "Java 17 nicht gefunden. Bitte JAVA_HOME setzen."
for tool in curl unzip zip tar python3 sha256sum; do
    command -v "$tool" >/dev/null 2>&1 || fail "Benötigtes Werkzeug fehlt: $tool"
done

if [ -x ./gradlew ]; then
    GRADLE="./gradlew"
else
    GRADLE="gradle"
fi

echo "==> Tests und Fat-JAR bauen ..."
"$GRADLE" :desktop:test :desktop:fatJar --console=plain "$@"

FAT_JAR="$ROOT_DIR/desktop/build/libs/ZeitPlaner-${VERSION}.jar"
[ -f "$FAT_JAR" ] || fail "Fat-JAR nicht gefunden: $FAT_JAR"

echo "==> Selbsttest des JAR (headless) ..."
"$JAVA" -jar "$FAT_JAR" --selfcheck | tail -n 1

mkdir -p "$CACHE_DIR" "$BUILD_DIR" "$DIST_DIR"

download() {
    local url="$1" dest="$2" label="$3" expected="$4"
    if [ -s "$dest" ]; then
        local cached
        cached="$(sha256sum "$dest" | cut -d' ' -f1)"
        [ "$cached" = "$expected" ] || fail "$label im Cache hat eine unerwartete SHA-256-Prüfsumme ($cached)."
        return
    fi
    echo "==> Lade $label ..."
    curl -fL --retry 3 --connect-timeout 20 -o "$dest.part" "$url" || fail "$label konnte nicht geladen werden."
    local actual
    actual="$(sha256sum "$dest.part" | cut -d' ' -f1)"
    if [ "$actual" != "$expected" ]; then
        rm -f "$dest.part"
        fail "$label hat eine unerwartete SHA-256-Prüfsumme ($actual)."
    fi
    mv "$dest.part" "$dest"
}

download "$L4J_URL" "$L4J_TGZ" "Launch4j 3.50" "$L4J_SHA256"
if [ ! -f "$L4J_DIR/launch4j.jar" ]; then
    tar -xzf "$L4J_TGZ" -C "$CACHE_DIR"
fi
[ -f "$L4J_DIR/launch4j.jar" ] || fail "Launch4j konnte nicht entpackt werden."
[ -f "$L4J_DIR/LICENSE.txt" ] || fail "Launch4j-Lizenzdatei fehlt."

download "$JRE_URL" "$JRE_ZIP" "Eclipse Temurin 17.0.21.1+2 JRE (Windows x64)" "$JRE_SHA256"

echo "==> Paket zusammenstellen: $PACKAGE_NAME"
rm -rf "$STAGE_DIR"
mkdir -p "$STAGE_DIR/app" "$STAGE_DIR/runtime"

cp "$FAT_JAR" "$STAGE_DIR/app/ZeitPlaner.jar"

JRE_TMP="$BUILD_DIR/jre-extract"
rm -rf "$JRE_TMP"
mkdir -p "$JRE_TMP"
unzip -q "$JRE_ZIP" -d "$JRE_TMP" || fail "JRE-Archiv konnte nicht entpackt werden."
JAVA_EXE="$(find "$JRE_TMP" -type f -path '*/bin/java.exe' | head -n 1 || true)"
[ -n "$JAVA_EXE" ] || fail "java.exe im JRE-Archiv nicht gefunden."
JRE_HOME="$(dirname "$(dirname "$JAVA_EXE")")"
cp -a "$JRE_HOME/." "$STAGE_DIR/runtime/"
rm -rf "$JRE_TMP"
[ -f "$STAGE_DIR/runtime/bin/java.exe" ] || fail "runtime/bin/java.exe fehlt nach dem Kopieren."
[ -f "$STAGE_DIR/runtime/bin/javaw.exe" ] || fail "runtime/bin/javaw.exe fehlt nach dem Kopieren."
[ -f "$STAGE_DIR/runtime/release" ] || fail "runtime/release fehlt nach dem Kopieren."

JRE_VERSION="$(sed -n 's/^JAVA_VERSION="\(.*\)"/\1/p' "$STAGE_DIR/runtime/release" | head -n 1)"

echo "==> Icon erzeugen ..."
ICON_PATH="$BUILD_DIR/icon.ico"
python3 - "$ICON_PATH" <<'PY'
import math
import struct
import sys

out_path = sys.argv[1]
SIZES = [16, 24, 32, 48, 64, 128, 256]
SS = 3  # supersampling factor

def clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else hi if v > hi else v

def lerp(a, b, t):
    return a + (b - a) * t

def seg_dist(px, py, ax, ay, bx, by):
    vx, vy = bx - ax, by - ay
    wx, wy = px - ax, py - ay
    length2 = vx * vx + vy * vy
    t = clamp((wx * vx + wy * vy) / length2) if length2 > 0 else 0.0
    cx, cy = ax + vx * t, ay + vy * t
    return math.hypot(px - cx, py - cy)

def shade(x, y, s, ss):
    # Normalized coordinates (0..1) so every icon size shows the full design:
    # rounded teal square, white clock circle, teal check mark.
    ux = (x + 0.5) / s
    uy = (y + 0.5) / s
    aa = 1.0 / s
    cx = cy = 0.5
    half = 0.46
    radius = 0.24
    inner = half - radius
    dx = abs(ux - cx)
    dy = abs(uy - cy)
    qx = max(dx - inner, 0.0)
    qy = max(dy - inner, 0.0)
    dist_rr = math.hypot(qx, qy) - radius
    edge = clamp(0.5 - dist_rr / (2.0 * aa))
    if edge <= 0.0:
        return (0, 0, 0, 0)
    # gradient light teal to dark teal
    t = clamp((ux + uy) / 2.0)
    r = lerp(0x00, 0x00, t)
    g = lerp(0x8C, 0x4D, t)
    b = lerp(0x7A, 0x43, t)
    # white clock circle
    d_circle = math.hypot(ux - cx, uy - cy)
    circle_cover = clamp(0.5 - (d_circle - 0.33) / (2.0 * aa))
    if circle_cover > 0.0:
        r = lerp(r, 255.0, circle_cover)
        g = lerp(g, 255.0, circle_cover)
        b = lerp(b, 255.0, circle_cover)
    # check mark
    lw = 0.085 / 2.0
    d1 = seg_dist(ux, uy, 0.36, 0.52, 0.47, 0.63)
    d2 = seg_dist(ux, uy, 0.47, 0.63, 0.65, 0.41)
    cover = clamp(0.5 - (min(d1, d2) - lw) / (2.0 * aa))
    if cover > 0.0:
        r = lerp(r, 0.0, cover)
        g = lerp(g, 0x69, cover)
        b = lerp(b, 0x5C, cover)
    return (r, g, b, edge)

def render(size):
    rows = []
    for oy in range(size):
        row = []
        for ox in range(size):
            sr = sg = sb = sa = 0.0
            for sy in range(SS):
                for sx in range(SS):
                    r, g, b, a = shade(ox * SS + sx, oy * SS + sy, size * SS, SS)
                    sr += r * a; sg += g * a; sb += b * a; sa += a
            n = SS * SS
            a = sa / n
            if sa > 0:
                r = sr / sa; g = sg / sa; b = sb / sa
            else:
                r = g = b = 0.0
            row.append((int(round(clamp(r, 0, 255))), int(round(clamp(g, 0, 255))), int(round(clamp(b, 0, 255))), int(round(clamp(a, 0, 1) * 255))))
        rows.append(row)
    return rows

def encode_ico_entry(size):
    pixels = render(size)
    xor = bytearray()
    for row in reversed(pixels):
        for r, g, b, a in row:
            xor += bytes((b, g, r, a))
    mask_row = ((size + 31) // 32) * 4
    and_mask = bytes(mask_row * size)
    header = struct.pack('<IiiHHIIiiII', 40, size, size * 2, 1, 32, 0, len(xor) + len(and_mask), 0, 0, 0, 0)
    return header + bytes(xor) + and_mask

entries = []
for size in SIZES:
    data = encode_ico_entry(size)
    entries.append((size, data))

header = struct.pack('<HHH', 0, 1, len(entries))
offset = 6 + 16 * len(entries)
directory = bytearray()
blobs = bytearray()
for size, data in entries:
    width = 0 if size >= 256 else size
    directory += struct.pack('<BBBBHHII', width, width, 0, 0, 1, 32, len(data), offset)
    blobs += data
    offset += len(data)

with open(out_path, 'wb') as f:
    f.write(header + bytes(directory) + bytes(blobs))
print("Icon geschrieben:", out_path)
PY
[ -s "$ICON_PATH" ] || fail "icon.ico wurde nicht erzeugt."

# Launch4j configuration (written into the staging folder so relative paths resolve there).
cat > "$STAGE_DIR/launch4j.xml" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<launch4jConfig>
  <headerType>gui</headerType>
  <jar>app/ZeitPlaner.jar</jar>
  <dontWrapJar>false</dontWrapJar>
  <outfile>ZeitPlaner.exe</outfile>
  <errTitle>ZeitPlaner</errTitle>
  <cmdLine></cmdLine>
  <chdir>.</chdir>
  <priority>normal</priority>
  <downloadUrl>https://adoptium.net/</downloadUrl>
  <supportUrl></supportUrl>
  <stayAlive>false</stayAlive>
  <restartOnCrash>false</restartOnCrash>
  <icon>$ICON_PATH</icon>
  <jre>
    <path>runtime</path>
    <requiresJdk>false</requiresJdk>
    <requires64Bit>true</requires64Bit>
    <minVersion>17</minVersion>
    <opt>-Dzeitplaner.installDir=.</opt>
  </jre>
  <versionInfo>
    <fileVersion>${VERSION}.0</fileVersion>
    <txtFileVersion>${VERSION}</txtFileVersion>
    <fileDescription>ZeitPlaner ${VERSION} (Windows)</fileDescription>
    <copyright>MIT License</copyright>
    <productVersion>${VERSION}.0</productVersion>
    <txtProductVersion>${VERSION}</txtProductVersion>
    <productName>ZeitPlaner</productName>
    <companyName>ZeitPlaner</companyName>
    <internalName>ZeitPlaner</internalName>
    <originalFilename>ZeitPlaner.exe</originalFilename>
  </versionInfo>
</launch4jConfig>
EOF

echo "==> ZeitPlaner.exe mit Launch4j erzeugen ..."
"$JAVA" -Djava.awt.headless=true -jar "$L4J_DIR/launch4j.jar" "$STAGE_DIR/launch4j.xml" || fail "Launch4j ist fehlgeschlagen."
rm -f "$STAGE_DIR/launch4j.xml"
[ -f "$STAGE_DIR/ZeitPlaner.exe" ] || fail "ZeitPlaner.exe wurde nicht erzeugt."

echo "==> Batch-Fallback und Begleitdateien schreiben ..."
python3 - "$STAGE_DIR/ZeitPlaner.bat" <<'PY'
import sys
content = (
    "@echo off\r\n"
    "rem Fallback start if ZeitPlaner.exe is blocked by SmartScreen or antivirus.\r\n"
    "setlocal\r\n"
    "set \"DIR=%~dp0\"\r\n"
    "cd /d \"%DIR%\"\r\n"
    "if not exist \"%DIR%runtime\\bin\\javaw.exe\" (\r\n"
    "  echo Java runtime not found: %DIR%runtime\\bin\\javaw.exe\r\n"
    "  pause\r\n"
    "  exit /b 1\r\n"
    ")\r\n"
    "if not exist \"%DIR%app\\ZeitPlaner.jar\" (\r\n"
    "  echo Application jar not found: %DIR%app\\ZeitPlaner.jar\r\n"
    "  pause\r\n"
    "  exit /b 1\r\n"
    ")\r\n"
    "start \"\" \"%DIR%runtime\\bin\\javaw.exe\" -jar \"%DIR%app\\ZeitPlaner.jar\" %*\r\n"
    "endlocal\r\n"
)
with open(sys.argv[1], "wb") as f:
    f.write(content.encode("ascii"))
PY

python3 - "$STAGE_DIR/LIESMICH.txt" "$VERSION" "$JRE_VERSION" <<'PY'
import sys
path, version, jre_version = sys.argv[1], sys.argv[2], sys.argv[3]
text = f"""ZeitPlaner {version} für Windows (x64) – portables Paket
=========================================================

Starten
-------
1. Den kompletten Ordner "ZeitPlaner-v{version}-windows-x64" an einen beliebigen Ort
   entpacken (z. B. unter "Dokumente" oder auf den Desktop). Nicht nur die EXE einzeln
   verschieben: der Ordner "runtime" und der Ordner "app" werden benötigt.
2. ZeitPlaner.exe doppelklicken. Es ist keine Installation und kein Java auf dem PC nötig
   (eine Temurin-JRE {jre_version} für Windows x64 ist im Ordner "runtime" enthalten).
3. Windows SmartScreen kann die EXE beim ersten Start prüfen. Offizielle Releases werden
   über SignPath Foundation signiert, sobald die Freigabe vorliegt (siehe README, Code
   signing policy); lokale Builds sind unsigniert. Bei einer Warnung: Über "Weitere
   Informationen" → "Trotzdem ausführen" starten oder alternativ ZeitPlaner.bat
   doppelklicken (startet dasselbe JAR mit der mitgelieferten Laufzeit).

Speicherort der Daten
---------------------
Alle Daten liegen ausschließlich lokal in:
  %APPDATA%\\ZeitPlaner\\zeitplaner.json
(kein Konto, keine Cloud). Nur die optionale Update-Prüfung und der Update-Download nutzen
GitHub; die automatische Update-Prüfung lässt sich in den Einstellungen abschalten.
Ein anderer Datenordner ist über den Startparameter
"--data-dir=Pfad" möglich, z. B.:  ZeitPlaner.exe --data-dir=D:\\ZeitPlanerDaten
Eine Sicherung (JSON) lässt sich in den Einstellungen exportieren und importieren.
Die Android-App und die Windows-App nutzen getrennte Datenbestände; die Android-Datenbank
wird nicht übernommen. Glukosewerte können zwischen beiden Apps per CSV ausgetauscht werden.
Startoptionen: --data-dir=Pfad sowie --english/--german funktionieren auch mit ZeitPlaner.exe.
--version und --selfcheck (Headless-Selbsttest) über die Konsole aufrufen:
  runtime\\bin\\java.exe -jar app\\ZeitPlaner.jar --selfcheck
(Die GUI-EXE gibt keine Konsolenausgabe aus.)

Funktionen der Windows-Version
------------------------------
- Heute: Tagesübersicht mit Aufgaben, Routinen, fälliger Post und letztem Glukosewert
- Aufgaben: Einmalig/wiederkehrend, Kategorien, Priorität, Zeitfenster, KW-Liste, Tags,
  Erinnerungen, Aufgabenschritte, Abhängigkeiten, Duplizieren, Erledigen, Filter und Suche
- Planer: Jahresplaner mit KW 1–53 und gespeicherten Plänen, Planen Modus A (Realismus-Check)
  und Modus B (frühester realistischer Zeitraum)
- Alltag: Routinen mit Wochentagen, Startzeit, Dauer, Abhaken für heute/vergangene Tage,
  Serie (Streak) und Wochenbilanz
- Diabetes: manuelle Werte, CSV-Import/-Export, 24-Stunden-Verlauf, Auswertung für 7/14/30 Tage
  (Zeit im Zielbereich, Durchschnitt, Min–Max, GMI-Schätzwert), Schwellenwert-Alarme
- Post: Dokumente mit Typ, Status, Fälligkeit, Suche, Notizen, Tags und optionaler
  Verknüpfung zu einer lokalen Datei (öffnen mit dem Systemprogramm)
- Einstellungen: Kategorien, Darstellung (Hell-/Dunkelmodus), Ruhezeiten, Datenordner, JSON-Sicherung
- Updates: prüft höchstens einmal täglich auf GitHub nach einer neuen Version, lädt das
  Windows-Paket herunter, prüft die SHA-256-Prüfsumme und installiert es nach dem Beenden

Wichtige Grenzen
----------------
- Erinnerungen und Glukose-Alarme werden nur angezeigt, solange ZeitPlaner läuft oder im
  Infobereich (Systemtray) bleibt. Beim Schließen des Fensters läuft die App im Infobereich
  weiter; beendet wird sie über das Symbol im Infobereich oder "Datei → Beenden".
- Die Windows-Version ist KEIN Medizinprodukt und kein zugelassenes CGM-Alarmsystem.
  Alarme können verspätet oder gar nicht auslösen; keine Dosierungsempfehlung.
- Health-Connect-Anbindung, Kamera-Scan/OCR, Standort-Geofence, Sprachsteuerung,
  Vollbild-/Overlay-Erinnerungen und Sprachansage (TTS) gibt es nur in der Android-App.
- Routinen-Erinnerungen sind auf Windows nicht enthalten (nur Abhaken/Check-ins).
- Voraussetzung: Windows 10/11 (x64). Kein Installer, keine Admin-Rechte nötig.
- Lizenzhinweise: siehe THIRD-PARTY-NOTICES.txt. Der Quellcode steht unter der MIT-Lizenz.
"""
with open(path, "w", encoding="utf-8-sig", newline="\r\n") as f:
    f.write(text)
PY

python3 - "$STAGE_DIR/THIRD-PARTY-NOTICES.txt" "$VERSION" "$JRE_VERSION" "$L4J_DIR/LICENSE.txt" <<'PY'
import sys
path, version, jre_version, l4j_license_path = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
with open(l4j_license_path, "r", encoding="utf-8", errors="replace") as f:
    l4j_license = f.read().replace("\r\n", "\n").strip()
text = f"""ZeitPlaner {version} (Windows) – Third-Party Notices
====================================================

ZeitPlaner source code is licensed under the MIT License.

This package bundles the following third-party components:

1. Kotlin standard library and kotlinx.serialization (JSON)
   Copyright JetBrains s.r.o. and Kotlin Programming Language contributors.
   Licensed under the Apache License, Version 2.0.
   https://kotlinlang.org/  ·  https://github.com/Kotlin/kotlinx.serialization

2. FlatLaf (com.formdev:flatlaf 3.5.4)
   Copyright FormDev Software GmbH.
   Licensed under the Apache License, Version 2.0.
   https://www.formdev.com/flatlaf/

3. Eclipse Temurin 17 JRE for Windows x64 (version {jre_version})
   Copyright Eclipse Adoptium / OpenJDK contributors.
   Licensed under GPLv2 with the Classpath Exception. The runtime folder contains the
   corresponding license and legal files (runtime/legal/...).
   https://adoptium.net/

4. Launch4j 3.50 launcher stub (embedded in ZeitPlaner.exe)
   Copyright (c) 2004, 2021 Grzegorz Kowal. All rights reserved.
   BSD 3-Clause License:

{l4j_license}

Apache License, Version 2.0
---------------------------
Licensed under the Apache License, Version 2.0 (the "License"); you may not use
these files except in compliance with the License. You may obtain a copy of the
License at: https://www.apache.org/licenses/LICENSE-2.0
Unless required by applicable law or agreed to in writing, software distributed
under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
CONDITIONS OF ANY KIND, either express or implied. See the License for the
specific language governing permissions and limitations under the License.
"""
with open(path, "w", encoding="utf-8-sig", newline="\r\n") as f:
    f.write(text)
PY

echo "==> Inhalt prüfen ..."
[ -f "$STAGE_DIR/ZeitPlaner.exe" ] || fail "ZeitPlaner.exe fehlt."
[ -f "$STAGE_DIR/app/ZeitPlaner.jar" ] || fail "app/ZeitPlaner.jar fehlt."
[ -f "$STAGE_DIR/runtime/bin/java.exe" ] || fail "runtime/bin/java.exe fehlt."
[ -f "$STAGE_DIR/runtime/bin/javaw.exe" ] || fail "runtime/bin/javaw.exe fehlt."
if ! python3 - "$STAGE_DIR/ZeitPlaner.exe" <<'PY'
import struct, sys
with open(sys.argv[1], 'rb') as f:
    dos = f.read(64)
    if dos[:2] != b'MZ':
        sys.exit(1)
    pe_offset = struct.unpack_from('<I', dos, 0x3c)[0]
    f.seek(pe_offset)
    if f.read(4) != b'PE\0\0':
        sys.exit(1)
    machine = struct.unpack('<H', f.read(2))[0]
    # 0x14c = x86, 0x8664 = x64
    if machine not in (0x14c, 0x8664):
        sys.exit(1)
print(f"    ZeitPlaner.exe: gueltige Windows-PE-Datei (Machine 0x{machine:04x})")
PY
then
    fail "ZeitPlaner.exe ist keine gültige Windows-PE-Datei."
fi
if python3 - "$STAGE_DIR/ZeitPlaner.exe" <<'PY'
import sys, zipfile
try:
    with zipfile.ZipFile(sys.argv[1]) as z:
        names = set(z.namelist())
        ok = (
            'de/zeitplaner/desktop/MainKt.class' in names
            and 'META-INF/MANIFEST.MF' in names
            and any(n.startswith('com/formdev/flatlaf/') for n in names)
            and any(n.startswith('kotlinx/serialization/') for n in names)
        )
except Exception:
    ok = False
sys.exit(0 if ok else 1)
PY
then
    echo "    Eingebettetes JAR: OK (MainKt, FlatLaf und kotlinx.serialization gefunden)"
else
    fail "Eingebettetes JAR in ZeitPlaner.exe konnte nicht geprüft werden."
fi
"$JAVA" -jar "$STAGE_DIR/app/ZeitPlaner.jar" --version

echo "==> ZIP erstellen: $OUT_ZIP"
TMP_ZIP="$OUT_ZIP.tmp"
rm -f "$TMP_ZIP" "$OUT_ZIP"
(cd "$BUILD_DIR" && zip -r -9 -q "$TMP_ZIP" "$PACKAGE_NAME")
mv "$TMP_ZIP" "$OUT_ZIP"
[ -s "$OUT_ZIP" ] || fail "ZIP wurde nicht erstellt."

echo "==> Inhalt des ZIP (Auszug):"
unzip -l "$OUT_ZIP" | sed -n '1,12p'
echo "    ..."
unzip -l "$OUT_ZIP" | tail -n 4

echo ""
echo "==> Fertig"
echo "    Paket:  $OUT_ZIP"
echo "    Größe:  $(du -h "$OUT_ZIP" | cut -f1) ($(stat -c %s "$OUT_ZIP") Bytes)"
echo "    SHA256: $(sha256sum "$OUT_ZIP" | cut -d' ' -f1)"
echo "    JRE:    Temurin $JRE_VERSION"
echo "    Hinweis: Die EXE ist in lokalen Builds nicht signiert und wurde nicht auf einem Windows-System gestartet."
