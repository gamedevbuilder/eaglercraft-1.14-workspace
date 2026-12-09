package net.minecraft.world.gen.v118;

import java.util.HashMap;
import java.util.Map;

/**
 * Checks that the Stage 3.5 field is a pure function of seed and absolute X/Z.
 * It visits a 5x5 chunk footprint in forward and reverse order using separate
 * sampler instances, then compares every shared 4-block sample exactly.
 * This tests field determinism/seams, not full generated chunk block equality.
 */
public final class RiverField118DeterminismTest {
    private static final int CHUNK_RADIUS = 2;
    private static final int GRID_SIZE = 5;

    public static void main(String[] args) {
        long[] seeds = {0L, 12345L, 8675309L, -987654321L};
        for (long seed : seeds) runSeed(seed);
        System.out.println("PASS: RiverField118 5x5 order-independence, seam samples and finite ranges");
    }

    private static void runSeed(long seed) {
        Map<Long, double[]> forward = sampleFootprint(seed, false);
        Map<Long, double[]> reverse = sampleFootprint(seed, true);
        if (forward.size() != reverse.size()) {
            throw new AssertionError("sample count changed for seed " + seed);
        }
        for (Map.Entry<Long, double[]> entry : forward.entrySet()) {
            double[] other = reverse.get(entry.getKey());
            if (other == null) throw new AssertionError("missing reverse sample for seed " + seed);
            double[] expected = entry.getValue();
            for (int i = 0; i < RiverField118.OUTPUT_SIZE; ++i) {
                if (Double.doubleToLongBits(expected[i]) != Double.doubleToLongBits(other[i])) {
                    throw new AssertionError("order-dependent field value seed=" + seed
                            + " key=" + entry.getKey() + " field=" + i
                            + " expected=" + expected[i] + " actual=" + other[i]);
                }
            }
        }
    }

    private static Map<Long, double[]> sampleFootprint(long seed, boolean reverse) {
        Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(seed, false);
        RiverField118 field = new RiverField118(seed, terrain);
        Map<Long, double[]> samples = new HashMap<Long, double[]>();
        Map<Long, Double> lakeLevels = new HashMap<Long, Double>();
        double[] scratch = new double[RiverField118.OUTPUT_SIZE];
        for (int cz = 0; cz < GRID_SIZE; ++cz) {
            int chunkZ = reverse ? CHUNK_RADIUS - cz : cz - CHUNK_RADIUS;
            for (int cx = 0; cx < GRID_SIZE; ++cx) {
                int chunkX = reverse ? CHUNK_RADIUS - cx : cx - CHUNK_RADIUS;
                int startX = chunkX << 4;
                int startZ = chunkZ << 4;
                for (int gz = 0; gz < 5; ++gz) {
                    for (int gx = 0; gx < 5; ++gx) {
                        int x = startX + gx * 4;
                        int z = startZ + gz * 4;
                        field.sample(x, z, scratch);
                        validateSample(seed, x, z, scratch);
                        if (field.isRiverBiome(scratch) != field.isRiverBiomeAt(x, z)) {
                            throw new AssertionError("fast biome threshold differs from full river field seed="
                                    + seed + " x=" + x + " z=" + z);
                        }
                        long lakeTile = ((long)Math.floorDiv(x, RiverConfig118.LAKE_LEVEL_CELL_SIZE) << 32)
                                ^ (Math.floorDiv(z, RiverConfig118.LAKE_LEVEL_CELL_SIZE) & 0xffffffffL);
                        Double previousLevel = lakeLevels.put(lakeTile, Double.valueOf(scratch[5]));
                        if (previousLevel != null
                                && Double.doubleToLongBits(previousLevel.doubleValue())
                                != Double.doubleToLongBits(scratch[5])) {
                            throw new AssertionError("lake level differs inside tile seed=" + seed
                                    + " tile=" + lakeTile + " values=" + previousLevel + "/" + scratch[5]);
                        }
                        long key = ((long)x << 32) ^ (z & 0xffffffffL);
                        double[] copy = new double[RiverField118.OUTPUT_SIZE];
                        System.arraycopy(scratch, 0, copy, 0, copy.length);
                        samples.put(key, copy);
                    }
                }
            }
        }
        return samples;
    }

    private static void validateSample(long seed, int x, int z, double[] v) {
        for (int i = 0; i < RiverField118.OUTPUT_SIZE; ++i) {
            if (Double.isNaN(v[i]) || Double.isInfinite(v[i])) {
                throw new AssertionError("non-finite field seed=" + seed + " x=" + x + " z=" + z);
            }
        }
        if (v[1] < RiverConfig118.RIVER_MIN_HALF_WIDTH
                || v[1] > RiverConfig118.RIVER_MAX_HALF_WIDTH) {
            throw new AssertionError("river width outside configuration bounds: " + v[1]);
        }
        if (v[2] < 0.0D || v[2] > 1.0D || v[4] < 0.0D || v[4] > 1.0D) {
            throw new AssertionError("river/lake strength outside [0,1]");
        }
        if (v[3] < 63.0D || v[3] > 240.0D || v[3] != Math.floor(v[3])) {
            throw new AssertionError("river level is not a clamped integer: " + v[3]);
        }
        if (v[5] < 63.0D || v[5] > 220.0D || v[5] != Math.floor(v[5])) {
            throw new AssertionError("lake level is not a clamped integer: " + v[5]);
        }
    }
}
