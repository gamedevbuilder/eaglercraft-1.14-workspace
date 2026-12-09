#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SOURCE="$ROOT/src/main/java/net/minecraft/world/gen/v118"
MD5_SOURCE="$ROOT/src/main/java/net/lax1dude/eaglercraft/crypto"
TEMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TEMP_DIR"' EXIT

javac --release 11 -d "$TEMP_DIR" \
  "$MD5_SOURCE/GeneralDigest.java" \
  "$MD5_SOURCE/MD5Digest.java" \
  "$SOURCE/RandomSource118.java" \
  "$SOURCE/PositionalRandomFactory118.java" \
  "$SOURCE/Xoroshiro128PlusPlus118.java" \
  "$SOURCE/XoroshiroRandomSource118.java" \
  "$SOURCE/ToFloatFunction118.java" \
  "$SOURCE/CubicSpline118.java" \
  "$SOURCE/ImprovedNoise118.java" \
  "$SOURCE/PerlinNoise118.java" \
  "$SOURCE/NormalNoise118.java" \
  "$SOURCE/TerrainShaper118.java" \
  "$ROOT/tools/worldgen118/Stage1SmokeTest.java"

java -cp "$TEMP_DIR" Stage1SmokeTest
