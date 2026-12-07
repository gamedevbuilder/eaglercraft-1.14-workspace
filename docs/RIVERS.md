# River network status

The river network and smoothed centreline geometry are implemented behind
`RiverConfig.ENABLE_HYDROLOGY`. It samples the existing overworld height
function on a world-aligned 64-block grid, chooses deterministic candidate
headwaters, follows descending terrain, and escapes nearby closed depressions
through deterministic minimax spill paths. A sink with no lower spill outlet in
the configured window is explicitly marked as a lake. Coarse flow edges are
smoothed into deterministic 16-block segments. The current milestone does not
carve terrain or place blocks.

## Configuration and determinism

The constants are in
[`RiverConfig.java`](../src/main/java/net/minecraft/world/gen/river/RiverConfig.java).
The main routing values are:

- `ENABLE_HYDROLOGY` (default `false`): enable route computation and bypass
  vanilla river-biome mixing. Keep false to preserve current behavior.
- `REGION_SIZE_BLOCKS`: 512-block cache regions.
- `COARSE_CELL_SIZE`: 64-block terrain samples.
- `SOURCE_SPACING_CELLS`: headwater candidate spacing (256 blocks).
- `MAX_UPSTREAM_SOURCE_DISTANCE_CELLS`: six-cell (384-block) source influence
  used for accumulation and width consistency.
- `MAX_ROUTE_SAFETY_STEPS`: 1,024 route steps (65,536 blocks of cardinal
  displacement; up to about 92,682 blocks of diagonal polyline length); a hit
  is marked, warned, and counted as unresolved.
- `BASIN_WINDOW_RADIUS_CELLS`: two cells for deterministic minimax spill
  search; a sink with no lower outlet becomes an explicit lake terminal.
- `REGION_CACHE_SIZE`: eight cached networks.
- `DEBUG_DUMP`: log the ASCII map for each newly built region.
- `DEBUG_SELF_CHECK`: build the east- and north-adjacent regions once and
  compare seam accumulation, direction, source, mouth, lake, and safety-cap
  values in both directions; also run the chunk spatial-index query self-test.
- `DEBUG_TIMINGS`: log unique coarse sample count and height-sampling time for
  cold regions.

Source lattice points, route ties, and spill windows use absolute coordinates
and deterministic ordering. Accumulation uses fixed integer weights and the
same selected source set on both sides of the one-cell seam-check band. The
384-block upstream accumulation radius is an intentional approximation:
drainage from sources farther upstream is omitted, so very large rivers may be
underestimated. A trial doubling that radius did not increase maximum
accumulation on the three tested seeds, so the 384-block setting was retained.
Smoothed segments use a continuous piecewise-linear width curve with
source-contribution anchors of 4 blocks for one source, 12 blocks for two, and
20 blocks for four. Depth anchors are 2, 3, and 5 blocks. This deliberately
uses the sparse source-contribution count as a broad width proxy: stage 0
observed at most two contributing sources in the sampled area. Segment width
and depth interpolate along each coarse reach. Downstream routes can continue
for up to 1,024 coarse steps, independently of this accumulation radius.

Closed sinks use a deterministic minimax spill search in a two-cell (128-block)
window. The lowest reachable lower outlet in that window is followed; if none
exists within the window, the sink is explicitly labeled as a lake. This is a
bounded local-lake approximation, not a global hydrology solver, so it cannot
promise to discover an outlet beyond the configured search distance.

`RiverNetwork` exposes smoothed `RiverSegment`s through a chunk-bucketed
`RiverSpatialIndex`. Each segment stores endpoints, tangent, interpolated
accumulation/width/depth, flow direction, curvature sign, and an unassigned
style id. Queries first select nearby buckets and then return only segments
intersecting the chunk rectangle expanded by the configured margin. The index
has an exact-query self-test.

## Biome behavior

