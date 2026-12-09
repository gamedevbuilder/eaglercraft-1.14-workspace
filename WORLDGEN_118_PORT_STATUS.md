# Minecraft 1.18 World-generation port status

## Scope and invariants

This work targets the supplied Eaglercraft 1.14.4 workspace and the supplied
vanilla Minecraft Java 1.18.0 client. The port is algorithm-only. The intended
engine constraints remain:

- World Y range stays 0–255, sea level stays 63, and bedrock stays at the bottom.
- Chunk/network/save formats and the renderer are not changed.
- The existing 1.14 generator remains intact and selectable.
- 1.14 blocks and the existing 1.14 layered biome provider remain in use through
  Stage 2; terrain will not yet align to climate biomes.
- Density generation uses the existing 4x8 block cell-corner sampling path and
  trilinear interpolation. There is no per-block expensive noise evaluation.
- New worldgen source is Java 11 language/API compatible and avoids reflection,
  concurrent random tricks, and unsupported TeaVM APIs.

## Stage 0 — source identification

- The supplied `client.jar` SHA-1 is
  `d49eb6caed53d23927648c97451503442f9e26fd`.
- The supplied Mojang `client.txt` mappings were checked against the obfuscated
  class names/signatures in that JAR. Relevant classes include `dgy`
  (`ImprovedNoise`), `dhb` (`PerlinNoise`), `dha` (`NormalNoise`), `cbm`
  (`TerrainShaper`), `cti` (`NoiseSampler`), `dgx` (`BlendedNoise`) and `ctl`
  (`NoiseSlider`).
- The decompiled source cross-reference used for the full spline and noise
  settings is `MCFireworkDev/MinecraftDeobfuscated-Mojang`, commit
  `5eee6836299dff5cc6348f0319d55c855582e878` (the 1.18 release source tree),
  cross-checked with bytecode from the supplied 1.18 JAR. An earlier
  `Experimental-Snapshots/1.18` ref was rejected because it predates the final
  release terrain-shaper implementation.

## Stage 1 — noise and terrain-shaping primitives

The Stage 1 classes live in `src/main/java/net/minecraft/world/gen/v118/`:

- `ToFloatFunction118` — minimal float function interface.
- `ImprovedNoise118` — 1.18 improved Perlin lattice and sampling.
- `PerlinNoise118` — 1.18 octave stacks.
- `NormalNoise118` — two independently seeded Perlin stacks and 1.18 scaling.
- `CubicSpline118` — constant and cubic-Hermite multipoint spline evaluation.
- `TerrainShaper118` — 1.18 overworld offset, factor and jaggedness splines,
  including amplified transforms.
- `RandomSource118`, `Xoroshiro128PlusPlus118`,
  `XoroshiroRandomSource118`, and `PositionalRandomFactory118` — the vanilla
  1.18 Xoroshiro and named positional-seeding path.

**Seeding result:** the Overworld noise path now reproduces vanilla 1.18
hash-of-name positional seeding (UTF-8 name hashed with MD5 and mixed into the
Xoroshiro positional seed). It does not use Eaglercraft's 48-bit `Random` for
these noise streams, and it does not merely match statistically. The
implementation uses the project's `net.lax1dude.eaglercraft.crypto.MD5Digest`
rather than `java.security.MessageDigest` or `java.util.Random`.

### Stage 1 / Stage 2 isolated test results

Run the complete isolated Java 11 test set from the workspace root with:

```bash
bash tools/worldgen118/run-stage1-golden-test.sh /path/to/client.jar
```

Results on 2026-12-08:

- `Stage1SmokeTest`: passed.
- Supplied-JAR `NormalNoise` parity: **60 cases passed**, exact double equality
  (five seeds, three named noises, four coordinates per noise).
- Supplied-JAR `PerlinNoise`/`ImprovedNoise` blended-noise parity:
  **35 cases passed**, exact equality to the supplied JAR's `dhb`/`dgy` classes
  using the `dgx.calculateNoise` bytecode formula.
- `TerrainShaper118GoldenTest`: **12 normal/amplified source-derived golden
  fixtures passed**. The JAR's `cbm` TerrainShaper class was not instantiated
  directly because its static codec/DFU dependencies are not included in the
  client JAR; the port's spline implementation and fixtures are based on the
  decompiled 1.18 release implementation.
- `Overworld118TerrainSamplerTest`: **six repeatability cases passed**, with
  finite 33-sample columns and slide endpoints verified at Y=0 and Y=256.
- `Overworld118HeightParityTest`: **five cases passed**. This mirrors the
  inherited 1.14 `makeBase` vertical/X/Z interpolation and
  `func_222529_a`/`MathHelper.lerp3` height-query interpolation from the same
  33-sample columns; both density results and fluid/solid height thresholds
  matched. This is an algorithm-level test, not a live chunk/Heightmap test.

The isolated tests compile their relevant classes using `javac --release 11`.

## Stage 2 — 1.18 terrain sampler and selectable generator

Added:

