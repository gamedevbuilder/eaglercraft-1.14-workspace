package net.minecraft.world.gen.v118;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Surface-only port of the Minecraft 1.18.0 Climate / MultiNoiseBiomeSource
 * selection path. It deliberately has no Minecraft registry or DFU dependency:
 * returned biome ids are the 1.18 names and are mapped to 1.14 Biome objects by
 * Climate118BiomeProvider.
 *
 * The parameter table and all interval values below are from the supplied
 * 1.18.0 client JAR's OverworldBiomeBuilder (mapped class cbl). Underground
 * parameter points are intentionally not added because 1.14 stores one biome
 * per X/Z column.
 */
public final class Climate118BiomeSampler {
    private static final double[] TEMPERATURE_AMPLITUDES = {
            1.5D, 0.0D, 1.0D, 0.0D, 0.0D, 0.0D
    };
    private static final double[] HUMIDITY_AMPLITUDES = {
            1.0D, 1.0D, 0.0D, 0.0D, 0.0D, 0.0D
    };

    private final Overworld118TerrainSampler terrainSampler;
    private final NormalNoise118 temperatureNoise;
    private final NormalNoise118 humidityNoise;
    private final double[] noiseScratch = new double[5];
    private final long[] targetScratch = new long[7];
    private final SearchScratch searchScratch = new SearchScratch();
    private final Entry[] entries;
    private final Node root;
    private final String[] surfaceBiomeIds;

    public Climate118BiomeSampler(long worldSeed, Overworld118TerrainSampler terrainSampler) {
        if (terrainSampler == null) {
            throw new NullPointerException("terrainSampler");
        }
        this.terrainSampler = terrainSampler;
        this.temperatureNoise = NormalNoise118.forWorldSeed(
                worldSeed, "temperature", -10, TEMPERATURE_AMPLITUDES);
        this.humidityNoise = NormalNoise118.forWorldSeed(
                worldSeed, "vegetation", -8, HUMIDITY_AMPLITUDES);

        List<Entry> built = new OverworldBiomeBuilder118().build();
        this.entries = built.toArray(new Entry[built.size()]);
        this.root = Node.build(entries, 0, entries.length);

        String[] ids = new String[entries.length];
        int count = 0;
        for (int i = 0; i < entries.length; ++i) {
            String id = entries[i].biomeId;
            boolean seen = false;
            for (int j = 0; j < count; ++j) {
                if (ids[j].equals(id)) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                ids[count++] = id;
            }
        }
        this.surfaceBiomeIds = Arrays.copyOf(ids, count);
    }

    /**
     * Samples at the 1.14 quart-grid column. The caller passes x>>2 and z>>2,
     * matching 1.18's QuartPos.toBlock conversion inside Climate.Sampler.
     *
     * This 2D projection uses depth 0. In the 1.18.0 OverworldBiomeBuilder,
     * addSurfaceBiome registers every surface parameter point twice, once at
     * depth 0 and once at depth 1, with the same biome id. Underground-only
     * points are omitted here, so the two depth endpoints are equivalent for
     * the selected surface biome. We do not pretend this is a sampled numeric
     * depth from the terrain shaper; full 3D depth parity belongs to a future
     * biome-volume implementation, not this 1.14 per-column provider.
     */
    public String sampleBiomeId(int quartX, int quartZ) {
        sampleTargetPoint(quartX, quartZ, targetScratch);

        searchScratch.bestDistance = Long.MAX_VALUE;
        searchScratch.bestOrdinal = Integer.MAX_VALUE;
        searchScratch.bestEntry = null;
        root.search(targetScratch, searchScratch);
        return searchScratch.bestEntry == null ? "plains" : searchScratch.bestEntry.biomeId;
    }