River columns retain the biome selected by the normal overworld biome provider.
This keeps terrain decoration, grass and foliage tint, and mob spawning tied to
the underlying biome. Water uses that biome's water color. Vanilla `RIVER`
biome assignment is not applied to carved columns; the vanilla river biome
remains registered and is still used in fallback mode. The new network does not
yet carve columns.

## Debug map and checks

For development, enable `ENABLE_HYDROLOGY`, `DEBUG_DUMP`, and optionally
`DEBUG_SELF_CHECK`, then generate overworld chunks. The ASCII map is bounded by
region-border lines. `S` marks a source, `M` a sea-level mouth, `L` a lake
terminal, and `!` a safety-cap endpoint. Other river cells show a flow digit
(`0` west, `1` northwest, `2` north, `3` northeast, `4` east, `5` southeast,
`6` south, `7` southwest) followed by accumulation class 1-9. A summary reports
sources, routes, confluences, mouths, lakes, and unresolved endpoints. A
passing route check requires zero unresolved endpoints; horizontal and
vertical adjacent-region checks and the chunk spatial-index self-test must also
pass.

## Measurements and limitations

Stage 0 tested 16 adjacent regions (4,194,304 blocks) on each of seeds `123`,
`987654321`, and `-2039182322`. All reported **zero unresolved endpoints**.
The 72 horizontal/vertical neighboring-region comparisons reported **zero
mismatches**, and the exact segment-index test passed. The widest accumulation
before Stage 1 width mapping was 1, 2, and 2 source contributions respectively.
Lake rates were **0.48**, **0.00**, and **0.95** per 1,000x1,000 blocks
respectively.

Stage 1 reran those 72 seams against smoothed segment geometry, including
positions/tangents/width/depth/accumulation and exact flow/curvature/style
values. All seams had **zero mismatches**. Measured segment widths were 4-4,
4-12, and 4-12 blocks across the three seeds, with maximum depths of 2, 3,
and 3 blocks; 12-block large-river reaches appeared on the two seeds with
two-source confluences. The 16-region geometry builds created 162, 374, and
928 segment instances respectively, including repeated overlap between
neighboring region networks. A geometry-check run's cold region maximum was
**244.84 ms**; full end-to-end chunk time remains unmeasured.

On 15 isolated region-cache-cold builds (five regions per seed), height
sampling averaged **55.80 ms** and **53.8 coarse samples** per region; total
region construction averaged **57.98 ms**, maximum **199.30 ms**. With the new
32,768-entry absolute-coordinate terrain-height LRU reused across contiguous
regions, 48 builds averaged **18.08 ms** and needed **14.85 new samples** per
region, with a **139.20 ms** maximum. This cache is bounded per generator and
does not affect routing decisions. These measurements are desktop JVM results;
at 2-3x, the isolated average projects to **116-174 ms**, while the maximum
projects to **598 ms**. The previously recorded historical independent-cache
measurement (70.2 samples, 45.72 ms sampling, 47.70 ms total average, 270 ms
maximum) used a different harness/configuration and is retained in
[`RIVER_OVERHAUL_PLAN.md`](RIVER_OVERHAUL_PLAN.md) for comparison.

`generateWasmGC` was retried with `--no-daemon --max-workers=1` and
`-Dorg.gradle.jvmargs='-Xms256m -Xmx1500m'`. TeaVM failed after about eight
minutes with `OutOfMemoryError: Java heap space`; successful WASM-GC generation
needs a machine with more memory. No code workaround was added.

When enabled, region construction is synchronous in overworld surface
generation (a chunk-generation worker, not a render callback). A cold region
can add up to **199.30 ms** in the isolated benchmark; in the adjacent-region
benchmark the maximum added time was **139.20 ms**. Full end-to-end chunk time
was not measured. The shared terrain LRU reduces typical adjacent-region cost,
but before carving depends on these networks, region preparation still needs
to be pre-warmed on chunk workers or split into bounded work units.
