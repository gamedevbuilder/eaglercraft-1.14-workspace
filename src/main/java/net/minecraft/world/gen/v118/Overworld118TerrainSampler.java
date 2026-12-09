package net.minecraft.world.gen.v118;

/**
 * Terrain-only port of the Minecraft 1.18 NoiseSampler column calculations.
 * 1.14's world-height domain is deliberately fixed to Y=0..256 at 4x8
 * cell-corner resolution. Caves, aquifers, ore veins and beardifier are omitted.
 */
public final class Overworld118TerrainSampler {
    public static final int CELL_WIDTH = 4;
    public static final int CELL_HEIGHT = 8;
    public static final int CELL_COUNT_Y = 32;
    public static final int COLUMN_SAMPLE_COUNT = CELL_COUNT_Y + 1;

    private static final double[] CONTINENTALNESS_AMPLITUDES = {
            1.0D, 1.0D, 2.0D, 2.0D, 2.0D, 1.0D, 1.0D, 1.0D, 1.0D
    };
    private static final double[] EROSION_AMPLITUDES = {
            1.0D, 1.0D, 0.0D, 1.0D, 1.0D, 0.0D
    };
    private static final double[] RIDGE_AMPLITUDES = {
            1.0D, 2.0D, 1.0D, 0.0D, 0.0D, 0.0D, 0.0D
    };
    private static final double[] OFFSET_AMPLITUDES = {
            1.0D, 1.0D, 1.0D, 0.0D
    };
    private static final double[] JAGGED_AMPLITUDES = {
            1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D,
            1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D
    };

    private final BlendedNoise118 baseNoise;
    private final NormalNoise118 offsetNoise;
    private final NormalNoise118 continentalnessNoise;
    private final NormalNoise118 erosionNoise;
    private final NormalNoise118 ridgeNoise;
    private final NormalNoise118 jaggedNoise;
    private final TerrainShaper118 terrainShaper;
    private final boolean amplified;
    private final ThreadLocal<TerrainShaper118.Point> riverMacroPoint =
            new ThreadLocal<TerrainShaper118.Point>() {
                @Override protected TerrainShaper118.Point initialValue() {
                    return new TerrainShaper118.Point(0.0F, 0.0F, 0.0F, 0.0F);
                }
            };

    private final double topSlideTarget = -0.078125D;
    private final int topSlideSize = 2;
    private final int topSlideOffset;
    private final double bottomSlideTarget;
    private final int bottomSlideSize = 3;
    private final int bottomSlideOffset = 0;

    public Overworld118TerrainSampler(long worldSeed, boolean amplified) {
        this.amplified = amplified;
        this.topSlideOffset = amplified ? 0 : 8;
        this.bottomSlideTarget = amplified ? 0.4D : 0.1171875D;
        this.baseNoise = new BlendedNoise118(worldSeed);
        this.offsetNoise = NormalNoise118.forWorldSeed(worldSeed, "offset", -3, OFFSET_AMPLITUDES);
        this.continentalnessNoise = NormalNoise118.forWorldSeed(
                worldSeed, "continentalness", -9, CONTINENTALNESS_AMPLITUDES);
        this.erosionNoise = NormalNoise118.forWorldSeed(worldSeed, "erosion", -9, EROSION_AMPLITUDES);
        this.ridgeNoise = NormalNoise118.forWorldSeed(worldSeed, "ridge", -7, RIDGE_AMPLITUDES);
        this.jaggedNoise = NormalNoise118.forWorldSeed(worldSeed, "jagged", -16, JAGGED_AMPLITUDES);
        this.terrainShaper = TerrainShaper118.overworld(amplified);
    }

    /** Fills 33 densities at absolute Y positions 0, 8, ..., 256. */
    public void fillColumn(double[] output, int blockX, int blockZ) {
        if (output == null || output.length < COLUMN_SAMPLE_COUNT) {
            throw new IllegalArgumentException("Column output needs at least 33 entries");
        }

        TerrainShaper118.Point point = sampleTerrainPoint(blockX, blockZ);
        double offset = (double)terrainShaper.offset(point);
        double factor = (double)terrainShaper.factor(point);
        double jaggedness = (double)terrainShaper.jaggedness(point);

        double jagged = 0.0D;
        if (jaggedness != 0.0D) {
            double noise = jaggedNoise.getValue((double)blockX * 1500.0D, 0.0D,
                    (double)blockZ * 1500.0D);
            jagged = jaggedness * (noise > 0.0D ? noise : noise / 2.0D);
        }

        for (int yCell = 0; yCell <= CELL_COUNT_Y; ++yCell) {
            int blockY = yCell * CELL_HEIGHT;
            double density = baseNoise.calculateNoise(blockX, blockY, blockZ);
            double gradient = (1.0D - (double)blockY / 128.0D + offset + jagged) * factor;
            if (gradient > 0.0D) {
                gradient *= 4.0D;
            }
            density += gradient;

            int topCellsRemaining = CELL_COUNT_Y - yCell;
            double topAlpha = ((double)topCellsRemaining - (double)topSlideOffset)
                    / (double)topSlideSize;
            density = clampedLerp(topSlideTarget, density, topAlpha);

            double bottomAlpha = ((double)yCell - (double)bottomSlideOffset)
                    / (double)bottomSlideSize;
            density = clampedLerp(bottomSlideTarget, density, bottomAlpha);
            output[yCell] = clamp(density, -64.0D, 64.0D);
        }
    }

