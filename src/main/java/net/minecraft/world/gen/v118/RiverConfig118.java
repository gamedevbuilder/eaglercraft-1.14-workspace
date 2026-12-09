package net.minecraft.world.gen.v118;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

/** All Stage 3.5 river and wet-shore presentation tuning in one place. */
public final class RiverConfig118 {
    private RiverConfig118() {}

    /** Set false to make Default/Amplified 1.18 generation byte-for-byte Stage 3 again. */
    public static volatile boolean RIVERS_ENABLED = true;

    // River network: widths are half-widths in blocks; bank width is the outer transition.
    public static final double RIVER_BASE_HALF_WIDTH = 4.0D;
    public static final double RIVER_COAST_HALF_WIDTH_BONUS = 5.0D;
    public static final double RIVER_WIDTH_VARIATION = 1.5D;
    public static final double RIVER_BANK_WIDTH = 4.0D;
    public static final double RIVER_BED_DEPTH = 4.0D;
    public static final double RIVER_BANK_RISE = 3.0D;
    public static final double RIVER_WATER_INSET = 7.0D;
    public static final double RIVER_BIOME_STRENGTH = 0.88D;
    public static final double RIVER_SURFACE_STRENGTH = 0.88D;
    public static final double RIVER_CORE_WIDTH_FACTOR = 0.82D;
    public static final double RIVER_BANK_MATERIAL_STRENGTH = 0.20D;
    public static final double RIVER_ADJACENT_STRENGTH = 0.75D;
    public static final double RIVER_MIN_HALF_WIDTH = 3.0D;
    public static final double RIVER_MAX_HALF_WIDTH = 12.0D;
    public static final double RIVER_MAX_CENTRE_PROJECTION = 160.0D;
    public static final double RIVER_COAST_CONTINENTALNESS_LOW = -0.45D;
    public static final double RIVER_COAST_CONTINENTALNESS_HIGH = 0.18D;
    public static final double RIVER_MIN_SURFACE = 63.0D;
    public static final double RIVER_MAX_SURFACE = 240.0D;

    // Independent, named-seed 2D field scales. These are deliberately separate
    // from all Stage 2/3 terrain and climate noise streams.
    public static final double RIVER_WARP_AMPLITUDE = 112.0D;
    public static final double RIVER_GRADIENT_STEP = 8.0D;
    public static final double RIVER_FALLBACK_DISTANCE_SCALE = 112.0D;
    public static final int RIVER_WARP_FIRST_OCTAVE = -11;
    public static final int RIVER_CENTRE_FIRST_OCTAVE = -8;
    public static final int RIVER_WIDTH_FIRST_OCTAVE = -9;


    // Basin masks create broad, irregular lowland lakes; they overlap rivers naturally.
    public static final double LAKE_MASK_LOW = 0.38D;
    public static final double LAKE_MASK_HIGH = 0.58D;
    public static final int LAKE_NOISE_FIRST_OCTAVE = -9;
    public static final int LAKE_LEVEL_CELL_SIZE = 512;
    public static final int LAKE_EDGE_FADE_START = 20;
    public static final int LAKE_EDGE_FADE_END = 72;
    public static final double LAKE_BED_DEPTH = 4.0D;
    public static final double LAKE_WATER_INSET = 2.0D;
    public static final double LAKE_MIN_SURFACE = 63.0D;
    public static final double LAKE_MAX_SURFACE = 220.0D;
    public static final double LAKE_HIGH_TERRAIN_FADE_START = 150.0D;
    public static final double LAKE_HIGH_TERRAIN_FADE_END = 205.0D;
    public static final double LAKE_SURFACE_STRENGTH = 0.62D;
    public static final double RIVER_DECORATION_MIN_STRENGTH = 0.25D;
    public static final double LAKE_DECORATION_MIN_STRENGTH = 0.55D;

    // Waterfall threshold/frequency; modulus 1 means every qualifying drop.
    public static final int WATERFALL_MIN_DROP = 2;
    public static final int WATERFALL_FREQUENCY_MODULUS = 1;

    // Material variation probabilities are 1-in-N coordinate-hash rolls.
    public static final int RIVER_BANK_GRAVEL_MODULUS = 13;
    public static final int RIVER_BANK_COARSE_DIRT_MODULUS = 9;
    public static final int RIVER_BANK_PODZOL_MODULUS = 7;
    public static final int RIVER_BED_CLAY_MODULUS = 11;
    public static final int LAKE_BED_CLAY_MODULUS = 7;
    public static final int RIVER_BED_GRAVEL_MODULUS = 3;

    // Decorative attempts are deterministic and chunk-local.
    public static final int BANK_DECORATION_ATTEMPTS = 28;
    public static final int SUGARCANE_CHANCE = 5;
    public static final int BANK_GRASS_CHANCE = 3;
    public static final int BANK_FLOWER_CHANCE = 11;
    public static final int LILY_PAD_CHANCE = 4;
    public static final int AQUATIC_PLANT_CHANCE = 3;

    // Wet shoreline renderer. Water source and flowing states share Blocks.WATER in 1.14.
    public static final float WET_DISTANCE_1_MULTIPLIER = 0.70F;
    public static final float WET_DISTANCE_2_MULTIPLIER = 0.85F;

    public static boolean isWetEligible(Block block) {
        return block == Blocks.SAND || block == Blocks.RED_SAND || block == Blocks.GRAVEL
                || block == Blocks.DIRT || block == Blocks.COARSE_DIRT || block == Blocks.PODZOL
                || block == Blocks.CLAY || block == Blocks.GRASS_BLOCK || block == Blocks.MYCELIUM;
    }

    public static double clamp(double value, double min, double max) {
        return value < min ? min : value > max ? max : value;
    }

    public static double smoothstep(double edge0, double edge1, double value) {
        if (edge0 == edge1) return value < edge0 ? 0.0D : 1.0D;
        double t = clamp((value - edge0) / (edge1 - edge0), 0.0D, 1.0D);
        return t * t * (3.0D - 2.0D * t);
    }

    /** Stable integer hash used for decoration choices; no shared Random state. */
    public static long coordinateHash(long seed, int x, int z) {
        long value = seed ^ ((long)x * 0x9E3779B97F4A7C15L) ^ ((long)z * 0xC2B2AE3D27D4EB4FL);
        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
