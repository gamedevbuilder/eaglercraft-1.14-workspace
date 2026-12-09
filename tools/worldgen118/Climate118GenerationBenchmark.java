package net.minecraft.world.gen.v118;

/**
 * Microbenchmark for Stage 2's 5x5 density-column terrain sampling versus the
 * same work with the 16 per-quart-column Stage 3 climate lookups added.
 * This is a generator-core benchmark, not an end-to-end game-server benchmark.
 */
public final class Climate118GenerationBenchmark {
    private static volatile long sink;

    private static long run(Overworld118TerrainSampler terrain,
                            Climate118BiomeSampler climate, int chunks,
                            boolean includeClimate, int startChunk) {
        double[] density = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
        long checksum = 0L;
        long start = System.nanoTime();
        for (int chunk = 0; chunk < chunks; ++chunk) {
            int chunkX = (startChunk + chunk) & 1023;
            int chunkZ = ((startChunk + chunk) * 31) & 1023;
            int baseX = chunkX << 4;
            int baseZ = chunkZ << 4;
            for (int z = 0; z <= 4; ++z) {
                for (int x = 0; x <= 4; ++x) {
                    terrain.fillColumn(density, baseX + (x << 2), baseZ + (z << 2));
                    checksum += (long)(density[(density.length - 1) / 2] * 1000.0D);
                }
            }
            if (includeClimate) {
                int quartX = chunkX << 2;
                int quartZ = chunkZ << 2;
                for (int z = 0; z < 4; ++z) {
                    for (int x = 0; x < 4; ++x) {
                        checksum += climate.sampleBiomeId(quartX + x, quartZ + z).hashCode();
                    }
                }
            }
        }
        sink ^= checksum;
        return System.nanoTime() - start;
    }

    public static void main(String[] args) {
        int chunks = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int warmup = Math.max(10, chunks / 2);
        Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(0L, false);
        Climate118BiomeSampler climate = new Climate118BiomeSampler(0L, terrain);
        run(terrain, climate, warmup, false, 0);
        run(terrain, climate, warmup, true, 500);
        long baseline = run(terrain, climate, chunks, false, 1000);
        long withClimate = run(terrain, climate, chunks, true, 2000);
        double baselineMs = baseline / 1_000_000.0D / chunks;
        double climateMs = withClimate / 1_000_000.0D / chunks;
        System.out.println("chunks=" + chunks + " terrainOnlyMsPerChunk=" + baselineMs
                + " terrainPlus16ClimateCellsMsPerChunk=" + climateMs
                + " climateOverheadMsPerChunk=" + (climateMs - baselineMs)
                + " overheadPercent=" + ((climateMs / baselineMs - 1.0D) * 100.0D)
                + " checksum=" + sink);
    }
}