- `src/main/java/net/minecraft/world/gen/v118/BlendedNoise118.java` — the
  1.18 `dgx` base 3D min-limit/max-limit/selector noise with the legacy
  sequential octave stacks used by the release's `NoiseSampler`.
- `src/main/java/net/minecraft/world/gen/v118/Overworld118TerrainSampler.java` —
  continentalness, erosion, ridge/weirdness, offset and jagged signals;
  `TerrainShaper118` parameters; base 3D density, gradient and retargeted
  top/bottom slides.
- `src/main/java/net/minecraft/world/gen/Overworld118ChunkGenerator.java` —
  separate `NoiseChunkGenerator<OverworldGenSettings>` implementation with the
  same 4x8 sampling constructor shape as the old generator. Its
  `func_222548_a` column hook fills the 33 density corners used by inherited
  `makeBase` and height lookup. Spawner, creature, ground-height and sea-level
  behaviour is carried over from the old Overworld generator. The existing
  makeBase stone/fluid/air rule and village/jigsaw density adjustment remain
  inherited and unchanged.
- New `WorldType.DEFAULT_118` (`default_118`, ID 7) and
  `WorldType.AMPLIFIED_118` (`amplified_118`, ID 9), localized in
  `en_us.json`, and a `ChunkGeneratorType.SURFACE_118` registration.
  `OverworldDimension.createChunkGenerator` selects the new generator only for
  those two types. All existing types still take the previous branches and
  continue to create `OverworldChunkGenerator`.

The new world types use the existing `WorldInfo` persistence route:
`generatorName` is written from `WorldType.getSerialization()` and restored
with `WorldType.byName()`. The existing create-world screen enumerates
`WorldType.WORLD_TYPES`, so the two new creatable entries are exposed without
changing the screen or level.dat format.

### Terrain constants traced to the 1.18 source/JAR

- Overworld base-noise settings: `xz_scale=1`, `y_scale=1`, `xz_factor=80`,
  `y_factor=160`; cell width 4 and cell height 8.
- Continentalness: first octave -9, amplitudes
  `[1,1,2,2,2,1,1,1,1]`.
- Erosion: first octave -9, amplitudes `[1,1,0,1,1,0]`.
- Ridge/weirdness: first octave -7, amplitudes `[1,2,1,0,0,0,0]`.
- Offset: first octave -3, amplitudes `[1,1,1,0]`.
- Jaggedness: first octave -16, sixteen unit amplitudes.
- Normal top slide: target `-0.078125`, size 2, offset 8; bottom slide:
  target `0.1171875`, size 3, offset 0. The amplified slides use the JAR's
  amplified values (top offset 0 and bottom target `0.4`). The vertical domain
  is retargeted to Y=0..256 as specified; all noise samples use the real 1.14
  block Y coordinate, and sea level remains 63.

Temperature/humidity climate biome selection, caves, aquifers, ore veins and
surface-rule porting are deliberately not part of Stage 2. The existing 1.14
layer provider remains in use, so mountains/plains/oceans will not yet match
biome placement. Climate biome selection is Stage 3.

### Stage 2 build and runtime status

The required `./gradlew compileJava --no-daemon --stacktrace` was attempted on
2026-12-08. It cannot download the workspace's Gradle 8.14 distribution because
this environment has no DNS/network access to `services.gradle.org`
(`java.net.UnknownHostException`). Consequently:

- The isolated noise/sampler sources and golden tests have compiled with
  `javac --release 11`. `Overworld118ChunkGenerator.java` also passed a focused
  Java 11 syntax/type check against minimal stubs matching the real source
  signatures of its existing Eaglercraft dependencies; the actual `WorldType.java`
  compiled with only the Forge annotation types stubbed. These checks do not
  replace compiling against the full project classpath.
- The full workspace `compileJava`, desktop target, TeaVM JavaScript target and
  TeaVM WASM-GC target have **not** been compiled in this session. An additional
  manual sourcepath compile pulled in the desktop LWJGL/audio/WebRTC runtime and
  stopped on missing external platform libraries and pre-existing unrelated
  source errors before producing the new generator class.
- A live world creation test, 5,000-block flight/reload test, structure/spawn
  test, browser chunk-time benchmark, and visual in-game inspection have **not**
  been run. No chunk-generation timing is claimed.
- The inherited height-query implementation was reviewed and its interpolation
  was compared with the makeBase interpolation in an isolated test, but actual
  generated chunk Heightmaps have not yet been exercised in-game.

Run the following in the Codespace once Gradle 8.14 is available (Java 17 is
already the target project's configured toolchain; the new algorithm sources
also pass `javac --release 11`):

```bash
cd /workspaces/eaglercraft-1.14-workspace
./gradlew :target_lwjgl_desktop:compileJava --no-daemon
./gradlew :target_teavm_javascript:compileJava --no-daemon
./gradlew :target_teavm_wasm_gc:compileJava --no-daemon
cd target_teavm_wasm_gc
mkdir -p javascript_dist
bash CompileBootstrapJS.sh
cd ..
./gradlew :target_teavm_wasm_gc:makeMainWasmClientBundle --no-daemon
```

