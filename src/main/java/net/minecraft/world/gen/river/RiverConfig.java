package net.minecraft.world.gen.river;

public final class RiverConfig {
    public static final boolean ENABLE_HYDROLOGY = false;
    public static final boolean DEBUG_DUMP = false;
    public static final boolean DEBUG_SELF_CHECK = false;
    public static final boolean DEBUG_TIMINGS = true;

    public static final int REGION_SIZE_BLOCKS = 512; // Shared world-aligned cache and routing region.
    public static final int COARSE_CELL_SIZE = 64; // Height sampling and routing resolution, in blocks.
    public static final int SOURCE_SPACING_CELLS = 4; // Fixed source lattice spacing, in coarse cells.
    public static final int MAX_UPSTREAM_SOURCE_DISTANCE_CELLS = 6; // Bounded 384-block accumulation radius.
    public static final int MAX_ROUTE_SAFETY_STEPS = 1024; // 65,536 cardinal blocks; diagonals are up to 92,682 blocks.
    public static final int SOURCE_RELIEF_RADIUS_CELLS = 2; // Relief sample radius around each candidate source.
    public static final int SOURCE_SELECTION_DENOMINATOR = 2; // Deterministic thinning of eligible source cells.
    public static final int BASIN_WINDOW_RADIUS_CELLS = 2; // Fixed spill search radius; bounded lake definition.
    public static final int SPATIAL_INDEX_MARGIN_BLOCKS = 32; // Segment query margin around each chunk.
    public static final int SOURCE_DRAINAGE_WEIGHT = SOURCE_SPACING_CELLS * SOURCE_SPACING_CELLS; // Fixed-point units per source.
    public static final int REGION_CACHE_SIZE = 8; // Maximum retained region networks.
    public static final int TERRAIN_CACHE_SIZE = 32768; // Bounded absolute-coordinate terrain-height LRU.
    public static final int CENTRELINE_SAMPLE_SPACING_BLOCKS = 16; // Subdivide smoothed route edges.
    public static final int MEANDER_NOISE_SPACING_CELLS = 4; // Smooth world-aligned lateral noise scale.
    public static final int MAX_MEANDER_BLOCKS = 8; // Maximum gentle-terrain lateral offset.
    public static final int BANK_WIDTH_BASE_BLOCKS = 3; // Bank width before river-size scaling.
    public static final int FLOODPLAIN_MIN_WIDTH_BLOCKS = 12; // Floodplains only for wider channels.
    public static final int MAX_CARVE_DEPTH_BLOCKS = 5; // Keep the channel bed above the world floor.
    public static final int MIN_CARVE_FLOOR_Y = 1; // Never alter bedrock or cut to the void.
    public static final int SEA_LEVEL = 63; // Overworld sea level used for mouth detection.
    public static final int MIN_SOURCE_HEIGHT = SEA_LEVEL + 12; // Minimum headwater elevation.
    public static final int MIN_SOURCE_RELIEF = 8; // Minimum relief across source probes, in blocks.

    private RiverConfig() {
    }
}
