package net.minecraft.world.gen.v118;

/**
 * The 1.18 NoiseSampler base 3D noise (vanilla's dgx/BlendedNoise path).
 * It intentionally contains no cave, aquifer, ore-vein or density-router logic.
 */
public final class BlendedNoise118 {
    private static final double XZ_SCALE = 1.0D;
    private static final double Y_SCALE = 1.0D;
    private static final double XZ_FACTOR = 80.0D;
    private static final double Y_FACTOR = 160.0D;
    private static final int CELL_WIDTH = 4;
    private static final int CELL_HEIGHT = 8;

    private final PerlinNoise118 minLimitNoise;
    private final PerlinNoise118 maxLimitNoise;
    private final PerlinNoise118 mainNoise;
    private final double xzMultiplier = 684.412D * XZ_SCALE;
    private final double yMultiplier = 684.412D * Y_SCALE;
    private final double xzMainScale = xzMultiplier / XZ_FACTOR;
    private final double yMainScale = yMultiplier / Y_FACTOR;

    public BlendedNoise118(long worldSeed) {
        RandomSource118 terrainRandom = new XoroshiroRandomSource118(worldSeed)
                .forkPositional().fromHashOf("minecraft:terrain");
        minLimitNoise = PerlinNoise118.createLegacyForBlendedNoise(terrainRandom, 16);
        maxLimitNoise = PerlinNoise118.createLegacyForBlendedNoise(terrainRandom, 16);
        mainNoise = PerlinNoise118.createLegacyForBlendedNoise(terrainRandom, 8);
    }

    /** Samples the same cell-corner density positions as vanilla 1.18 NoiseSampler. */
    public double calculateNoise(int blockX, int blockY, int blockZ) {
        int cellX = Math.floorDiv(blockX, CELL_WIDTH);
        int cellY = Math.floorDiv(blockY, CELL_HEIGHT);
        int cellZ = Math.floorDiv(blockZ, CELL_WIDTH);

        double mainTotal = 0.0D;
        double octaveScale = 1.0D;
        for (int octave = 0; octave < 8; ++octave) {
            ImprovedNoise118 noise = mainNoise.getOctaveNoise(octave);
            if (noise != null) {
                mainTotal += noise.noise(
                        PerlinNoise118.wrap((double)cellX * xzMainScale * octaveScale),
                        PerlinNoise118.wrap((double)cellY * yMainScale * octaveScale),
                        PerlinNoise118.wrap((double)cellZ * xzMainScale * octaveScale),
                        yMainScale * octaveScale,
                        (double)cellY * yMainScale * octaveScale) / octaveScale;
            }
            octaveScale *= 0.5D;
        }

        double selector = (mainTotal / 10.0D + 1.0D) / 2.0D;
        boolean skipMin = selector >= 1.0D;
        boolean skipMax = selector <= 0.0D;
        double minTotal = 0.0D;
        double maxTotal = 0.0D;
        octaveScale = 1.0D;

        for (int octave = 0; octave < 16; ++octave) {
            double sampleX = PerlinNoise118.wrap((double)cellX * xzMultiplier * octaveScale);
            double sampleY = PerlinNoise118.wrap((double)cellY * yMultiplier * octaveScale);
            double sampleZ = PerlinNoise118.wrap((double)cellZ * xzMultiplier * octaveScale);
            double yScale = yMultiplier * octaveScale;
            double yMax = (double)cellY * yScale;
            if (!skipMin) {
                ImprovedNoise118 noise = minLimitNoise.getOctaveNoise(octave);
                if (noise != null) {
                    minTotal += noise.noise(sampleX, sampleY, sampleZ, yScale, yMax) / octaveScale;
                }
            }
            if (!skipMax) {
                ImprovedNoise118 noise = maxLimitNoise.getOctaveNoise(octave);
                if (noise != null) {
                    maxTotal += noise.noise(sampleX, sampleY, sampleZ, yScale, yMax) / octaveScale;
                }
            }
            octaveScale *= 0.5D;
        }

        double minValue = minTotal / 512.0D;
        double maxValue = maxTotal / 512.0D;
        double blend = selector < 0.0D ? 0.0D : selector > 1.0D ? 1.0D : selector;
        return (minValue + (maxValue - minValue) * blend) / 128.0D;
    }
}
