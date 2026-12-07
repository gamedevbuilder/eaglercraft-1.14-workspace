# River network status

The initial river-network milestone is implemented behind
`RiverConfig.ENABLE_HYDROLOGY`. It samples the existing overworld height
function on a world-aligned 32-block grid, chooses deterministic candidate
headwaters, follows descending terrain with bounded local depression escapes,
and merges routes using integer drainage accumulation. Results are grouped in
512-block regions and held in a bounded eight-region LRU cache.

## Configuration

The constants are in
[`RiverConfig.java`](../src/main/java/net/minecraft/world/gen/river/RiverConfig.java).
The main tuning values are:

- `ENABLE_HYDROLOGY` (default `false`): enable route computation and bypass
  vanilla river-biome mixing. Keep false to restore current vanilla behavior.
- `REGION_SIZE_BLOCKS`: 512-block cache regions.
- `COARSE_CELL_SIZE`: 32-block terrain samples.
- `SOURCE_SPACING_CELLS`: headwater candidate spacing (256 blocks).
- `MAX_ROUTE_STEPS`: 16 coarse steps of bounded source influence.
- `REGION_CACHE_SIZE`: eight cached networks.
- `DEBUG_DUMP`: log the ASCII map for each newly built region.
- `DEBUG_SELF_CHECK`: build the east-adjacent region once and compare seam
  routes and accumulation.
- `DEBUG_TIMINGS`: log sample count and height-sampling time for cold regions.

The sampler memoizes requested grid heights inside each region and only samples
eligible source neighborhoods and route neighborhoods. Source hashes and route
tie-breaking are based on absolute coordinates and the world seed, so cache
order does not affect the results.

## Debug map

For development, enable `ENABLE_HYDROLOGY` and `DEBUG_DUMP`, then generate
overworld chunks. Each map shows a region's interior between `+---+` borders:
`S` denotes a source, `M` a sea-level mouth, the first digit in other river
cells is a flow-direction code (`0` west, `1` northwest, `2` north, `3`
northeast, `4` east, `5` southeast, `6` south, `7` southwest), and the second
is the accumulation class (1-9). `DEBUG_SELF_CHECK` reports the number of
discrepancies between adjacent regions; zero is required for a passing border
check.

This milestone only computes and visualizes the network. It does not carve
channels or place river water, so keep `ENABLE_HYDROLOGY` disabled for normal
play until the carving milestone is complete.

## Known limitations

Depression routing uses a small bounded minimax escape search rather than a
full-world priority flood. Closed sinks and routes exceeding the configured
step limit may terminate inland. River widths/styles, terrain carving,
biome-specific appearance, and flow visuals are not implemented yet.

The cold desktop-JVM sample was 99.9 ms for 45 height queries in one padded
region at 32-block spacing (seed `123456789`). This is not a WASM-GC benchmark;
the runtime timing log should be used to record the WASM measurement before
raising the sampling budget.

The Java sources compile for both desktop and WASM-GC. Full `generateWasmGC`
generation could not be verified in this environment: the Gradle daemon
disappeared twice, and a single-worker 1.5 GB heap retry ran out of Java heap
during TeaVM generation. The region's coarse arrays are the current O(1)
spatial lookup; chunk-sized segment buckets will be added with centerline
geometry.
