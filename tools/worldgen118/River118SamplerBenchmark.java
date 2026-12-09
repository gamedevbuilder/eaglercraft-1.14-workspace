package net.minecraft.world.gen.v118;

/**
 * Measures the 5x5 4-block-corner sampler work added by rivers. This is a
 * sampler-grid microbenchmark, not full chunk meshing, surface, or WASM timing.
 */
public final class River118SamplerBenchmark {
    public static void main(String[] args) {
        int chunks = args.length > 0 ? Math.max(20, Integer.parseInt(args[0])) : 200;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 12345L;
        Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(seed, false);
        RiverField118 rivers = new RiverField118(seed, terrain);
        double[] density = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
        double[] river = new double[RiverField118.OUTPUT_SIZE];
        long checksum = 0L;

        // Warm both paths before measuring.
        for (int i = 0; i < 30; ++i) {
            runChunk(terrain, rivers, density, river, i, false);
            runChunk(terrain, rivers, density, river, i, true);
        }

        long baseStart = System.nanoTime();
        for (int i = 0; i < chunks; ++i) checksum += runChunk(terrain, rivers, density, river, i, false);
        long baseElapsed = System.nanoTime() - baseStart;

        long riverStart = System.nanoTime();
        for (int i = 0; i < chunks; ++i) checksum += runChunk(terrain, rivers, density, river, i, true);
        long riverElapsed = System.nanoTime() - riverStart;

        double baseMs = baseElapsed / 1_000_000.0D / chunks;
        double riverMs = riverElapsed / 1_000_000.0D / chunks;
        double overhead = baseMs <= 0.0D ? 0.0D : (riverMs - baseMs) / baseMs * 100.0D;
        System.out.println("chunks=" + chunks + " samplerBaseMsPerChunk=" + baseMs
                + " samplerWithRiverMsPerChunk=" + riverMs
                + " addedMsPerChunk=" + (riverMs - baseMs)
                + " addedPercent=" + overhead + " checksum=" + checksum);
    }

    private static long runChunk(Overworld118TerrainSampler terrain, RiverField118 rivers,
                                 double[] density, double[] river, int index, boolean includeRivers) {
        int chunkX = index % 37 - 18;
        int chunkZ = index / 37 - 18;
        long checksum = 0L;
        for (int z = 0; z <= 4; ++z) {
            for (int x = 0; x <= 4; ++x) {
                int blockX = (chunkX << 4) + x * 4;
                int blockZ = (chunkZ << 4) + z * 4;
                terrain.fillColumn(density, blockX, blockZ);
                if (includeRivers) {
                    rivers.sample(blockX, blockZ, river);
                    rivers.carveDensityColumn(density, river);
                }
                checksum += Double.doubleToLongBits(density[(x + z) % density.length]);
            }
        }
        return checksum;
    }
}