    /** Writes {temperature, humidity, continentalness, erosion, depth, weirdness}. */
    public void sampleTargetPoint(int quartX, int quartZ, long[] output) {
        if (output == null || output.length < 6) {
            throw new IllegalArgumentException("Climate target output needs six entries");
        }
        int blockX = quartX << 2;
        int blockZ = quartZ << 2;
        terrainSampler.sampleClimateNoiseValues(blockX, blockZ,
                temperatureNoise, humidityNoise, noiseScratch);
        output[0] = quantizeCoord((float)noiseScratch[0]);
        output[1] = quantizeCoord((float)noiseScratch[1]);
        output[2] = quantizeCoord((float)noiseScratch[2]);
        output[3] = quantizeCoord((float)noiseScratch[3]);
        output[4] = 0L; // exact surface endpoint; no underground points are registered
        output[5] = quantizeCoord((float)noiseScratch[4]);
    }

    /** Selects a surface biome for an already-quantized six-axis climate target. */
    public String findBiomeForTarget(long[] target) {
        if (target == null || target.length < 6) {
            throw new IllegalArgumentException("Climate target needs six values");
        }
        for (int i = 0; i < 6; ++i) targetScratch[i] = target[i];
        targetScratch[6] = 0L;
        searchScratch.bestDistance = Long.MAX_VALUE;
        searchScratch.bestOrdinal = Integer.MAX_VALUE;
        searchScratch.bestEntry = null;
        root.search(targetScratch, searchScratch);
        return searchScratch.bestEntry == null ? "plains" : searchScratch.bestEntry.biomeId;
    }

    /** Test oracle for the exact search tree; not used by the runtime provider. */
    public String findBiomeForTargetBruteForce(long[] target) {
        if (target == null || target.length < 6) {
            throw new IllegalArgumentException("Climate target needs six values");
        }
        long bestDistance = Long.MAX_VALUE;
        int bestOrdinal = Integer.MAX_VALUE;
        Entry best = null;
        long[] expanded = new long[7];
        System.arraycopy(target, 0, expanded, 0, 6);
        for (Entry entry : entries) {
            long distance = entry.fitness(expanded);
            if (distance < bestDistance || (distance == bestDistance && entry.ordinal < bestOrdinal)) {
                bestDistance = distance;
                bestOrdinal = entry.ordinal;
                best = entry;
            }
        }
        return best == null ? "plains" : best.biomeId;
    }

    public String[] getSurfaceBiomeIds() {
        return surfaceBiomeIds.clone();
    }

    public int getSurfaceParameterPointCount() {
        return entries.length;
    }

    public Overworld118TerrainSampler getTerrainSampler() {
        return terrainSampler;
    }

    public static long quantizeCoord(float value) {
        return (long)(value * 10000.0F);
    }

    public static float unquantizeCoord(long value) {
        return (float)value / 10000.0F;
    }

    private static long square(long value) {
        return value * value;
    }

    private static final class Parameter {
        final long min;
        final long max;

        private Parameter(float min, float max) {
            if (min > max) {
                throw new IllegalArgumentException("Climate interval min > max");
            }
            this.min = quantizeCoord(min);
            this.max = quantizeCoord(max);
        }

        static Parameter point(float value) {
            return new Parameter(value, value);
        }

        static Parameter span(float min, float max) {
            return new Parameter(min, max);
        }

        static Parameter span(Parameter first, Parameter last) {
            return new Parameter(unquantizeCoord(first.min), unquantizeCoord(last.max));
        }

        long distance(long value) {
            long above = value - max;
            long below = min - value;
            return above > 0L ? above : Math.max(below, 0L);
        }

        long midpoint() {
            return (min + max) / 2L;
        }
    }

    private static final class Entry {
        final Parameter[] parameters = new Parameter[6];
        final String biomeId;
        final int ordinal;
        final long offset;

        Entry(Parameter temperature, Parameter humidity, Parameter continentalness,
              Parameter erosion, Parameter depth, Parameter weirdness,
              float offset, String biomeId, int ordinal) {
            parameters[0] = temperature;
            parameters[1] = humidity;
            parameters[2] = continentalness;
            parameters[3] = erosion;
            parameters[4] = depth;
            parameters[5] = weirdness;
            this.offset = quantizeCoord(offset);
            this.biomeId = biomeId;
            this.ordinal = ordinal;
        }

        long fitness(long[] target) {
            long result = square(offset);
            for (int i = 0; i < 6; ++i) {
                result += square(parameters[i].distance(target[i]));
            }
            return result;
        }

