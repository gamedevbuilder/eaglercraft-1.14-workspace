package net.minecraft.world.gen.v118;

/**
 * Stateless, chunk-independent Stage 3.5 river/lake field. Every result is a
 * pure function of the world seed and absolute X/Z coordinates. The caller
 * supplies a ten-double scratch array, so sampling does not allocate.
 *
 * Output layout: [distance, halfWidth, riverStrength, riverWaterY,
 *                 lakeStrength, lakeWaterY, riverCont, riverMacroY,
 *                 lakeCont, lakeMacroY].
 */
public final class RiverField118 {
    public static final int OUTPUT_SIZE = 10;

    private final Overworld118TerrainSampler terrain;
    private final NormalNoise118 warpX;
    private final NormalNoise118 warpZ;
    private final NormalNoise118 centre;
    private final NormalNoise118 width;
    private final NormalNoise118 lake;

    public RiverField118(long seed, Overworld118TerrainSampler terrain) {
        if (terrain == null) throw new NullPointerException("terrain");
        this.terrain = terrain;
        this.warpX = NormalNoise118.forWorldSeed(seed, "eaglercraft/river_warp_x", RiverConfig118.RIVER_WARP_FIRST_OCTAVE,
                1.0D, 1.0D, 0.0D, 0.0D);
        this.warpZ = NormalNoise118.forWorldSeed(seed, "eaglercraft/river_warp_z", RiverConfig118.RIVER_WARP_FIRST_OCTAVE,
                1.0D, 1.0D, 0.0D, 0.0D);
        this.centre = NormalNoise118.forWorldSeed(seed, "eaglercraft/river_centre", RiverConfig118.RIVER_CENTRE_FIRST_OCTAVE,
                1.0D, 0.5D, 0.0D, 0.0D);
        this.width = NormalNoise118.forWorldSeed(seed, "eaglercraft/river_width", RiverConfig118.RIVER_WIDTH_FIRST_OCTAVE,
                1.0D, 0.5D, 0.0D, 0.0D);
        this.lake = NormalNoise118.forWorldSeed(seed, "eaglercraft/lake_basins", RiverConfig118.LAKE_NOISE_FIRST_OCTAVE,
                1.0D, 1.0D, 0.0D, 0.0D);
    }