Then create separate `Default (1.18 terrain)` and `Amplified (1.18 terrain)`
worlds, check spawn/structures, fly beyond 5,000 blocks, leave/reload and compare
terrain, and check the old `Default`, `Amplified` and `Large Biomes` types. The
old 1.14 generator is intentionally untouched and remains the fallback.

## Stage 2 — texture update

The supplied `textures_from_new_jar.zip` report was read and its contents were
applied under `desktopRuntime/resources/assets/minecraft/textures/`:

- **1,453** PNGs overlaid from the archive.
- **20** size/layout-incompatible paths listed in `REPORT.txt` skipped.
- **427** absent/renamed/moved paths listed in `REPORT.txt` left untouched.
- All 1,453 included files had matching dimensions to their original 1.14
  counterparts; no included dimension mismatch was found.
- Original texture tree backed up as the sibling directory
  `desktopRuntime/resources/assets/minecraft/textures.backup-stage2/`.
- Eleven horse base sheets were restored from that backup after static UV
  comparison: the 1.14 horse model's saddle/bridle overlay regions no longer
  corresponded to the 26.3 base sheets. The four horse marking overlays remain
  updated. The complete list and rationale are in `TEXTURE_STAGE2_REPORT.md`.

Packaging inspection: both `target_teavm_wasm_gc/build.gradle.kts` and
`target_teavm_javascript/build.gradle.kts` use
`../desktopRuntime/resources` as their EPK source. The WASM build writes
`target_teavm_wasm_gc/javascript/assets.epk`, which is consumed by
`makeMainWasmClientBundle`. The updated resources are therefore on the normal
browser asset-pack input path; rebuild the EPK/bundle after applying the patch.

Static sheet review covered updated zombie, skeleton, creeper, sheep, villager,
enderman, spider, slime and boat textures, and compared horse base sheets for
UV compatibility. Player, pig, cow, bat, iron golem and minecart paths were not
in the archive and remain 1.14 versions. Full in-game verification of mobs,
particles, environment, and inventory/crafting/furnace/chest GUI remains
outstanding. See `TEXTURE_STAGE2_REPORT.md` for exact counts and reverts.

## Stage 3 handoff

Stage 3 climate biomes are implemented below. Stage 4 can now add noise caves,
aquifers and ore veins on the existing `Overworld118TerrainSampler` /
`Overworld118ChunkGenerator` path. Preserve the Stage 2 density math, named
noise streams, cell grid, 256-block height, and the legacy generator branches.

## Stage 2.1 — promote 1.18 terrain to the normal Default generator

The Stage 2 experimental world types are no longer exposed as Create World
options. The regular **Default** and **Amplified** entries now select the 1.18
terrain generator directly:

- `WorldType.DEFAULT` keeps the serialized name `default` and is now generator
  version **2**. `OverworldDimension.createChunkGenerator()` selects
  `Overworld118ChunkGenerator` for it.
- `WorldType.AMPLIFIED` keeps the serialized name `amplified` and is now
  generator version **2**. It also selects `Overworld118ChunkGenerator`, with
  the amplified TerrainShaper enabled.
- `default_118` and `amplified_118` are marked non-creatable. Their registrations
  and generator routing remain so worlds created during the Stage 2 experiment
  can still be opened.

### Save compatibility and version mapping

The existing `WorldInfo` loader reads `generatorName`, resolves it with
`WorldType.byName`, and, when the canonical type is versioned, calls
`getWorldTypeForGeneratorVersion`. The version migration now resolves as:

| `generatorName` | Saved generatorVersion | Loaded world type | Terrain generator |
|---|---:|---|---|
| `default` | 0 | `DEFAULT_1_1` | original 1.14 |
| `default` | 1 | hidden `DEFAULT_LEGACY` | original 1.14 |
| `default` | 2 or later | `DEFAULT` | 1.18 |
| `amplified` | 0 or 1 | hidden `AMPLIFIED_LEGACY` | original 1.14 |
| `amplified` | 2 or later | `AMPLIFIED` | 1.18 amplified |

`DEFAULT_LEGACY` is hidden from world creation but serializes back to
`generatorName=default`, `generatorVersion=1`. `AMPLIFIED_LEGACY` is hidden
and serializes back to `generatorName=amplified`, `generatorVersion=0`,
matching the pre-versioned 1.14 Amplified saves. The existing `DEFAULT_1_1`
version-0 handling is unchanged. No chunk, packet, or NBT schema was changed.

The Stage 2 normal/amplified selections are now also the canonical world types
sent in join/respawn packets (`default` / `amplified`); clients resolve those
to the same version-2 world types. The hidden legacy type names remain
registered for the internal legacy world type used when an older save is
loaded, so the client can resolve the matching world-type identity without a
network-format change.

Large Biomes, Flat, Buffet and Debug retain their previous world type IDs and
selection/generation branches. The original `OverworldChunkGenerator` source
was not modified; the hidden legacy types and all non-new-generator types
continue through its original dimension-selection path.

### Stage 2.1 tests and build status