        long minimum(int axis) {
            return axis == 6 ? offset : parameters[axis].min;
        }

        long maximum(int axis) {
            return axis == 6 ? offset : parameters[axis].max;
        }
    }

    private static final class SearchScratch {
        long bestDistance;
        int bestOrdinal;
        Entry bestEntry;
    }

    /**
     * Balanced seven-dimensional bounding-volume tree. This is an exact
     * branch-and-bound nearest-parameter search: each node lower bound is the
     * same sum-of-squared interval distances used by Climate.RTree.Node.
     */
    private static final class Node {
        final long[] min = new long[7];
        final long[] max = new long[7];
        final Entry entry;
        final Node left;
        final Node right;

        private Node(Entry[] values, int start, int end, int axis,
                     Entry entry, Node left, Node right) {
            this.entry = entry;
            this.left = left;
            this.right = right;
            Arrays.fill(min, Long.MAX_VALUE);
            Arrays.fill(max, Long.MIN_VALUE);
            for (int i = start; i < end; ++i) {
                Entry value = values[i];
                for (int j = 0; j < 7; ++j) {
                    min[j] = Math.min(min[j], value.minimum(j));
                    max[j] = Math.max(max[j], value.maximum(j));
                }
            }
        }

        static Node build(Entry[] values, int start, int end) {
            if (start >= end) {
                return null;
            }
            if (end - start == 1) {
                return new Node(values, start, end, 0, values[start], null, null);
            }

            long widest = Long.MIN_VALUE;
            int axis = 0;
            for (int i = 0; i < 7; ++i) {
                long low = Long.MAX_VALUE;
                long high = Long.MIN_VALUE;
                for (int j = start; j < end; ++j) {
                    low = Math.min(low, values[j].minimum(i));
                    high = Math.max(high, values[j].maximum(i));
                }
                long width = high - low;
                if (width > widest) {
                    widest = width;
                    axis = i;
                }
            }

            sort(values, start, end - 1, axis);
            int middle = (start + end) >>> 1;
            Entry pivot = values[middle];
            Node left = build(values, start, middle);
            Node right = build(values, middle + 1, end);
            return new Node(values, start, end, axis, pivot, left, right);
        }

        private static void sort(Entry[] values, int low, int high, int axis) {
            int i = low;
            int j = high;
            long pivot = midpoint(values[(low + high) >>> 1], axis);
            while (i <= j) {
                while (compare(values[i], axis, pivot) < 0) ++i;
                while (compare(values[j], axis, pivot) > 0) --j;
                if (i <= j) {
                    Entry swap = values[i];
                    values[i] = values[j];
                    values[j] = swap;
                    ++i;
                    --j;
                }
            }
            if (low < j) sort(values, low, j, axis);
            if (i < high) sort(values, i, high, axis);
        }

        private static int compare(Entry entry, int axis, long midpoint) {
            long value = midpoint(entry, axis);
            if (value < midpoint) return -1;
            if (value > midpoint) return 1;
            return 0;
        }

        private long lowerBound(long[] target) {
            long result = 0L;
            for (int i = 0; i < 7; ++i) {
                long delta = target[i] < min[i] ? min[i] - target[i]
                        : target[i] > max[i] ? target[i] - max[i] : 0L;
                result += square(delta);
            }
            return result;
        }

        void search(long[] target, SearchScratch scratch) {
            if (lowerBound(target) > scratch.bestDistance) {
                return;
            }
            long distance = entry.fitness(target);
            if (distance < scratch.bestDistance
                    || (distance == scratch.bestDistance && entry.ordinal < scratch.bestOrdinal)) {
                scratch.bestDistance = distance;
                scratch.bestOrdinal = entry.ordinal;
                scratch.bestEntry = entry;
            }

            if (left == null && right == null) {
                return;
            }
            long leftBound = left == null ? Long.MAX_VALUE : left.lowerBound(target);
            long rightBound = right == null ? Long.MAX_VALUE : right.lowerBound(target);
            if (leftBound <= rightBound) {
                if (left != null && leftBound <= scratch.bestDistance) left.search(target, scratch);
                if (right != null && rightBound <= scratch.bestDistance) right.search(target, scratch);
            } else {
                if (right != null && rightBound <= scratch.bestDistance) right.search(target, scratch);
                if (left != null && leftBound <= scratch.bestDistance) left.search(target, scratch);
            }
        }
    }

