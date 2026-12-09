import it.unimi.dsi.fastutil.ints.IntRBTreeSet;
import net.minecraft.world.gen.v118.BlendedNoise118;
import net.minecraft.world.gen.v118.PositionalRandomFactory118;
import net.minecraft.world.gen.v118.RandomSource118;
import net.minecraft.world.gen.v118.XoroshiroRandomSource118;
import java.util.stream.IntStream;

/** Compares the port to the supplied JAR's actual PerlinNoise/ImprovedNoise classes. */
public final class Vanilla118BlendedNoiseParityTest {
    private static final class VanillaRandomAdapter implements ctq {
        private final RandomSource118 delegate;
        VanillaRandomAdapter(RandomSource118 delegate) { this.delegate = delegate; }
        public ctq a() { return new VanillaRandomAdapter(delegate.fork()); }
        public ctp b() { return new VanillaPositionalAdapter(delegate.forkPositional()); }
        public void setSeed(long seed) { throw new UnsupportedOperationException(); }
        public int nextInt() { return delegate.nextInt(); }
        public int nextInt(int bound) { return delegate.nextInt(bound); }
        public long nextLong() { return delegate.nextLong(); }
        public boolean nextBoolean() { return delegate.nextBoolean(); }
        public float nextFloat() { return delegate.nextFloat(); }
        public double nextDouble() { return delegate.nextDouble(); }
        public double nextGaussian() { throw new UnsupportedOperationException(); }
    }

    private static final class VanillaPositionalAdapter implements ctp {
        private final PositionalRandomFactory118 delegate;
        VanillaPositionalAdapter(PositionalRandomFactory118 delegate) { this.delegate = delegate; }
        public ctq a(String name) { return new VanillaRandomAdapter(delegate.fromHashOf(name)); }
        public ctq a(int x, int y, int z) { return new VanillaRandomAdapter(delegate.at(x, y, z)); }
        public void a(StringBuilder builder) { builder.append("Stage1 exact Xoroshiro positional adapter"); }
    }

    private static double wrap(double value) {
        return value - Math.floor(value / 33554432.0D + 0.5D) * 33554432.0D;
    }

    private static double vanillaBlendedNoise(dhb min, dhb max, dhb main, int x, int y, int z) {
        int cellX = Math.floorDiv(x, 4);
        int cellY = Math.floorDiv(y, 8);
        int cellZ = Math.floorDiv(z, 4);
        double d = 684.412D;
        double e = 684.412D;
        double f = d / 80.0D;
        double g = e / 160.0D;
        double mainSum = 0.0D;
        double scale = 1.0D;
        for (int k = 0; k < 8; ++k) {
            dgy noise = main.a(k);
            if (noise != null) {
                mainSum += noise.a(wrap(cellX * f * scale), wrap(cellY * g * scale),
                        wrap(cellZ * f * scale), g * scale, cellY * g * scale) / scale;
            }
            scale *= 0.5D;
        }
        double selector = (mainSum / 10.0D + 1.0D) / 2.0D;
        boolean skipMin = selector >= 1.0D;
        boolean skipMax = selector <= 0.0D;
        double minSum = 0.0D;
        double maxSum = 0.0D;
        scale = 1.0D;
        for (int k = 0; k < 16; ++k) {
            double sx = wrap(cellX * d * scale);
            double sy = wrap(cellY * e * scale);
            double sz = wrap(cellZ * d * scale);
            double yScale = e * scale;
            double yMax = cellY * yScale;
            if (!skipMin) minSum += min.a(k).a(sx, sy, sz, yScale, yMax) / scale;
            if (!skipMax) maxSum += max.a(k).a(sx, sy, sz, yScale, yMax) / scale;
            scale *= 0.5D;
        }
        double t = Math.max(0.0D, Math.min(1.0D, selector));
        return (minSum / 512.0D + (maxSum / 512.0D - minSum / 512.0D) * t) / 128.0D;
    }

    public static void main(String[] args) {
        long[] seeds = {0L, 1L, 123456789L, -987654321L, 8675309L};
        int[][] coords = {
                {0, 0, 0}, {0, 63, 0}, {12, 72, -92}, {-4096, 8, 312},
                {123456, 128, -654320}, {-17, 255, -31}, {15, 16, 15}
        };
        int cases = 0;
        for (long seed : seeds) {
            PositionalRandomFactory118 root = new XoroshiroRandomSource118(seed).forkPositional();
            ctq terrainRandom = new VanillaRandomAdapter(root.fromHashOf("minecraft:terrain"));
            dhb min = dhb.a(terrainRandom, IntStream.rangeClosed(-15, 0));
            dhb max = dhb.a(terrainRandom, IntStream.rangeClosed(-15, 0));
            dhb main = dhb.a(terrainRandom, IntStream.rangeClosed(-7, 0));
            BlendedNoise118 port = new BlendedNoise118(seed);
            for (int[] p : coords) {
                double expected = vanillaBlendedNoise(min, max, main, p[0], p[1], p[2]);
                double actual = port.calculateNoise(p[0], p[1], p[2]);
                double error = Math.abs(expected - actual);
                if (!(error <= 1.0E-12D)) {
                    throw new AssertionError("BlendedNoise mismatch seed=" + seed + " at "
                            + p[0] + "," + p[1] + "," + p[2] + " vanilla=" + expected
                            + " port=" + actual + " error=" + error);
                }
                ++cases;
            }
        }
        System.out.println("PASS: vanilla 1.18 JAR Perlin/ImprovedNoise blended parity cases=" + cases);
    }
}
