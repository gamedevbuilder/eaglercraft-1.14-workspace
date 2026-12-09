import net.minecraft.world.gen.v118.NormalNoise118;
import net.minecraft.world.gen.v118.PositionalRandomFactory118;
import net.minecraft.world.gen.v118.RandomSource118;
import net.minecraft.world.gen.v118.XoroshiroRandomSource118;

/** Runs the supplied vanilla 1.18 JAR's NormalNoise class as the golden oracle. */
public final class Vanilla118ParityTest {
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

    private static void assertNear(String label, double expected, double actual) {
        double error = Math.abs(expected - actual);
        if (!(error <= 1.0E-12D)) {
            throw new AssertionError(label + " mismatch: vanilla=" + expected
                    + ", port=" + actual + ", absError=" + error);
        }
        System.out.println(label + " vanilla=" + expected + " port=" + actual + " absError=" + error);
    }

    public static void main(String[] args) {
        long[] seeds = {0L, 1L, 123456789L, -987654321L, 8675309L};
        double[][] coords = {
                {0.0D, 63.0D, 0.0D},
                {12.25D, 70.5D, -91.75D},
                {-4096.125D, 8.0D, 312.875D},
                {123456.75D, 127.0D, -654321.5D}
        };
        double[] amplitudes = {1.0D, 1.0D, 0.5D, 0.25D, 0.0D, 0.125D};
        int firstOctave = -4;
        String[] noiseKeys = {"minecraft:temperature", "minecraft:continentalness", "minecraft:erosion"};
        int cases = 0;
        for (long seed : seeds) {
            PositionalRandomFactory118 root = new XoroshiroRandomSource118(seed).forkPositional();
            for (String key : noiseKeys) {
                dha vanilla = dha.a(new VanillaRandomAdapter(root.fromHashOf(key)), firstOctave, amplitudes);
                NormalNoise118 port = NormalNoise118.forWorldSeed(seed, key, firstOctave, amplitudes);
                for (int i = 0; i < coords.length; ++i) {
                    double[] c = coords[i];
                    assertNear("seed=" + seed + " key=" + key + " coord=" + i,
                            vanilla.a(c[0], c[1], c[2]), port.getValue(c[0], c[1], c[2]));
                    ++cases;
                }
            }
        }
        System.out.println("PASS: vanilla 1.18 JAR NormalNoise parity cases=" + cases);
    }
}