    /* Avoid allocations in tree construction's comparator/partition loops. */
    private static long midpoint(Entry entry, int axis) {
        return axis == 6 ? entry.offset : entry.parameters[axis].midpoint();
    }

    private static final class OverworldBiomeBuilder118 {
        private static final Parameter FULL = Parameter.span(-1.0F, 1.0F);
        private static final Parameter[] TEMPERATURES = {
                Parameter.span(-1.0F, -0.45F), Parameter.span(-0.45F, -0.15F),
                Parameter.span(-0.15F, 0.2F), Parameter.span(0.2F, 0.55F),
                Parameter.span(0.55F, 1.0F)
        };
        private static final Parameter[] HUMIDITIES = {
                Parameter.span(-1.0F, -0.35F), Parameter.span(-0.35F, -0.1F),
                Parameter.span(-0.1F, 0.1F), Parameter.span(0.1F, 0.3F),
                Parameter.span(0.3F, 1.0F)
        };
        private static final Parameter[] EROSIONS = {
                Parameter.span(-1.0F, -0.78F), Parameter.span(-0.78F, -0.375F),
                Parameter.span(-0.375F, -0.2225F), Parameter.span(-0.2225F, 0.05F),
                Parameter.span(0.05F, 0.45F), Parameter.span(0.45F, 0.55F),
                Parameter.span(0.55F, 1.0F)
        };
        private static final Parameter FROZEN = TEMPERATURES[0];
        private static final Parameter UNFROZEN = Parameter.span(TEMPERATURES[1], TEMPERATURES[4]);
        private static final Parameter MUSHROOM = Parameter.span(-1.2F, -1.05F);
        private static final Parameter DEEP_OCEAN = Parameter.span(-1.05F, -0.455F);
        private static final Parameter OCEAN = Parameter.span(-0.455F, -0.19F);
        private static final Parameter COAST = Parameter.span(-0.19F, -0.11F);
        private static final Parameter INLAND = Parameter.span(-0.11F, 0.55F);
        private static final Parameter NEAR_INLAND = Parameter.span(-0.11F, 0.03F);
        private static final Parameter MID_INLAND = Parameter.span(0.03F, 0.3F);
        private static final Parameter FAR_INLAND = Parameter.span(0.3F, 1.0F);

        private static final String[][] OCEANS = {
                {"deep_frozen_ocean", "deep_cold_ocean", "deep_ocean", "deep_lukewarm_ocean", "warm_ocean"},
                {"frozen_ocean", "cold_ocean", "ocean", "lukewarm_ocean", "warm_ocean"}
        };
        private static final String[][] MIDDLE = {
                {"snowy_plains", "snowy_plains", "snowy_plains", "snowy_taiga", "taiga"},
                {"plains", "plains", "forest", "taiga", "old_growth_spruce_taiga"},
                {"flower_forest", "plains", "forest", "birch_forest", "dark_forest"},
                {"savanna", "savanna", "forest", "jungle", "jungle"},
                {"desert", "desert", "desert", "desert", "desert"}
        };
        private static final String[][] MIDDLE_VARIANT = {
                {"ice_spikes", null, "snowy_taiga", null, null},
                {null, null, null, null, "old_growth_pine_taiga"},
                {"sunflower_plains", null, null, "old_growth_birch_forest", null},
                {null, null, "plains", "sparse_jungle", "bamboo_jungle"},
                {null, null, null, null, null}
        };
        private static final String[][] PLATEAU = {
                {"snowy_plains", "snowy_plains", "snowy_plains", "snowy_taiga", "snowy_taiga"},
                {"meadow", "meadow", "forest", "taiga", "old_growth_spruce_taiga"},
                {"meadow", "meadow", "meadow", "meadow", "dark_forest"},
                {"savanna_plateau", "savanna_plateau", "forest", "forest", "jungle"},
                {"badlands", "badlands", "badlands", "wooded_badlands", "wooded_badlands"}
        };
        private static final String[][] PLATEAU_VARIANT = {
                {"ice_spikes", null, null, null, null},
                {null, null, "meadow", "meadow", "old_growth_pine_taiga"},
                {null, null, "forest", "birch_forest", null},
                {null, null, null, null, null},
                {"eroded_badlands", "eroded_badlands", null, null, null}
        };
        private static final String[][] EXTREME_HILLS = {
                {"windswept_gravelly_hills", "windswept_gravelly_hills", "windswept_hills", "windswept_forest", "windswept_forest"},
                {"windswept_gravelly_hills", "windswept_gravelly_hills", "windswept_hills", "windswept_forest", "windswept_forest"},
                {"windswept_hills", "windswept_hills", "windswept_hills", "windswept_forest", "windswept_forest"},
                {null, null, null, null, null},
                {null, null, null, null, null}
        };

