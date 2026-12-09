import net.minecraft.world.gen.v118.NormalNoise118;
import net.minecraft.world.gen.v118.PositionalRandomFactory118;
import net.minecraft.world.gen.v118.RandomSource118;
import net.minecraft.world.gen.v118.XoroshiroRandomSource118;

/** Exact per-field climate NormalNoise parity against the supplied 1.18 client JAR. */
public final class Vanilla118ClimateNoiseParityTest {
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

    private static final class NoiseSpec {
        final String key;
        final int firstOctave;
        final double[] amplitudes;
        NoiseSpec(String key, int firstOctave, double... amplitudes) {
            this.key = key;
            this.firstOctave = firstOctave;
            this.amplitudes = amplitudes;
        }
    }

    private static void compare(NoiseSpec spec, long seed, double[] coordinates, int[] count) {
        PositionalRandomFactory118 root = new XoroshiroRandomSource118(seed).forkPositional();
        dha vanilla = dha.a(new VanillaRandomAdapter(root.fromHashOf("minecraft:" + spec.key)),
                spec.firstOctave, spec.amplitudes);
        NormalNoise118 port = NormalNoise118.forWorldSeed(seed, spec.key,
                spec.firstOctave, spec.amplitudes);
        for (int i = 0; i < coordinates.length; i += 3) {
            double expected = vanilla.a(coordinates[i], coordinates[i + 1], coordinates[i + 2]);
            double actual = port.getValue(coordinates[i], coordinates[i + 1], coordinates[i + 2]);
            double error = Math.abs(expected - actual);
            if (!(error <= 1.0E-12D)) {
                throw new AssertionError(spec.key + " seed=" + seed + " sample=" + (i / 3)
                        + " jar=" + expected + " port=" + actual + " error=" + error);
            }
            ++count[0];
        }
    }

    public static void main(String[] args) {
        NoiseSpec[] noises = {
                new NoiseSpec("temperature", -10, 1.5D, 0.0D, 1.0D, 0.0D, 0.0D, 0.0D),
                new NoiseSpec("vegetation", -8, 1.0D, 1.0D, 0.0D, 0.0D, 0.0D, 0.0D),
                new NoiseSpec("continentalness", -9, 1.0D, 1.0D, 2.0D, 2.0D, 2.0D, 1.0D, 1.0D, 1.0D, 1.0D),
                new NoiseSpec("erosion", -9, 1.0D, 1.0D, 0.0D, 1.0D, 1.0D, 0.0D),
                new NoiseSpec("ridge", -7, 1.0D, 2.0D, 1.0D, 0.0D, 0.0D, 0.0D, 0.0D)
        };
        long[] seeds = {0L, 1L, 123456789L, -987654321L, 8675309L};
        double[] coordinates = {
                0.0D, 0.0D, 0.0D,
                12.25D, 70.5D, -91.75D,
                -4096.125D, 8.0D, 312.875D,
                123456.75D, 127.0D, -654321.5D
        };
        int[] count = {0};
        for (long seed : seeds) {
            for (NoiseSpec noise : noises) {
                compare(noise, seed, coordinates, count);
            }
        }
        System.out.println("PASS: supplied 1.18 JAR exact climate NormalNoise parity fields=5 cases=" + count[0]);
    }
}