Added `tools/worldgen118/test-world-type-versioning.sh`. It compiles the real
`WorldType.java` with `javac --release 11` (using only small compile-time stubs
for Forge's `Dist`/`OnlyIn` annotations) and verifies:

- `default` version 0/1/2 maps to `DEFAULT_1_1` / `DEFAULT_LEGACY` / `DEFAULT`.
- `amplified` version 0/1/2 maps to `AMPLIFIED_LEGACY` / `AMPLIFIED_LEGACY` /
  `AMPLIFIED`.
- The legacy `generatorName` + `generatorVersion` pairs round-trip through the
  same name lookup/version-resolution logic used by `WorldInfo`.
- The experimental 1.18 entries and both legacy entries are non-creatable.
- Flat, Large Biomes, Amplified, Buffet and Debug IDs remain unchanged.

Result in this environment: **passed**.

A full Gradle build was attempted after the changes:

```text
./gradlew :target_lwjgl_desktop:compileJava --no-daemon
Downloading https://services.gradle.org/distributions/gradle-8.14-all.zip
java.net.UnknownHostException: services.gradle.org
```

This execution environment has no cached Gradle 8.14 distribution and cannot
resolve `services.gradle.org`; therefore desktop, TeaVM JavaScript and WASM-GC
compiles have not been rerun against these final world-type changes here. Run
all three targets and regenerate the WASM-GC bundle in the Codespace before
accepting this migration:

```bash
./gradlew :target_lwjgl_desktop:compileJava --no-daemon
./gradlew :target_teavm_javascript:compileJava --no-daemon
./gradlew :target_teavm_wasm_gc:compileJava --no-daemon
cd target_teavm_wasm_gc
mkdir -p javascript_dist
bash CompileBootstrapJS.sh
cd ..
./gradlew :target_teavm_wasm_gc:makeMainWasmClientBundle --no-daemon
```

The actual new-world, old-save, `level.dat` in-game round-trip, client/server
agreement, terrain seam, and visual acceptance checks still require running the
final build in the Codespace. For the save test, open a pre-Stage-2 default and
amplified world and confirm the loaded generator remains the legacy type; then
create a new Default and Amplified world and confirm version 2 is saved.

## Stage 3 — climate biome provider

### Implementation

Stage 3 adds a surface-only port of the **Minecraft 1.18.0** climate biome
selection path. It does not replace or alter the Stage 2 density/height math.
The implementation is split into:

- `Climate118BiomeSampler`: 1.18.0 climate quantisation (`10000`), parameter
  intervals, six-axis target values plus offset, squared interval-distance
  fitness, the surface `OverworldBiomeBuilder` parameter list, and an exact
  seven-dimensional branch-and-bound nearest-point index. The index is an
  exact R-tree-equivalent search, not a brute-force approximation; a stable
  original-entry ordinal resolves equal-distance ties. The source table
  contains **7,576** surface parameter points and **48** distinct 1.18.0 biome
  ids. Underground-only biome points are omitted.
- `Climate118BiomeProvider`: a 1.14 `BiomeProvider` implementation that
  resolves block positions to `x >> 2`, `z >> 2`, caches each chunk's 4×4
  quart-biome cells, and keeps a bounded 128-chunk LRU for structure/spawn/map
  queries. It implements `getBiome`, bulk `getBiomes` / inherited
  `getBiomeBlock`, `getBiomesInSquare`, `findBiomePosition`,
  `getBiomesToSpawnIn` (the 1.14 stronghold/spawn equivalent), `hasStructure`,
  and `getSurfaceBlocks`. Unresolved ids fall back to `PLAINS`, never null.
- `OverworldDimension` now constructs this provider only on the existing new
  Default/Amplified 1.18 route (and retains the hidden Stage 2 experimental
  route). `Overworld118ChunkGenerator` takes the same
  `Overworld118TerrainSampler` instance from the provider, so the terrain and
  biome provider share the exact continentalness, erosion, ridge/weirdness and
  offset noise objects. The superclass `generateBiomes` continues to call the
  provider's `getBiomeBlock`; decoration and surface/structure lookups use the
  same provider through the existing 1.14 generator hooks.
- Temperature and humidity/vegetation are new named `NormalNoise118` streams.
  Their 1.18.0 parameters are respectively `(-10; 1.5,0,1,0,0,0)` and
  `(-8; 1,1,0,0,0,0)`. Existing terrain channels retain their Stage 2
  instances and seed-derived streams: continentalness `(-9; 1,1,2,2,2,1,1,1,1)`,
  erosion `(-9; 1,1,0,1,1,0)`, and ridge/weirdness `(-7; 1,2,1,0,0,0,0)`.
  Temperature and humidity use the 1.18 names `temperature` and `vegetation`;
  the latter is 1.18's humidity channel. Named positional hashing is the same
  Stage 1 Xoroshiro/MD5 implementation.

### Surface-depth projection

The 1.18.0 `OverworldBiomeBuilder.addSurfaceBiome` emits each surface
parameter point twice, at depth **0** and depth **1**, with the same biome id.
This 1.14 provider omits all underground-only points and pins the target depth
axis to the depth-0 endpoint. Therefore the selection is identical to its
paired depth-1 entry for the 2D surface table. The sampler does **not** compute
a separate numeric surface-depth value from the TerrainShaper; full depth-value
parity and vertical biome volumes remain outside this 2D Stage 3 implementation.

### Final 1.18.0 → 1.14 biome mapping

| 1.18.0 surface biome id | Existing 1.14 biome |
|---|---|
| `plains`, `meadow` | `PLAINS` |
| `sunflower_plains` | `SUNFLOWER_PLAINS` |
| `snowy_plains` | `SNOWY_TUNDRA` |
| `ice_spikes` | `ICE_SPIKES` |
| `forest`, `flower_forest`, `birch_forest`, `dark_forest` | `FOREST`, `FLOWER_FOREST`, `BIRCH_FOREST`, `DARK_FOREST` respectively |
| `old_growth_birch_forest` | `TALL_BIRCH_FOREST` |
| `taiga`, `snowy_taiga` | `TAIGA`, `SNOWY_TAIGA` respectively |
| `old_growth_pine_taiga`, `old_growth_spruce_taiga` | `GIANT_TREE_TAIGA`, `GIANT_SPRUCE_TAIGA` respectively |
| `jungle`, `sparse_jungle`, `bamboo_jungle` | `JUNGLE`, `JUNGLE_EDGE`, `BAMBOO_JUNGLE` respectively |
| `savanna`, `savanna_plateau`, `windswept_savanna` | `SAVANNA`, `SAVANNA_PLATEAU`, `SHATTERED_SAVANNA` respectively |
| `desert` | `DESERT` |
| `badlands`, `eroded_badlands`, `wooded_badlands` | `BADLANDS`, `ERODED_BADLANDS`, `WOODED_BADLANDS_PLATEAU` respectively |
| `swamp` | `SWAMP` |
| `mushroom_fields` | `MUSHROOM_FIELDS` |
| `windswept_hills`, `windswept_gravelly_hills`, `windswept_forest` | `MOUNTAINS`, `GRAVELLY_MOUNTAINS`, `WOODED_MOUNTAINS` respectively |
| `jagged_peaks`, `frozen_peaks`, `snowy_slopes` | `SNOWY_MOUNTAINS` |
| `grove` | `SNOWY_TAIGA_HILLS` |
| `stony_peaks` | `MOUNTAINS` |
| `stony_shore` | `STONE_SHORE` |
| `river`, `frozen_river` | `RIVER`, `FROZEN_RIVER` respectively |
| `beach`, `snowy_beach` | `BEACH`, `SNOWY_BEACH` respectively |
| `warm_ocean`, `lukewarm_ocean`, `deep_lukewarm_ocean` | `WARM_OCEAN`, `LUKEWARM_OCEAN`, `DEEP_LUKEWARM_OCEAN` respectively |
| `ocean`, `deep_ocean` | `OCEAN`, `DEEP_OCEAN` respectively |
| `cold_ocean`, `deep_cold_ocean` | `COLD_OCEAN`, `DEEP_COLD_OCEAN` respectively |
| `frozen_ocean`, `deep_frozen_ocean` | `FROZEN_OCEAN`, `DEEP_FROZEN_OCEAN` respectively |

### Tests and diagnostic results

`bash tools/worldgen118/run-stage3-smoke-test.sh /path/to/client-1.18.0.jar`
compiles the standalone Stage 1–3 sampler/test sources with `javac --release 11`
and runs the regression suite. The latest run passed:

- Stage 1 noise/spline and TerrainShaper source-golden tests.
- Stage 2 terrain column reproducibility, fixed Y=0/256 slides, and
  `makeBase` / `func_222529_a` height interpolation parity.
- 1.18.0 surface-table count: 7,576 points / 48 unique biome ids; eight
  source-derived biome target fixtures; 10,000 indexed lookup results exactly
  equal to a brute-force scan.
- The five climate `NormalNoise` parameter sets against the supplied 1.18.0
  client JAR: **100 comparisons** (five seeds × four coordinates × five
  channels), maximum absolute error **0.0**. Existing JAR parity remains
  passing: 60 direct `NormalNoise` and 35 Perlin/ImprovedNoise blended cases.
- Static mapping coverage verifies every one of the 48 1.18.0 surface ids has
  a switch case and every referenced 1.14 `Biomes` field exists. World-type
  version compatibility tests also pass.
- Three 256×256 climate/height coherence scans (seeds 0, 12345 and 8675309):
  no ocean sample outside the low-continentalness band, no river sample outside
  the 1.18 valley/weirdness band, no snow sample outside the cold temperature
  band, and zero desert samples above Y=200. Mountain samples are inland of
  the near-coast threshold in 99.7%, 99.2% and 100% of cases respectively.

`bash tools/worldgen118/render-stage3-maps.sh [size] [seed,...] [output-dir]`
compiles and renders paired PNGs (biome map + terrain height map). Three
512×512 pairs were successfully generated for seeds 0, 12345 and 8675309 and
visually inspected. A 2048×2048 attempt did not complete within this execution
environment's command window; the renderer accepts 2048 (up to 4096), and the
command is provided for Codespaces.

The 1.18.0 JAR's `OverworldBiomeBuilder` cannot be instantiated headlessly from
the client JAR alone: its constructor fails on missing
`com.mojang.serialization.Codec` (Mojang DFU is an external runtime library).
Consequently, biome-id parity is source-derived: known 1.18.0 table fixtures
plus exact indexed-vs-brute comparison, not a direct `MultiNoiseBiomeSource`
execution against the JAR. The normal-noise objects themselves were compared
against the JAR directly as stated above.

The 1,000-chunk JVM core microbenchmark measured **0.865 ms/chunk** for the
Stage 2 5×5 density-column baseline and **1.004 ms/chunk** with the additional
16 climate cells, an added **0.138 ms/chunk** (**16.0%**) in this run. This is a
sampler-core benchmark, not full chunk generation; no browser/WASM or complete
server chunk-time measurement was available. The 128-entry chunk LRU avoids
recomputing all 16 biome samples while callers remain within the cached region.

### Build and in-game acceptance status

A desktop Gradle build was attempted. The wrapper failed before project
configuration/compilation while downloading Gradle 8.14:

```text
Downloading https://services.gradle.org/distributions/gradle-8.14-all.zip
java.net.UnknownHostException: services.gradle.org
```

The same wrapper distribution is needed for the TeaVM JavaScript and WASM-GC
tasks, so none of the three game targets has been compiled against Stage 3 in
this offline environment. In Codespaces run:

```bash
./gradlew :target_lwjgl_desktop:compileJava --no-daemon
./gradlew :target_teavm_javascript:compileJava --no-daemon
./gradlew :target_teavm_wasm_gc:compileJava --no-daemon
cd target_teavm_wasm_gc
bash CompileBootstrapJS.sh
cd ..
./gradlew :target_teavm_wasm_gc:makeMainWasmClientBundle --no-daemon
```

No in-game Stage 3 acceptance has been performed here. Still to verify in the
Codespace: new Default and Amplified worlds; 5,000+ block travel and reload
reproducibility; old Default/Amplified save loading and no terrain seams;
spawn on valid land; villages, temples and strongholds; `/locate`, maps and mob
spawning; and actual browser chunk-generation timing. The legacy world-type
routing and other world types are source-checked: `DEFAULT_LEGACY` and
`AMPLIFIED_LEGACY` remain outside the 1.18 branch, while Large Biomes, Flat,
Buffet and Debug keep their existing branches. That source check does not
replace in-game regression testing.

### Stage 4 handoff

Continue on `Overworld118TerrainSampler` / `Overworld118ChunkGenerator` for
noise caves, aquifers and ore veins. Do not change the terrain sampler's Stage
2 noise streams or cell grid without new JAR parity fixtures. Keep the 0–255
build range, sea level 63, bottom bedrock, existing block palette and 1.14
chunk/save/network formats. Surface rules can follow once the climate provider
and Stage 2 terrain are accepted in the WASM-GC client.

## Stage 3 verification update — 2026-12-09

This update supersedes the historical Stage 3 build/runtime-pending statements
above. In the user's Codespaces workspace, after extracting the Stage 3 patch:

- `tools/worldgen118/run-stage3-smoke-test.sh` passed. The run reported passing
  Stage 1 noise/spline and terrain-shaper golden tests, Stage 2 terrain
  reproducibility and interpolation tests, the 7,576-point / 48-biome Stage 3
  table checks, 10,000 indexed-vs-brute lookup matches, climate-envelope checks
  for seeds 0, 12345 and 8675309, mapping coverage, and world-type versioning.
- The user forced and successfully executed `:target_lwjgl_desktop:compileJava`,
  `:target_teavm_javascript:compileJava`, and
  `:target_teavm_wasm_gc:compileJava` with `--rerun-tasks`.
- `CompileBootstrapJS.sh` and
  `:target_teavm_wasm_gc:makeMainWasmClientBundle --rerun-tasks` completed
  successfully.
- The WASM-GC client was served through the live Codespaces HTTP server on
  port 8011 (not the offline-download HTML). The browser loaded 12,161 assets,
  started the integrated server, and entered the world. The user reported the
  in-game check was all good.

The log included non-fatal missing music resources and a worker fetch error for
`null/en_us.json`; neither prevented world startup. Startup also showed initial
integrated-server tick delays during world loading. A quantified long-distance
reproducibility/old-save/structure acceptance matrix was not supplied, so those
specific checks are not claimed here. Stage 3 was accepted by the user for the
purpose of proceeding to Stage 3.5.

## Stage 3.5 — independent river field and wet shoreline shading

### Clean-room boundary

This implementation is independently designed from the behaviour requirements
in the task. No Streams Reflowing jar, source, data, texture, or decompilation
was obtained, read, analysed, or copied.

### Part A — river/lake generation

New source:

- `src/main/java/net/minecraft/world/gen/v118/RiverConfig118.java`
- `src/main/java/net/minecraft/world/gen/v118/RiverField118.java`

Modified source:

- `src/main/java/net/minecraft/world/gen/v118/Overworld118TerrainSampler.java`
- `src/main/java/net/minecraft/world/gen/v118/TerrainShaper118.java`
- `src/main/java/net/minecraft/world/gen/Overworld118ChunkGenerator.java`
- `src/main/java/net/minecraft/world/biome/provider/Climate118BiomeProvider.java`

The river field is a deterministic function of the world seed and absolute
X/Z. It uses its own named, positional-seeded low-frequency warp, centreline,
width and basin-mask noise streams; it does not modify Stage 2 terrain noise
streams or the Stage 3 climate table. A finite-difference gradient projects
columns towards a warped zero-contour centreline. Width varies with a separate
noise signal and widens towards lower continentalness. River water height is
sampled at the projected centre, quantised to a whole block and blended towards
the fixed sea-level floor (63) near the coast, so the level is approximately
constant across a channel cross-section and tends downhill with the underlying
macro terrain.

`sampleRiverMacroData` reuses the Stage 2 offset, continentalness, erosion,
ridge and terrain-shaper instances. Its scratch `TerrainShaper118.Point` is
reused per thread. The 1.18 generator samples a 5x5 set of river-field corners
for each chunk, reuses those values for density carving, surface work and
river-bank decoration, and bilinearly interpolates for per-column decisions.
The density column is blended towards a smooth cosine-profile bed and sloped
bank. River and lake water is placed as ordinary 1.14 source water; quantised
neighbour-level drops can receive scheduled falling-water columns. The
implementation does not create custom water physics or a persistent artificial
current.

Lakes use an independent broad mask and a deterministic 512-block level tile.
The mask fades at tile edges and the tile's macro terrain height is used as a
stable local-level proxy. It is **not** a geometric lowest-rim solve. The field
is independent of chunk generation order and does not run a global drainage or
watershed simulation.

Surface work is confined to `Overworld118ChunkGenerator`: natural river beds
use sand/gravel/clay variation; low banks can use sand, gravel, coarse dirt and
podzol; chunk-local deterministic decoration attempts place sugar cane, lily
pads, seagrass/kelp, grass, ferns and flowers. Surface water and vegetation are
skipped in chunks with structure starts or structure references. The density
carve currently occurs earlier than structure placement and is not clipped to
exact structure-piece bounding boxes; this remains a structure-interaction risk.

The Stage 3 provider shares the same `RiverField118` instance with the 1.18
chunk generator. Its 2D quart biome cache overrides qualifying non-ocean,
non-beach land columns with `RIVER` or `FROZEN_RIVER` according to the mapped
biome temperature. Ocean and beach selection remain unchanged.

### Part A configuration

All Stage 3.5 tuning constants are grouped in `RiverConfig118`. The master
`RIVERS_ENABLED` flag defaults to `true`; setting it to `false` bypasses river
field carving, water/surface placement, river biome override and decoration,
leaving the Stage 3 generation path in place. The config includes river base
and coast width, width variation, bank width/rise, bed depth, centre projection,
warp and octave scales, water inset/level clamps, biome/surface thresholds,
lake mask/level tile/edge fade/bed depth, waterfall drop/frequency, bank/bed
material odds and decoration attempts/chances.

### Part B — wet shoreline shading

Modified source:

- `src/main/java/net/minecraft/client/renderer/chunk/ChunkRenderCache.java`
- `src/main/java/net/minecraft/client/renderer/BlockModelRenderer.java`
- `src/main/java/net/minecraft/client/renderer/WorldRenderer.java`
- `src/main/java/net/minecraft/client/GameSettings.java`
- `src/main/java/net/minecraft/client/settings/AbstractOption.java`
- `src/main/java/net/minecraft/client/gui/screen/VideoSettingsScreen.java`
- `desktopRuntime/resources/assets/minecraft/lang/en_us.json`

The chunk render cache lazily builds a 20x20x20 water mask around each 16x16x16
compiled section. It builds an eligibility mask for the section and dilates from
source/flowing `Blocks.WATER` cells into the Chebyshev distance-1 and distance-2
rings. Face rendering then performs a single cached block-distance lookup; it
does not scan neighbours per face. Only sand/red sand, gravel, dirt, coarse
dirt, podzol, clay, grass block and mycelium are eligible. Waterlogged blocks
are not treated as water. The renderer multiplies the existing vertex RGB
values after biome tint and ambient/directional shading, preserving the
underlying tint and light. Default multipliers are 0.70 at distance 1 and 0.85
at distance 2; distance 3 and beyond are unchanged.

The `wetShorelineShading` Video Settings option defaults to on, is persisted in
the existing options file, and reloads chunk renderers when toggled. Water-to-
non-water / non-water-to-water block transitions request a two-block render
invalidation; water-to-water level changes keep the one-block vanilla
invalidation radius to reduce rebuild churn. The current implementation uses a
per-block distance for all faces (not face-neighbour averaging), and no
separate throttle has yet been measured for rapid flowing-water shore updates.

### Stage 3.5 diagnostics and acceptance status

Added tools:

- `tools/worldgen118/RiverField118DeterminismTest.java`
- `tools/worldgen118/River118SamplerBenchmark.java`
- `tools/worldgen118/run-stage35-field-tests.sh`
- `tools/worldgen118/render-stage35-maps.sh`
- `tools/worldgen118/Climate118HeadlessMap.java` now writes a separate
  hydrology overlay PNG alongside biome/height maps.

The determinism test visits a 5x5 chunk-coordinate footprint in forward and
reverse order, uses separate sampler instances, and compares each absolute
4-block sample exactly. It also checks finite field values, configured widths,
strength ranges, quantised water levels and lake-level consistency inside a
512-block tile. **This is a field-sample test, not a full generated-block chunk
order test.** The sampler benchmark measures the 25 river samples and 33-value
density-column carving core; it is not a full chunk-generation or render
benchmark. The map renderer overlays river/lake field strength; it is not an
actual post-generation water/leak simulation.

These Stage 3.5 diagnostics have been added but have **not yet been run** in the
user's final Codespaces tree. They could not be executed in the current
reconstruction environment because it does not contain the Stage 2 helper
classes/actual compiled desktop target output (`target_lwjgl_desktop/build/classes/java/main`).
No Stage 3.5 Gradle target build, full 5x5 block-generation order comparison,
automated water-leak scan, generated PNG visual inspection, browser performance
measurement, or in-game Stage 3.5 acceptance is claimed at this point.

Run in Codespaces after applying the Stage 3.5 patch:

```bash
cd /workspaces/eaglercraft-1.14-workspace
./gradlew :target_lwjgl_desktop:compileJava --no-daemon --rerun-tasks
bash tools/worldgen118/run-stage35-field-tests.sh 200 12345
bash tools/worldgen118/render-stage35-maps.sh 1024 0,12345,8675309
./gradlew :target_teavm_javascript:compileJava --no-daemon --rerun-tasks
./gradlew :target_teavm_wasm_gc:compileJava --no-daemon --rerun-tasks
cd target_teavm_wasm_gc
bash CompileBootstrapJS.sh
cd ..
./gradlew :target_teavm_wasm_gc:makeMainWasmClientBundle --no-daemon --rerun-tasks
```

Then serve the live build (do not use the offline-download HTML):

```bash
python3 -m http.server 8011 --directory target_teavm_wasm_gc/javascript
```

The Codespaces Ports tab should continue to expose port 8011. Test river travel,
meanders, coast widening, waterfalls and lakes; inspect banks and vegetation;
check boats, mobs, structure placement and water leaks; test old saves and
non-1.18 world types; place/remove water near eligible blocks and verify
cross-section/chunk-border shading updates; toggle `Wet Shoreline Shading` off
and confirm vanilla colours return after the renderer reload. Compare generated
chunk times and render rebuild/FPS before and after. The requested ~15% chunk
and ~10% rebuild budgets remain **unmeasured**.

### Known limitations and explicit non-goals

- There is no real current that carries boats, items or mobs along the full
  river; only vanilla falling-water ticks are scheduled at detected steps.
- There is no global watershed guarantee that every channel reaches the sea or
  a larger river. This is a deterministic local noise field, not a drainage
  network simulation.
- Lakes use a tiled macro-height proxy rather than a true lowest-rim solve.
- Bank containment is not yet mathematically guaranteed for every terrain
  column; a full leak/berm scan is outstanding.
- Structure surface water/decoration is skipped around structure starts and
  references, but density carving is not yet clipped to exact structure-piece
  boxes.
- Wet shading is per-block, not face-neighbour averaged. Its rapid-flow
  rebuild overhead still needs measurement.
- 1.14 has no mud, mangroves, moss or other newer shoreline materials; no new
  blocks, fluids, chunk IDs, network formats or save formats are introduced.
- The renderer change is client-only. All of its behaviour still needs testing
  in the live WASM-GC browser client and on desktop.


### First Codespaces compile attempt — correction issued 2026-12-09

The first Stage 3.5 full-client compile found four errors in
`Overworld118ChunkGenerator.java`: the new `IChunk` parameter types were used
without importing `net.minecraft.world.chunk.IChunk`. The source file in the
Stage 3.5 compile-hotfix archive now includes that import. The later missing
`Overworld118TerrainSampler`, `RiverField118`, and `Climate118BiomeSampler`
errors from the diagnostic scripts were cascading: the preceding `--rerun-tasks`
compile failed and did not leave the required compiled classes in the desktop
output directory. The scripts now check for those class files and stop with an
actionable message instead of emitting a long secondary javac error list.

The import correction has been source-inspected against the workspace's
`net.minecraft.world.chunk.IChunk` declaration. It has **not** yet been verified
by a successful Gradle target compile. Re-run desktop compilation first; only
run the field tests/maps after it succeeds. TeaVM builds remain pending until
desktop compilation passes.