        private final List<Entry> points = new ArrayList<Entry>(900);

        List<Entry> build() {
            addOffCoastBiomes();
            addInlandBiomes();
            return points;
        }

        private void addOffCoastBiomes() {
            addSurface(FULL, FULL, MUSHROOM, FULL, FULL, 0.0F, "mushroom_fields");
            for (int i = 0; i < TEMPERATURES.length; ++i) {
                addSurface(TEMPERATURES[i], FULL, DEEP_OCEAN, FULL, FULL, 0.0F, OCEANS[0][i]);
                addSurface(TEMPERATURES[i], FULL, OCEAN, FULL, FULL, 0.0F, OCEANS[1][i]);
            }
        }

        private void addInlandBiomes() {
            addMidSlice(Parameter.span(-1.0F, -0.93333334F));
            addHighSlice(Parameter.span(-0.93333334F, -0.7666667F));
            addPeaks(Parameter.span(-0.7666667F, -0.56666666F));
            addHighSlice(Parameter.span(-0.56666666F, -0.4F));
            addMidSlice(Parameter.span(-0.4F, -0.26666668F));
            addLowSlice(Parameter.span(-0.26666668F, -0.05F));
            addValleys(Parameter.span(-0.05F, 0.05F));
            addLowSlice(Parameter.span(0.05F, 0.26666668F));
            addMidSlice(Parameter.span(0.26666668F, 0.4F));
            addHighSlice(Parameter.span(0.4F, 0.56666666F));
            addPeaks(Parameter.span(0.56666666F, 0.7666667F));
            addHighSlice(Parameter.span(0.7666667F, 0.93333334F));
            addMidSlice(Parameter.span(0.93333334F, 1.0F));
        }