    /** Writes {offset, factor, jaggedness} to caller-owned scratch storage. */
    public void getTerrainParameters(int blockX, int blockZ, float[] output) {
        if (output == null || output.length < 3) {
            throw new IllegalArgumentException("Terrain parameter output needs 3 entries");
        }
        TerrainShaper118.Point point = sampleTerrainPoint(blockX, blockZ);
        output[0] = terrainShaper.offset(point);
        output[1] = terrainShaper.factor(point);
        output[2] = terrainShaper.jaggedness(point);
    }

    public boolean isAmplified() {
        return amplified;
    }

    /**
     * Samples the five surface climate channels into caller-owned storage:
     * temperature, humidity/vegetation, continentalness, erosion, weirdness.
     *
     * Continentalness, erosion and weirdness are the exact same NormalNoise118
     * instances used by sampleTerrainPoint; this method intentionally repeats
     * the existing Stage 2 coordinate transform rather than changing it.
     * output must provide at least five doubles.
     */
    public void sampleClimateNoiseValues(int blockX, int blockZ,
                                         NormalNoise118 temperatureNoise,
                                         NormalNoise118 humidityNoise,
                                         double[] output) {
        if (temperatureNoise == null || humidityNoise == null || output == null || output.length < 5) {
            throw new IllegalArgumentException("Climate sampling needs two noises and five output values");
        }
        double shiftedX = (double)blockX
                + offsetNoise.getValue((double)blockX, 0.0D, (double)blockZ) * 4.0D;
        double shiftedZ = (double)blockZ
                + offsetNoise.getValue((double)blockZ, (double)blockX, 0.0D) * 4.0D;
        output[0] = temperatureNoise.getValue(shiftedX, 0.0D, shiftedZ);
        output[1] = humidityNoise.getValue(shiftedX, 0.0D, shiftedZ);
        output[2] = continentalnessNoise.getValue(shiftedX, 0.0D, shiftedZ);
        output[3] = erosionNoise.getValue(shiftedX, 0.0D, shiftedZ);
        output[4] = ridgeNoise.getValue(shiftedX, 0.0D, shiftedZ);
    }

    /**
     * Writes the low-frequency land estimate used by Stage 3.5 river levels:
     * output[offset] = continentalness, output[offset + 1] = macro surface Y.
     * This reuses the exact Stage 2 terrain climate streams and does not alter
     * density generation or its sampling coordinates.
     */
    /**
     * Fast single-channel continentalness query for the biome river threshold.
     * It shares the exact Stage 2 offset/continentalness streams but avoids
     * evaluating erosion, ridge shaping and jaggedness for a biome-only query.
     */
    public double sampleRiverContinentalness(int blockX, int blockZ) {
        double shiftedX = (double)blockX
                + offsetNoise.getValue((double)blockX, 0.0D, (double)blockZ) * 4.0D;
        double shiftedZ = (double)blockZ
                + offsetNoise.getValue((double)blockZ, (double)blockX, 0.0D) * 4.0D;
        return continentalnessNoise.getValue(shiftedX, 0.0D, shiftedZ);
    }

    public void sampleRiverMacroData(int blockX, int blockZ, double[] output, int offset) {
        if (output == null || offset < 0 || offset + 1 >= output.length) {
            throw new IllegalArgumentException("River macro output needs two entries");
        }
        double shiftedX = (double)blockX
                + offsetNoise.getValue((double)blockX, 0.0D, (double)blockZ) * 4.0D;
        double shiftedZ = (double)blockZ
                + offsetNoise.getValue((double)blockZ, (double)blockX, 0.0D) * 4.0D;
        double continentalness = continentalnessNoise.getValue(shiftedX, 0.0D, shiftedZ);
        double ridge = ridgeNoise.getValue(shiftedX, 0.0D, shiftedZ);
        double erosion = erosionNoise.getValue(shiftedX, 0.0D, shiftedZ);
        TerrainShaper118.Point point = riverMacroPoint.get();
        point.set((float)continentalness, (float)erosion,
                TerrainShaper118.peaksAndValleys((float)ridge), (float)ridge);
        double offsetValue = (double)terrainShaper.offset(point);
        double jaggedness = (double)terrainShaper.jaggedness(point);
        double jagged = 0.0D;
        if (jaggedness != 0.0D) {
            double jaggedNoiseValue = jaggedNoise.getValue((double)blockX * 1500.0D,
                    0.0D, (double)blockZ * 1500.0D);
            jagged = jaggedness * (jaggedNoiseValue > 0.0D ? jaggedNoiseValue : jaggedNoiseValue / 2.0D);
        }
        output[offset] = continentalness;
        output[offset + 1] = clamp(128.0D * (1.0D + offsetValue + jagged), 8.0D, 240.0D);
    }

    private TerrainShaper118.Point sampleTerrainPoint(int blockX, int blockZ) {
        // Mirrors NoiseSampler.a(x,z): the same offset noise is sampled with
        // X/Z swapped for the second axis before the three climate noises.
        double shiftedX = (double)blockX
                + offsetNoise.getValue((double)blockX, 0.0D, (double)blockZ) * 4.0D;
        double shiftedZ = (double)blockZ
                + offsetNoise.getValue((double)blockZ, (double)blockX, 0.0D) * 4.0D;
        double continentalness = continentalnessNoise.getValue(shiftedX, 0.0D, shiftedZ);
        double ridge = ridgeNoise.getValue(shiftedX, 0.0D, shiftedZ);
        double erosion = erosionNoise.getValue(shiftedX, 0.0D, shiftedZ);
        return terrainShaper.makePoint((float)continentalness, (float)erosion, (float)ridge);
    }

    private static double clampedLerp(double start, double end, double alpha) {
        if (alpha < 0.0D) {
            return start;
        }
        if (alpha > 1.0D) {
            return end;
        }
        return start + (end - start) * alpha;
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : value > max ? max : value;
    }
}
