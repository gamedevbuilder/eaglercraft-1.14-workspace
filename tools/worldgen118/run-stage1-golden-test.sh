#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAR_INPUT="${1:-}"
if [[ -z "$JAR_INPUT" || ! -f "$JAR_INPUT" ]]; then
  echo "Usage: $0 /path/to/vanilla-1.18-client.jar" >&2
  exit 2
fi
JAR_INPUT="$(cd "$(dirname "$JAR_INPUT")" && pwd)/$(basename "$JAR_INPUT")"
SOURCE="$ROOT/src/main/java/net/minecraft/world/gen/v118"
DIGEST="$ROOT/src/main/java/net/lax1dude/eaglercraft/crypto"
SUPPORT="$ROOT/tools/worldgen118/jar-parity-support"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

# Remove Mojang's signature entries only; all class bytes are kept unchanged.
python3 - "$JAR_INPUT" "$TMP_DIR/client-1.18-unsigned.jar" <<'PY'
import sys, zipfile
src, dst = sys.argv[1:]
with zipfile.ZipFile(src, 'r') as zin, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        upper = item.filename.upper()
        if upper.startswith('META-INF/') and upper.endswith(('.SF', '.RSA', '.DSA', '.EC')):
            continue
        zout.writestr(item, zin.read(item.filename))
PY

CLIENT_JAR="$TMP_DIR/client-1.18-unsigned.jar"
mkdir -p "$TMP_DIR/classes"

javac --release 11 -cp "$CLIENT_JAR" -d "$TMP_DIR/classes" \
  "$DIGEST/GeneralDigest.java" \
  "$DIGEST/MD5Digest.java" \
  "$SOURCE/RandomSource118.java" \
  "$SOURCE/PositionalRandomFactory118.java" \
  "$SOURCE/Xoroshiro128PlusPlus118.java" \
  "$SOURCE/XoroshiroRandomSource118.java" \
  "$SOURCE/ToFloatFunction118.java" \
  "$SOURCE/CubicSpline118.java" \
  "$SOURCE/ImprovedNoise118.java" \
  "$SOURCE/PerlinNoise118.java" \
  "$SOURCE/NormalNoise118.java" \
  "$SOURCE/BlendedNoise118.java" \
  "$SOURCE/Overworld118TerrainSampler.java" \
  "$SOURCE/TerrainShaper118.java" \
  $(find "$SUPPORT" -name '*.java' -print | sort) \
  "$ROOT/tools/worldgen118/Stage1SmokeTest.java" \
  "$ROOT/tools/worldgen118/TerrainShaper118GoldenTest.java" \
  "$ROOT/tools/worldgen118/Vanilla118ParityTest.java" \
  "$ROOT/tools/worldgen118/Vanilla118BlendedNoiseParityTest.java" \
  "$ROOT/tools/worldgen118/Overworld118TerrainSamplerTest.java" \
  "$ROOT/tools/worldgen118/Overworld118HeightParityTest.java"

java -cp "$TMP_DIR/classes:$CLIENT_JAR" Stage1SmokeTest
java -cp "$TMP_DIR/classes:$CLIENT_JAR" Vanilla118ParityTest
java -cp "$TMP_DIR/classes:$CLIENT_JAR" Vanilla118BlendedNoiseParityTest
java -cp "$TMP_DIR/classes:$CLIENT_JAR" Overworld118TerrainSamplerTest
java -cp "$TMP_DIR/classes:$CLIENT_JAR" Overworld118HeightParityTest
java -cp "$TMP_DIR/classes:$CLIENT_JAR" TerrainShaper118GoldenTest