    public void sample(int blockX, int blockZ, double[] out) {
        if (out == null || out.length < OUTPUT_SIZE) {
            throw new IllegalArgumentException("River scratch needs ten entries");
        }

        double warpSampleX = warpX.getValue((double)blockX, 0.0D, (double)blockZ);
        double warpSampleZ = warpZ.getValue((double)blockX, 0.0D, (double)blockZ);
        double warpedX = (double)blockX + warpSampleX * RiverConfig118.RIVER_WARP_AMPLITUDE;
        double warpedZ = (double)blockZ + warpSampleZ * RiverConfig118.RIVER_WARP_AMPLITUDE;

        double ridge = centre.getValue(warpedX, 0.0D, warpedZ);
        double step = RiverConfig118.RIVER_GRADIENT_STEP;
        double gradientX = (centre.getValue(warpedX + step, 0.0D, warpedZ)
                - centre.getValue(warpedX - step, 0.0D, warpedZ)) / (step * 2.0D);
        double gradientZ = (centre.getValue(warpedX, 0.0D, warpedZ + step)
                - centre.getValue(warpedX, 0.0D, warpedZ - step)) / (step * 2.0D);
        double gradientSquared = gradientX * gradientX + gradientZ * gradientZ;

        double distance;
        double centreX = warpedX;
        double centreZ = warpedZ;
        if (gradientSquared > 1.0E-8D) {
            distance = Math.abs(ridge) / Math.sqrt(gradientSquared);
            double projection = RiverConfig118.clamp(ridge / gradientSquared, -RiverConfig118.RIVER_MAX_CENTRE_PROJECTION, RiverConfig118.RIVER_MAX_CENTRE_PROJECTION);
            centreX -= projection * gradientX;
            centreZ -= projection * gradientZ;
        } else {
            distance = Math.abs(ridge) * RiverConfig118.RIVER_FALLBACK_DISTANCE_SCALE;
        }

        // The macro level is sampled at the projected channel centre, so it
        // does not slope sideways across a single river section.
        double sourceCentreX = centreX - warpSampleX * RiverConfig118.RIVER_WARP_AMPLITUDE;
        double sourceCentreZ = centreZ - warpSampleZ * RiverConfig118.RIVER_WARP_AMPLITUDE;
        terrain.sampleRiverMacroData((int)Math.floor(sourceCentreX + 0.5D),
                (int)Math.floor(sourceCentreZ + 0.5D), out, 6);
        double continentalness = out[6];
        double macroSurface = out[7];
        int lakeCellSize = RiverConfig118.LAKE_LEVEL_CELL_SIZE;
        int lakeCellX = Math.floorDiv(blockX, lakeCellSize);
        int lakeCellZ = Math.floorDiv(blockZ, lakeCellSize);
        int lakeCentreX = lakeCellX * lakeCellSize + lakeCellSize / 2;
        int lakeCentreZ = lakeCellZ * lakeCellSize + lakeCellSize / 2;
        // Sample one deterministic level per basin tile, not per column. The
        // mask fades before a tile edge, preventing a lake from stepping
        // across the deterministic level boundary.
        terrain.sampleRiverMacroData(lakeCentreX, lakeCentreZ, out, 8);
        double lakeMacroSurface = out[9];
        double coast = 1.0D - RiverConfig118.smoothstep(RiverConfig118.RIVER_COAST_CONTINENTALNESS_LOW, RiverConfig118.RIVER_COAST_CONTINENTALNESS_HIGH, continentalness);

        double widthNoise = width.getValue((double)blockX, 0.0D, (double)blockZ);
        double halfWidth = RiverConfig118.RIVER_BASE_HALF_WIDTH
                + coast * RiverConfig118.RIVER_COAST_HALF_WIDTH_BONUS
                + widthNoise * RiverConfig118.RIVER_WIDTH_VARIATION;
        halfWidth = RiverConfig118.clamp(halfWidth, RiverConfig118.RIVER_MIN_HALF_WIDTH,
                RiverConfig118.RIVER_MAX_HALF_WIDTH);

        double riverStrength = 1.0D - RiverConfig118.smoothstep(halfWidth,
                halfWidth + RiverConfig118.RIVER_BANK_WIDTH, distance);
        double inlandWater = Math.max(RiverConfig118.RIVER_MIN_SURFACE,
                macroSurface - RiverConfig118.RIVER_WATER_INSET);
        double waterY = inlandWater + (RiverConfig118.RIVER_MIN_SURFACE - inlandWater) * coast;
        waterY = RiverConfig118.clamp(Math.floor(waterY + 0.5D),
                RiverConfig118.RIVER_MIN_SURFACE, RiverConfig118.RIVER_MAX_SURFACE);

        double lakeNoise = lake.getValue((double)blockX, 0.0D, (double)blockZ);
        double lakeStrength = RiverConfig118.smoothstep(
                RiverConfig118.LAKE_MASK_LOW, RiverConfig118.LAKE_MASK_HIGH, lakeNoise);
        // Lakes are lowland basins, not mountain-top puddles. Their level is
        // constant within a deterministic 512-block basin tile; the macro
        // centre-height is a stable proxy, not a globally solved lowest rim.
        lakeStrength *= 1.0D - RiverConfig118.smoothstep(
                RiverConfig118.LAKE_HIGH_TERRAIN_FADE_START,
                RiverConfig118.LAKE_HIGH_TERRAIN_FADE_END, lakeMacroSurface);
        int lakeLocalX = Math.floorMod(blockX, lakeCellSize);
        int lakeLocalZ = Math.floorMod(blockZ, lakeCellSize);
        int lakeEdgeDistance = Math.min(Math.min(lakeLocalX, lakeCellSize - lakeLocalX),
                Math.min(lakeLocalZ, lakeCellSize - lakeLocalZ));
        lakeStrength *= RiverConfig118.smoothstep(RiverConfig118.LAKE_EDGE_FADE_START,
                RiverConfig118.LAKE_EDGE_FADE_END, lakeEdgeDistance);
        double lakeWaterY = Math.max(RiverConfig118.LAKE_MIN_SURFACE,
                Math.floor(lakeMacroSurface - RiverConfig118.LAKE_WATER_INSET + 0.5D));
        lakeWaterY = RiverConfig118.clamp(lakeWaterY,
                RiverConfig118.LAKE_MIN_SURFACE, RiverConfig118.LAKE_MAX_SURFACE);

        out[0] = distance;
        out[1] = halfWidth;
        out[2] = riverStrength;
        out[3] = waterY;
        out[4] = lakeStrength;
        out[5] = lakeWaterY;
    }

