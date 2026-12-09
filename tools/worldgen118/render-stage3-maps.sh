#!/usr/bin/env bash
set -euo pipefail
# Stage 3.5 extends the paired Stage 3 biome/height map with a hydrology layer.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
exec bash "$ROOT/tools/worldgen118/render-stage35-maps.sh" "${1:-1024}" "${2:-0,12345,8675309}" "${3:-$ROOT/build/worldgen118-stage35-maps}"
