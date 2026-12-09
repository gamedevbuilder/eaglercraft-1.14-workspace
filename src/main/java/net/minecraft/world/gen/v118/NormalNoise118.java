package net.minecraft.world.gen.v118;


/** Two independently forked Perlin octave stacks combined as 1.18 NormalNoise. */
public final class NormalNoise118 {
    private static final double INPUT_FACTOR = 1.0181268882175227D;

    private final double valueFactor;
    private final PerlinNoise118 first;
    private final PerlinNoise118 second;
    private final int firstOctave;
    private final double[] amplitudes;

    public NormalNoise118(RandomSource118 random, int firstOctave, double... amplitudes) {
        if (random == null || amplitudes == null) {
            throw new NullPointerException("random and amplitudes are required");
        }
        this.firstOctave = firstOctave;
        this.amplitudes = amplitudes.clone();
        first = new PerlinNoise118(random, firstOctave, amplitudes);
        second = new PerlinNoise118(random, firstOctave, amplitudes);

        int firstNonZero = Integer.MAX_VALUE;
        int lastNonZero = Integer.MIN_VALUE;
        for (int i = 0; i < amplitudes.length; ++i) {
            if (amplitudes[i] != 0.0D) {
                firstNonZero = Math.min(firstNonZero, i);
                lastNonZero = Math.max(lastNonZero, i);
            }
        }
        if (firstNonZero == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("NormalNoise requires at least one non-zero amplitude");
        }
        int octaveSpan = lastNonZero - firstNonZero;
        double expectedDeviation = 0.1D * (1.0D + 1.0D / (double)(octaveSpan + 1));
        valueFactor = (1.0D / 6.0D) / expectedDeviation;
    }

    public double getValue(double x, double y, double z) {
        double scaledX = x * INPUT_FACTOR;
        double scaledY = y * INPUT_FACTOR;
        double scaledZ = z * INPUT_FACTOR;
        return (first.getValue(x, y, z) + second.getValue(scaledX, scaledY, scaledZ)) * valueFactor;
    }

    /**
     * Creates a noise instance with the default (non-legacy) Minecraft 1.18
     * Overworld seed path. A short name such as "continentalness" is mapped
     * to its default minecraft namespace before positional hashing.
     */
    public static NormalNoise118 forWorldSeed(long worldSeed, String noiseName,
                                               int firstOctave, double... amplitudes) {
        if (noiseName == null || noiseName.length() == 0) {
            throw new IllegalArgumentException("A noise registry name is required");
        }
        String key = noiseName.indexOf(':') >= 0 ? noiseName : "minecraft:" + noiseName;
        PositionalRandomFactory118 root = new XoroshiroRandomSource118(worldSeed).forkPositional();
        return new NormalNoise118(root.fromHashOf(key), firstOctave, amplitudes);
    }

    public int firstOctave() {
        return firstOctave;
    }

    public double[] amplitudes() {
        return amplitudes.clone();
    }
}
