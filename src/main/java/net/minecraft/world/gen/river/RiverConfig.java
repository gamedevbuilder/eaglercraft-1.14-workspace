package net.minecraft.world.gen.river;

public final class RiverConfig {
    public static final boolean ENABLE_HYDROLOGY = false;
    public static final boolean DEBUG_DUMP = false;
    public static final boolean DEBUG_SELF_CHECK = false;
    public static final boolean DEBUG_TIMINGS = true;

    public static final int REGION_SIZE_BLOCKS = 512; // Shared world-aligned cache and routing region.
    public static final int COARSE_CELL_SIZE = 32; // Height sampling and routing resolution, in blocks.
    public static final int SOURCE_SPACING_CELLS = 8; // Fixed source lattice spacing, in coarse cells.
    public static final int MAX_ROUTE_STEPS = 16; // Bounded upstream influence and per-source route length.
    public static final int SOURCE_RELIEF_RADIUS_CELLS = 2; // Relief sample radius around each candidate source.
    public static final int SOURCE_SELECTION_DENOMINATOR = 4; // Deterministic thinning of eligible source cells.
    public static final int BASIN_WINDOW_RADIUS_CELLS = 2; // Local depression-fill search radius.
    public static final int SOURCE_DRAINAGE_WEIGHT = SOURCE_SPACING_CELLS * SOURCE_SPACING_CELLS; // Fixed-point units per source.
    public static final int REGION_CACHE_SIZE = 8; // Maximum retained region networks.
    public static final int SEA_LEVEL = 63; // Overworld sea level used for mouth detection.
    public static final int MIN_SOURCE_HEIGHT = SEA_LEVEL + 24; // Minimum headwater elevation.
    public static final int MIN_SOURCE_RELIEF = 12; // Minimum relief across source probes, in blocks.

    private RiverConfig() {
    }
}
