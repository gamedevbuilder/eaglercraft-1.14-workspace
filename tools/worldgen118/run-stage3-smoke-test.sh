#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAR_INPUT="${1:-}"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

SOURCE="$ROOT/src/main/java/net/minecraft/world/gen/v118"
DIGEST="$ROOT/src/main/java/net/lax1dude/eaglercraft/crypto"
SUPPORT="$ROOT/tools/worldgen118/jar-parity-support"
CLASSPATH=""

if [[ -n "$JAR_INPUT" ]]; then
  if [[ ! -f "$JAR_INPUT" ]]; then
    echo "Client JAR not found: $JAR_INPUT" >&2
    exit 2
  fi
  JAR_INPUT="$(cd "$(dirname "$JAR_INPUT")" && pwd)/$(basename "$JAR_INPUT")"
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
  CLASSPATH="$TMP_DIR/client-1.18-unsigned.jar"
fi

mkdir -p "$TMP_DIR/classes"
SOURCES=(
  "$DIGEST/GeneralDigest.java"
  "$DIGEST/MD5Digest.java"
  "$SOURCE/RandomSource118.java"
  "$SOURCE/PositionalRandomFactory118.java"
  "$SOURCE/Xoroshiro128PlusPlus118.java"
  "$SOURCE/XoroshiroRandomSource118.java"
  "$SOURCE/ToFloatFunction118.java"
  "$SOURCE/CubicSpline118.java"
  "$SOURCE/ImprovedNoise118.java"
  "$SOURCE/PerlinNoise118.java"
  "$SOURCE/NormalNoise118.java"
  "$SOURCE/BlendedNoise118.java"
  "$SOURCE/Overworld118TerrainSampler.java"
  "$SOURCE/TerrainShaper118.java"
  "$SOURCE/Climate118BiomeSampler.java"
  "$ROOT/tools/worldgen118/Stage1SmokeTest.java"
  "$ROOT/tools/worldgen118/TerrainShaper118GoldenTest.java"
  "$ROOT/tools/worldgen118/Overworld118TerrainSamplerTest.java"
  "$ROOT/tools/worldgen118/Overworld118HeightParityTest.java"
  "$ROOT/tools/worldgen118/Climate118BiomeSamplerTest.java"
  "$ROOT/tools/worldgen118/Climate118SurfaceCoherenceTest.java"
  "$ROOT/tools/worldgen118/Climate118GenerationBenchmark.java"
)

if [[ -n "$JAR_INPUT" ]]; then
  while IFS= read -r file; do SOURCES+=("$file"); done < <(find "$SUPPORT" -name '*.java' -print | sort)
  SOURCES+=(
    "$ROOT/tools/worldgen118/Vanilla118ParityTest.java"
    "$ROOT/tools/worldgen118/Vanilla118BlendedNoiseParityTest.java"
    "$ROOT/tools/worldgen118/Vanilla118ClimateNoiseParityTest.java"
  )
fi

JAVAC_CP=()
if [[ -n "$CLASSPATH" ]]; then JAVAC_CP=(-cp "$CLASSPATH"); fi
javac --release 11 "${JAVAC_CP[@]}" -d "$TMP_DIR/classes" "${SOURCES[@]}"
RUN_CP="$TMP_DIR/classes${CLASSPATH:+:$CLASSPATH}"

java -cp "$RUN_CP" Stage1SmokeTest
java -cp "$RUN_CP" TerrainShaper118GoldenTest
java -cp "$RUN_CP" Overworld118TerrainSamplerTest
java -cp "$RUN_CP" Overworld118HeightParityTest
java -cp "$RUN_CP" net.minecraft.world.gen.v118.Climate118BiomeSamplerTest
java -cp "$RUN_CP" net.minecraft.world.gen.v118.Climate118SurfaceCoherenceTest 256 0,12345,8675309
python3 "$ROOT/tools/worldgen118/test-provider-biome-mapping.py"
bash "$ROOT/tools/worldgen118/test-world-type-versioning.sh"
java -cp "$RUN_CP" net.minecraft.world.gen.v118.Climate118GenerationBenchmark 100

if [[ -n "$JAR_INPUT" ]]; then
  java -cp "$RUN_CP" Vanilla118ParityTest
  java -cp "$RUN_CP" Vanilla118BlendedNoiseParityTest
  java -cp "$RUN_CP" Vanilla118ClimateNoiseParityTest
fi

echo "PASS: Stage 3 smoke suite"
echo "To render paired PNG maps: java -cp <classes> net.minecraft.world.gen.v118.Climate118HeadlessMap 2048 0,12345,8675309 <output-dir>"
