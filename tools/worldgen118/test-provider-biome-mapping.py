#!/usr/bin/env python3
"""Static coverage check: every 1.18.0 surface id maps to an existing 1.14 Biomes field."""
import re
from pathlib import Path

root = Path(__file__).resolve().parents[2]
sampler = (root / "src/main/java/net/minecraft/world/gen/v118/Climate118BiomeSampler.java").read_text()
provider = (root / "src/main/java/net/minecraft/world/biome/provider/Climate118BiomeProvider.java").read_text()
biomes = (root / "src/main/java/net/minecraft/world/biome/Biomes.java").read_text()

# The builder uses string ids for every leaf in the 1.18.0 biome tables. These
# lower_snake_case string literals are the complete set, including fallbacks.
source_ids = set(re.findall(r'"([a-z][a-z0-9_]+)"', sampler))
source_ids.discard("target")
source_ids.discard("values")
source_ids.discard("temperature")
source_ids.discard("vegetation")
case_ids = set(re.findall(r'case\s+"([a-z][a-z0-9_]+)"\s*:', provider))
missing_ids = sorted(source_ids - case_ids)

existing_biome_fields = set(re.findall(r'public\s+static\s+final\s+Biome\s+([A-Z][A-Z0-9_]*)\s*=', biomes))
map_body = provider.split("public static Biome mapBiomeId", 1)[1].split("private static final class ChunkBiomeCache", 1)[0]
used_fields = set(re.findall(r'Biomes\.([A-Z][A-Z0-9_]*)', map_body))
missing_fields = sorted(used_fields - existing_biome_fields)

if missing_ids or missing_fields:
    raise SystemExit("FAIL: missing biome mappings ids=" + repr(missing_ids)
                     + " fields=" + repr(missing_fields))
print("PASS: provider switch covers all " + str(len(case_ids))
      + " mapped 1.18 biome ids; every referenced Biomes field exists in 1.14")
