package net.minecraft.world.gen.v118;

import java.util.HashMap;
import java.util.Map;

/** Source-threshold checks for the 2D surface biome/climate/terrain correlation. */
public final class Climate118SurfaceCoherenceTest {
    private static final class Metrics {
        long count;
        long bad;
        double climateSum;
        double heightSum;
        double maxHeight;
        void add(double climate, double height, boolean violation) {
            ++count;
            if (violation) ++bad;
            climateSum += climate;
            heightSum += height;
            maxHeight = Math.max(maxHeight, height);
        }
    }

    private static boolean isOcean(String id) {
        return id.endsWith("_ocean") || "ocean".equals(id);
    }
    private static boolean isRiver(String id) {
        return "river".equals(id) || "frozen_river".equals(id);
    }
    private static boolean isSnow(String id) {
        return "snowy_plains".equals(id) || "ice_spikes".equals(id)
                || "snowy_taiga".equals(id) || "jagged_peaks".equals(id)
                || "frozen_peaks".equals(id) || "snowy_slopes".equals(id)
                || "grove".equals(id) || "snowy_beach".equals(id)
                || "frozen_river".equals(id) || "deep_frozen_ocean".equals(id)
                || "frozen_ocean".equals(id);
    }
    private static boolean isMountain(String id) {
        return "windswept_hills".equals(id) || "windswept_gravelly_hills".equals(id)
                || "windswept_forest".equals(id) || "jagged_peaks".equals(id)
                || "frozen_peaks".equals(id) || "stony_peaks".equals(id)
                || "snowy_slopes".equals(id) || "grove".equals(id);
    }
    private static boolean isDesert(String id) { return "desert".equals(id); }

    private static double surfaceHeight(double[] density) {
        for (int y = density.length - 2; y >= 0; --y) {
            if (density[y] > 0.0D && density[y + 1] <= 0.0D) {
                double t = density[y] / (density[y] - density[y + 1]);
                return (y + t) * Overworld118TerrainSampler.CELL_HEIGHT;
            }
        }
        return density[density.length - 1] > 0.0D ? 256.0D : 0.0D;
    }

    public static void main(String[] args) {
        int size = args.length > 0 ? Integer.parseInt(args[0]) : 256;
        long[] seeds = args.length > 1 ? parseSeeds(args[1]) : new long[]{0L, 12345L, 8675309L};
        for (long seed : seeds) {
            Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(seed, false);
            Climate118BiomeSampler sampler = new Climate118BiomeSampler(seed, terrain);
            Map<String, Metrics> categories = new HashMap<String, Metrics>();
            double[] column = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
            long[] target = new long[6];
            long nullCount = 0;
            for (int z = 0; z < size; ++z) {
                int qz = z - size / 2;
                for (int x = 0; x < size; ++x) {
                    int qx = x - size / 2;
                    sampler.sampleTargetPoint(qx, qz, target);
                    String id = sampler.findBiomeForTarget(target);
                    terrain.fillColumn(column, qx << 2, qz << 2);
                    double height = surfaceHeight(column);
                    double cont = Climate118BiomeSampler.unquantizeCoord(target[2]);
                    double weird = Climate118BiomeSampler.unquantizeCoord(target[5]);
                    double temp = Climate118BiomeSampler.unquantizeCoord(target[0]);
                    if (id == null) ++nullCount;
                    if (isOcean(id)) add(categories, "ocean", cont, height, cont > -0.188D);
                    if (isRiver(id)) add(categories, "river", weird, height, Math.abs(weird) > 0.0501D);
                    if (isSnow(id)) add(categories, "snow", temp, height, temp > 0.2001D);
                    if (isMountain(id)) add(categories, "mountain", cont, height, cont < -0.11D);
                    if (isDesert(id)) add(categories, "desert", cont, height, height > 200.0D);
                }
            }
            Metrics oceans = categories.get("ocean");
            Metrics rivers = categories.get("river");
            Metrics snow = categories.get("snow");
            Metrics mountains = categories.get("mountain");
            Metrics deserts = categories.get("desert");
            if (nullCount != 0L) throw new AssertionError("null biome count=" + nullCount);
            requireNoViolations(seed, "ocean", oceans);
            requireNoViolations(seed, "river", rivers);
            requireNoViolations(seed, "snow", snow);
            double mountainInlandFraction = mountains == null || mountains.count == 0 ? 0.0D
                    : fractionAbove(mountains);
            double desertPeakFraction = deserts == null || deserts.count == 0 ? 0.0D
                    : (double)deserts.bad / (double)deserts.count;
            System.out.println("seed=" + seed + " quartMap=" + size + "x" + size
                    + " oceans=" + fmt(oceans) + " rivers=" + fmt(rivers)
                    + " snow=" + fmt(snow) + " mountains=" + fmt(mountains)
                    + " mountainContinentalness>nearCoast=" + mountainInlandFraction
                    + " desertHeight>200=" + desertPeakFraction);
        }
        System.out.println("PASS: source-defined ocean/river/snow climate envelopes; mountain/desert distributions reported");
    }

    private static double fractionAbove(Metrics metrics) {
        return 1.0D - ((double)metrics.bad / (double)metrics.count);
    }
    private static String fmt(Metrics m) {
        if (m == null) return "none";
        return "{n=" + m.count + ",violations=" + m.bad + ",avgParam="
                + (m.climateSum / m.count) + ",avgHeight=" + (m.heightSum / m.count)
                + ",maxHeight=" + m.maxHeight + "}";
    }
    private static void add(Map<String, Metrics> map, String key, double climate,
                            double height, boolean violation) {
        Metrics value = map.get(key);
        if (value == null) { value = new Metrics(); map.put(key, value); }
        value.add(climate, height, violation);
    }
    private static void requireNoViolations(long seed, String key, Metrics metric) {
        if (metric == null || metric.count == 0L || metric.bad != 0L) {
            throw new AssertionError("seed=" + seed + " invalid " + key + " sample metrics=" + fmt(metric));
        }
    }
    private static long[] parseSeeds(String text) {
        String[] parts = text.split(",");
        long[] result = new long[parts.length];
        for (int i = 0; i < parts.length; ++i) result[i] = Long.parseLong(parts[i].trim());
        return result;
    }
}
