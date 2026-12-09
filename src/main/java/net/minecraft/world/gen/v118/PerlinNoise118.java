package net.minecraft.world.gen.v118;


/** Octave stack used by Minecraft 1.18 NormalNoise. */
public final class PerlinNoise118 {
    private static final double WRAP_PERIOD = 33554432.0D;

    private final ImprovedNoise118[] levels;
    private final int firstOctave;
    private final double[] amplitudes;
    private final double lowestFrequencyValueFactor;
    private final double lowestFrequencyInputFactor;

    public PerlinNoise118(RandomSource118 random, int firstOctave, double... amplitudes) {
        if (random == null || amplitudes == null) {
            throw new NullPointerException("random and amplitudes are required");
        }
        if (amplitudes.length == 0) {
            throw new IllegalArgumentException("At least one octave amplitude is required");
        }
        this.firstOctave = firstOctave;
        this.amplitudes = amplitudes.clone();
        this.levels = new ImprovedNoise118[amplitudes.length];

        // Vanilla 1.18: each Perlin stack forks a positional factory, then
        // derives each non-zero octave from the MD5 hash of "octave_<n>".
        PositionalRandomFactory118 positionalRandom = random.forkPositional();
        for (int i = 0; i < amplitudes.length; ++i) {
            if (amplitudes[i] != 0.0D) {
                int octave = firstOctave + i;
                levels[i] = new ImprovedNoise118(positionalRandom.fromHashOf("octave_" + octave));
            }
        }

        int firstIndex = -firstOctave;
        lowestFrequencyInputFactor = Math.pow(2.0D, (double)(-firstIndex));
        lowestFrequencyValueFactor = Math.pow(2.0D, (double)(amplitudes.length - 1))
                / (Math.pow(2.0D, (double)amplitudes.length) - 1.0D);
    }


    /**
     * Builds the legacy octave stack used only by vanilla 1.18 BlendedNoise.
     * Unlike NormalNoise's named-octave positional seeding, this consumes one
     * sequential random stream in descending octave order.
     */
    public static PerlinNoise118 createLegacyForBlendedNoise(RandomSource118 random, int octaveCount) {
        if (random == null) {
            throw new NullPointerException("random");
        }
        if (octaveCount < 1) {
            throw new IllegalArgumentException("At least one legacy octave is required");
        }
        int firstOctave = 1 - octaveCount;
        ImprovedNoise118[] levels = new ImprovedNoise118[octaveCount];
        double[] amplitudes = new double[octaveCount];
        for (int i = 0; i < octaveCount; ++i) {
            amplitudes[i] = 1.0D;
        }
        // Vanilla's legacy constructor creates the highest octave first and
        // then consumes the same stream while filling lower-octave entries.
        for (int i = octaveCount - 1; i >= 0; --i) {
            levels[i] = new ImprovedNoise118(random);
        }
        return new PerlinNoise118(levels, firstOctave, amplitudes);
    }

    private PerlinNoise118(ImprovedNoise118[] levels, int firstOctave, double[] amplitudes) {
        this.firstOctave = firstOctave;
        this.levels = levels;
        this.amplitudes = amplitudes;
        int firstIndex = -firstOctave;
        this.lowestFrequencyInputFactor = Math.pow(2.0D, (double)(-firstIndex));
        this.lowestFrequencyValueFactor = Math.pow(2.0D, (double)(amplitudes.length - 1))
                / (Math.pow(2.0D, (double)amplitudes.length) - 1.0D);
    }

    public double getValue(double x, double y, double z) {
        return getValue(x, y, z, 0.0D, 0.0D, false);
    }

    public double getValue(double x, double y, double z,
                           double yScale, double yMax, boolean useNoiseYOffset) {
        double total = 0.0D;
        double inputFactor = lowestFrequencyInputFactor;
        double valueFactor = lowestFrequencyValueFactor;
        for (int i = 0; i < levels.length; ++i) {
            ImprovedNoise118 level = levels[i];
            if (level != null) {
                double sampleY = useNoiseYOffset ? -level.yo : wrap(y * inputFactor);
                double sample = level.noise(wrap(x * inputFactor), sampleY,
                        wrap(z * inputFactor), yScale * inputFactor, yMax * inputFactor);
                total += amplitudes[i] * sample * valueFactor;
            }
            inputFactor *= 2.0D;
            valueFactor *= 0.5D;
        }
        return total;
    }

    public ImprovedNoise118 getOctaveNoise(int octaveIndexFromHighest) {
        return levels[levels.length - 1 - octaveIndexFromHighest];
    }

    public int firstOctave() {
        return firstOctave;
    }

    public double[] amplitudes() {
        return amplitudes.clone();
    }

    public static double wrap(double value) {
        return value - Math.floor(value / WRAP_PERIOD + 0.5D) * WRAP_PERIOD;
    }
}
