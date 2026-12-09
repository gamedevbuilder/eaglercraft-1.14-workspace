#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
MAIN_CLASSES="$ROOT/target_lwjgl_desktop/build/classes/java/main"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

required_classes=(
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/Overworld118TerrainSampler.class"
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/RiverField118.class"
  "$MAIN_CLASSES/net/minecraft/world/gen/v118/RiverConfig118.class"
)
for class_file in "${required_classes[@]}"; do
  if [[ ! -f "$class_file" ]]; then
    echo "Required compiled class is missing: ${class_file#$MAIN_CLASSES/}" >&2
    echo "The Stage 3.5 desktop compile must complete successfully before this test." >&2
    echo "Run: ./gradlew :target_lwjgl_desktop:compileJava --no-daemon --rerun-tasks" >&2
    exit 2
  fi
done

javac --release 11 -cp "$MAIN_CLASSES" -d "$TMP_DIR" \
  "$ROOT/tools/worldgen118/RiverField118DeterminismTest.java" \
  "$ROOT/tools/worldgen118/River118SamplerBenchmark.java"

java -cp "$TMP_DIR:$MAIN_CLASSES" net.minecraft.world.gen.v118.RiverField118DeterminismTest
java -cp "$TMP_DIR:$MAIN_CLASSES" net.minecraft.world.gen.v118.River118SamplerBenchmark "${1:-200}" "${2:-12345}"