    /**
     * Biome-only version of the channel-core test. It evaluates the same warp,
     * centreline gradient, width and continentalness rule as sample(), but
     * skips the river/lake water-level macro calculations. This keeps the 16
     * quart-biome lookups per chunk cheaper than a full field sample.
     */
    public boolean isRiverBiomeAt(int blockX, int blockZ) {
        double warpSampleX = warpX.getValue((double)blockX, 0.0D, (double)blockZ);
        double warpSampleZ = warpZ.getValue((double)blockX, 0.0D, (double)blockZ);
        double warpedX = (double)blockX + warpSampleX * RiverConfig118.RIVER_WARP_AMPLITUDE;
        double warpedZ = (double)blockZ + warpSampleZ * RiverConfig118.RIVER_WARP_AMPLITUDE;
        double ridge = centre.getValue(warpedX, 0.0D, warpedZ);
        double step = RiverConfig118.RIVER_GRADIENT_STEP;
        double gradientX = (centre.getValue(warpedX + step, 0.0D, warpedZ)
                - centre.getValue(warpedX - step, 0.0D, warpedZ)) / (step * 2.0D);
        double gradientZ = (centre.getValue(warpedX, 0.0D, warpedZ + step)
                - centre.getValue(warpedX, 0.0D, warpedZ - step)) / (step * 2.0D);
        double gradientSquared = gradientX * gradientX + gradientZ * gradientZ;
        double distance;
        double centreX = warpedX;
        double centreZ = warpedZ;
        if (gradientSquared > 1.0E-8D) {
            distance = Math.abs(ridge) / Math.sqrt(gradientSquared);
            double projection = RiverConfig118.clamp(ridge / gradientSquared,
                    -RiverConfig118.RIVER_MAX_CENTRE_PROJECTION,
                    RiverConfig118.RIVER_MAX_CENTRE_PROJECTION);
            centreX -= projection * gradientX;
            centreZ -= projection * gradientZ;
        } else {
            distance = Math.abs(ridge) * RiverConfig118.RIVER_FALLBACK_DISTANCE_SCALE;
        }
        int centreBlockX = (int)Math.floor(centreX
                - warpSampleX * RiverConfig118.RIVER_WARP_AMPLITUDE + 0.5D);
        int centreBlockZ = (int)Math.floor(centreZ
                - warpSampleZ * RiverConfig118.RIVER_WARP_AMPLITUDE + 0.5D);
        double continentalness = terrain.sampleRiverContinentalness(centreBlockX, centreBlockZ);
        double coast = 1.0D - RiverConfig118.smoothstep(
                RiverConfig118.RIVER_COAST_CONTINENTALNESS_LOW,
                RiverConfig118.RIVER_COAST_CONTINENTALNESS_HIGH, continentalness);
        double halfWidth = RiverConfig118.RIVER_BASE_HALF_WIDTH
                + coast * RiverConfig118.RIVER_COAST_HALF_WIDTH_BONUS
                + width.getValue((double)blockX, 0.0D, (double)blockZ)
                * RiverConfig118.RIVER_WIDTH_VARIATION;
        halfWidth = RiverConfig118.clamp(halfWidth, RiverConfig118.RIVER_MIN_HALF_WIDTH,
                RiverConfig118.RIVER_MAX_HALF_WIDTH);
        return distance <= halfWidth * RiverConfig118.RIVER_CORE_WIDTH_FACTOR;
    }

    /** True only in the channel core, not on the wider wet bank transition. */
    public boolean isRiverBiome(double[] sample) {
        return sample[2] >= RiverConfig118.RIVER_BIOME_STRENGTH
                && sample[0] <= sample[1] * RiverConfig118.RIVER_CORE_WIDTH_FACTOR;
    }

    /**
     * Bends the existing 4x8 density column into a cosine-profile channel or
     * a smooth lake basin. The Stage 2 sampler output is left untouched when
     * the caller disables rivers.
     */
    public void carveDensityColumn(double[] densities, int blockX, int blockZ, double[] scratch) {
        sample(blockX, blockZ, scratch);
        carveDensityColumn(densities, scratch);
    }

    /** Applies the already sampled field to a Stage 2 density column. */
    public void carveDensityColumn(double[] densities, double[] scratch) {
        double distance = scratch[0];
        double halfWidth = scratch[1];
        double riverStrength = scratch[2];
        double riverWater = scratch[3];
        double lakeStrength = scratch[4];
        double lakeWater = scratch[5];

        double riverFloor = riverWater - RiverConfig118.RIVER_BED_DEPTH;
        double riverRatio = RiverConfig118.clamp(distance /
                (halfWidth + RiverConfig118.RIVER_BANK_WIDTH), 0.0D, 1.0D);
        double riverProfile = 0.5D - 0.5D * Math.cos(Math.PI * riverRatio);
        riverFloor += riverProfile * (RiverConfig118.RIVER_BED_DEPTH + RiverConfig118.RIVER_BANK_RISE);

        double lakeFloor = lakeWater - RiverConfig118.LAKE_BED_DEPTH;
        double blend = Math.max(riverStrength, lakeStrength);
        if (blend <= 0.001D) return;
        double floorY = lakeStrength > riverStrength
                ? lakeFloor : riverFloor;
        double surfaceY = lakeStrength > riverStrength ? lakeWater : riverWater;

        for (int yCell = 0; yCell < densities.length; ++yCell) {
            int blockY = yCell * Overworld118TerrainSampler.CELL_HEIGHT;
            if ((double)blockY < floorY - 16.0D || (double)blockY > surfaceY + 12.0D) continue;
            double targetDensity = (floorY - (double)blockY) / 4.0D;
            densities[yCell] = densities[yCell] * (1.0D - blend) + targetDensity * blend;
        }
    }
}