        private void addPeaks(Parameter weirdness) {
            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    String middle = pickMiddleBiome(i, j, weirdness);
                    String middleOrBadlands = pickMiddleBiomeOrBadlandsIfHot(i, j, weirdness);
                    String middleOrBadlandsOrSlope = pickMiddleBiomeOrBadlandsIfHotOrSlopeIfCold(i, j, weirdness);
                    String plateau = pickPlateauBiome(i, j, weirdness);
                    String extreme = pickExtremeHillsBiome(i, j, weirdness);
                    String shattered = maybePickShatteredBiome(i, j, weirdness, extreme);
                    String peak = pickPeakBiome(i, j, weirdness);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                            EROSIONS[0], weirdness, 0.0F, peak);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            EROSIONS[1], weirdness, 0.0F, middleOrBadlandsOrSlope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[1], weirdness, 0.0F, peak);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            Parameter.span(EROSIONS[2], EROSIONS[3]), weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[2], weirdness, 0.0F, plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], MID_INLAND,
                            EROSIONS[3], weirdness, 0.0F, middleOrBadlands);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], FAR_INLAND,
                            EROSIONS[3], weirdness, 0.0F, plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                            EROSIONS[4], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, shattered);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, extreme);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                            EROSIONS[6], weirdness, 0.0F, middle);
                }
            }
        }

        private void addHighSlice(Parameter weirdness) {
            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    String middle = pickMiddleBiome(i, j, weirdness);
                    String middleOrBadlands = pickMiddleBiomeOrBadlandsIfHot(i, j, weirdness);
                    String middleOrBadlandsOrSlope = pickMiddleBiomeOrBadlandsIfHotOrSlopeIfCold(i, j, weirdness);
                    String plateau = pickPlateauBiome(i, j, weirdness);
                    String extreme = pickExtremeHillsBiome(i, j, weirdness);
                    String shattered = maybePickShatteredBiome(i, j, weirdness, middle);
                    String slope = pickSlopeBiome(i, j, weirdness);
                    String peak = pickPeakBiome(i, j, weirdness);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                            Parameter.span(EROSIONS[0], EROSIONS[1]), weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            EROSIONS[0], weirdness, 0.0F, slope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[0], weirdness, 0.0F, peak);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            EROSIONS[1], weirdness, 0.0F, middleOrBadlandsOrSlope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[1], weirdness, 0.0F, slope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            Parameter.span(EROSIONS[2], EROSIONS[3]), weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[2], weirdness, 0.0F, plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], MID_INLAND,
                            EROSIONS[3], weirdness, 0.0F, middleOrBadlands);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], FAR_INLAND,
                            EROSIONS[3], weirdness, 0.0F, plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                            EROSIONS[4], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, shattered);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, extreme);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                            EROSIONS[6], weirdness, 0.0F, middle);
                }
            }
        }

        private void addMidSlice(Parameter weirdness) {
            addSurface(FULL, FULL, COAST, Parameter.span(EROSIONS[0], EROSIONS[2]),
                    weirdness, 0.0F, "stony_shore");
            addSurface(Parameter.span(TEMPERATURES[1], TEMPERATURES[2]), FULL,
                    Parameter.span(NEAR_INLAND, FAR_INLAND), EROSIONS[6], weirdness, 0.0F, "swamp");

            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    String middle = pickMiddleBiome(i, j, weirdness);
                    String middleOrBadlands = pickMiddleBiomeOrBadlandsIfHot(i, j, weirdness);
                    String middleOrBadlandsOrSlope = pickMiddleBiomeOrBadlandsIfHotOrSlopeIfCold(i, j, weirdness);
                    String extreme = pickExtremeHillsBiome(i, j, weirdness);
                    String plateau = pickPlateauBiome(i, j, weirdness);
                    String beach = pickBeachBiome(i, j);
                    String windswept = maybePickShatteredBiome(i, j, weirdness, middle);
                    String shatteredCoast = pickShatteredCoastBiome(i, j, weirdness);
                    String slope = pickSlopeBiome(i, j, weirdness);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, FAR_INLAND),
                            EROSIONS[0], weirdness, 0.0F, slope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, MID_INLAND),
                            EROSIONS[1], weirdness, 0.0F, middleOrBadlandsOrSlope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], FAR_INLAND,
                            EROSIONS[1], weirdness, 0.0F, i == 0 ? slope : plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            EROSIONS[2], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], MID_INLAND,
                            EROSIONS[2], weirdness, 0.0F, middleOrBadlands);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], FAR_INLAND,
                            EROSIONS[2], weirdness, 0.0F, plateau);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, NEAR_INLAND),
                            EROSIONS[3], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[3], weirdness, 0.0F, middleOrBadlands);
                    if (weirdness.max < 0L) {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                                EROSIONS[4], weirdness, 0.0F, beach);
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, FAR_INLAND),
                                EROSIONS[4], weirdness, 0.0F, middle);
                    } else {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(COAST, FAR_INLAND),
                                EROSIONS[4], weirdness, 0.0F, middle);
                    }
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                            EROSIONS[5], weirdness, 0.0F, shatteredCoast);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            EROSIONS[5], weirdness, 0.0F, windswept);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, extreme);
                    if (weirdness.max < 0L) {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                                EROSIONS[6], weirdness, 0.0F, beach);
                    } else {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                                EROSIONS[6], weirdness, 0.0F, middle);
                    }
                    if (i == 0) {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, FAR_INLAND),
                                EROSIONS[6], weirdness, 0.0F, middle);
                    }
                }
            }
        }

        private void addLowSlice(Parameter weirdness) {
            addSurface(FULL, FULL, COAST, Parameter.span(EROSIONS[0], EROSIONS[2]),
                    weirdness, 0.0F, "stony_shore");
            addSurface(Parameter.span(TEMPERATURES[1], TEMPERATURES[2]), FULL,
                    Parameter.span(NEAR_INLAND, FAR_INLAND), EROSIONS[6], weirdness, 0.0F, "swamp");

            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    String middle = pickMiddleBiome(i, j, weirdness);
                    String middleOrBadlands = pickMiddleBiomeOrBadlandsIfHot(i, j, weirdness);
                    String middleOrBadlandsOrSlope = pickMiddleBiomeOrBadlandsIfHotOrSlopeIfCold(i, j, weirdness);
                    String beach = pickBeachBiome(i, j);
                    String windswept = maybePickShatteredBiome(i, j, weirdness, middle);
                    String shatteredCoast = pickShatteredCoastBiome(i, j, weirdness);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            Parameter.span(EROSIONS[0], EROSIONS[1]), weirdness, 0.0F, middleOrBadlands);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            Parameter.span(EROSIONS[0], EROSIONS[1]), weirdness, 0.0F, middleOrBadlandsOrSlope);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            Parameter.span(EROSIONS[2], EROSIONS[3]), weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            Parameter.span(EROSIONS[2], EROSIONS[3]), weirdness, 0.0F, middleOrBadlands);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                            Parameter.span(EROSIONS[3], EROSIONS[4]), weirdness, 0.0F, beach);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, FAR_INLAND),
                            EROSIONS[4], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                            EROSIONS[5], weirdness, 0.0F, shatteredCoast);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], NEAR_INLAND,
                            EROSIONS[5], weirdness, 0.0F, windswept);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            EROSIONS[5], weirdness, 0.0F, middle);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], COAST,
                            EROSIONS[6], weirdness, 0.0F, beach);
                    if (i == 0) {
                        addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(NEAR_INLAND, FAR_INLAND),
                                EROSIONS[6], weirdness, 0.0F, middle);
                    }
                }
            }
        }

        private void addValleys(Parameter weirdness) {
            addSurface(FROZEN, FULL, COAST, Parameter.span(EROSIONS[0], EROSIONS[1]),
                    weirdness, 0.0F, weirdness.max < 0L ? "stony_shore" : "frozen_river");
            addSurface(UNFROZEN, FULL, COAST, Parameter.span(EROSIONS[0], EROSIONS[1]),
                    weirdness, 0.0F, weirdness.max < 0L ? "stony_shore" : "river");
            addSurface(FROZEN, FULL, NEAR_INLAND, Parameter.span(EROSIONS[0], EROSIONS[1]),
                    weirdness, 0.0F, "frozen_river");
            addSurface(UNFROZEN, FULL, NEAR_INLAND, Parameter.span(EROSIONS[0], EROSIONS[1]),
                    weirdness, 0.0F, "river");
            addSurface(FROZEN, FULL, Parameter.span(COAST, FAR_INLAND),
                    Parameter.span(EROSIONS[2], EROSIONS[5]), weirdness, 0.0F, "frozen_river");
            addSurface(UNFROZEN, FULL, Parameter.span(COAST, FAR_INLAND),
                    Parameter.span(EROSIONS[2], EROSIONS[5]), weirdness, 0.0F, "river");
            addSurface(FROZEN, FULL, COAST, EROSIONS[6], weirdness, 0.0F, "frozen_river");
            addSurface(UNFROZEN, FULL, COAST, EROSIONS[6], weirdness, 0.0F, "river");
            addSurface(Parameter.span(TEMPERATURES[1], TEMPERATURES[2]), FULL,
                    Parameter.span(INLAND, FAR_INLAND), EROSIONS[6], weirdness, 0.0F, "swamp");
            addSurface(FROZEN, FULL, Parameter.span(INLAND, FAR_INLAND),
                    EROSIONS[6], weirdness, 0.0F, "frozen_river");

            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    String badlands = pickMiddleBiomeOrBadlandsIfHot(i, j, weirdness);
                    addSurface(TEMPERATURES[i], HUMIDITIES[j], Parameter.span(MID_INLAND, FAR_INLAND),
                            Parameter.span(EROSIONS[0], EROSIONS[1]), weirdness, 0.0F, badlands);
                }
            }
        }

        private String pickMiddleBiome(int temperature, int humidity, Parameter weirdness) {
            if (weirdness.max < 0L) return MIDDLE[temperature][humidity];
            String variant = MIDDLE_VARIANT[temperature][humidity];
            return variant == null ? MIDDLE[temperature][humidity] : variant;
        }

        private String pickMiddleBiomeOrBadlandsIfHot(int temperature, int humidity, Parameter weirdness) {
            return temperature == 4 ? pickBadlandsBiome(humidity, weirdness)
                    : pickMiddleBiome(temperature, humidity, weirdness);
        }

        private String pickMiddleBiomeOrBadlandsIfHotOrSlopeIfCold(int temperature, int humidity,
                                                                    Parameter weirdness) {
            return temperature == 0 ? pickSlopeBiome(temperature, humidity, weirdness)
                    : pickMiddleBiomeOrBadlandsIfHot(temperature, humidity, weirdness);
        }

        private String maybePickShatteredBiome(int temperature, int humidity,
                                                Parameter weirdness, String fallback) {
            return temperature > 1 && humidity < 4 && weirdness.max >= 0L
                    ? "windswept_savanna" : fallback;
        }

        private String pickShatteredCoastBiome(int temperature, int humidity, Parameter weirdness) {
            String result = weirdness.max >= 0L ? pickMiddleBiome(temperature, humidity, weirdness)
                    : pickBeachBiome(temperature, humidity);
            return maybePickShatteredBiome(temperature, humidity, weirdness, result);
        }

        private String pickBeachBiome(int temperature, int humidity) {
            return temperature == 0 ? "snowy_beach" : temperature == 4 ? "desert" : "beach";
        }

        private String pickBadlandsBiome(int humidity, Parameter weirdness) {
            if (humidity < 2) return weirdness.max < 0L ? "badlands" : "eroded_badlands";
            return humidity < 3 ? "badlands" : "wooded_badlands";
        }

        private String pickPlateauBiome(int temperature, int humidity, Parameter weirdness) {
            if (weirdness.max >= 0L) {
                String variant = PLATEAU_VARIANT[temperature][humidity];
                if (variant != null) return variant;
            }
            return PLATEAU[temperature][humidity];
        }

        private String pickPeakBiome(int temperature, int humidity, Parameter weirdness) {
            if (temperature <= 2) return weirdness.max < 0L ? "jagged_peaks" : "frozen_peaks";
            return temperature == 3 ? "stony_peaks" : pickBadlandsBiome(humidity, weirdness);
        }

        private String pickSlopeBiome(int temperature, int humidity, Parameter weirdness) {
            if (temperature >= 3) return pickPlateauBiome(temperature, humidity, weirdness);
            return humidity <= 1 ? "snowy_slopes" : "grove";
        }

        private String pickExtremeHillsBiome(int temperature, int humidity, Parameter weirdness) {
            String result = EXTREME_HILLS[temperature][humidity];
            return result == null ? pickMiddleBiome(temperature, humidity, weirdness) : result;
        }

        private void addSurface(Parameter temperature, Parameter humidity,
                                Parameter continentalness, Parameter erosion,
                                Parameter weirdness, float offset, String biomeId) {
            if (biomeId == null) return;
            addPoint(temperature, humidity, continentalness, erosion,
                    Parameter.point(0.0F), weirdness, offset, biomeId);
            addPoint(temperature, humidity, continentalness, erosion,
                    Parameter.point(1.0F), weirdness, offset, biomeId);
        }

        private void addPoint(Parameter temperature, Parameter humidity,
                              Parameter continentalness, Parameter erosion,
                              Parameter depth, Parameter weirdness,
                              float offset, String biomeId) {
            points.add(new Entry(temperature, humidity, continentalness,
                    erosion, depth, weirdness, offset, biomeId, points.size()));
        }
    }
}
