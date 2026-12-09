#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SIZE="${1:-1024}"
SEEDS="${2:-0,12345,8675309}"
OUT="${3:-$ROOT/build/worldgen118-stage35-maps}"
MAIN_CLASSES="$ROOT/target_lwjgl_desktop/build/classes/java/main"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

required_classes=(
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/Overworld118TerrainSampler.class"
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/Climate118BiomeSampler.class"
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/RiverField118.class"
)
for class_file in "${required_classes[@]}"; do
  if [[ ! -f "$class_file" ]]; then
    echo "Required compiled class is missing: ${class_file#$MAIN_CLASSES/}" >&2
    echo "The Stage 3.5 desktop compile must complete successfully before map generation." >&2
    echo "Run: ./gradlew :target_lwjgl_desktop:compileJava --no-daemon --rerun-tasks" >&2
    exit 2
  fi
done
mkdir -p "$OUT" "$TMP_DIR/classes"
javac --release 11 -cp "$MAIN_CLASSES" -d "$TMP_DIR/classes" \
  "$ROOT/tools/worldgen118/Climate118HeadlessMap.java"
java -Xmx2G -cp "$TMP_DIR/classes:$MAIN_CLASSES" \
  net.minecraft.world.gen.v118.Climate118HeadlessMap "$SIZE" "$SEEDS" "$OUT"
echo "Wrote biome, height and hydrology overlay PNGs to: $OUT"
