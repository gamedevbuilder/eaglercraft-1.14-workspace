package net.minecraft.world.gen.v118;


/** 1.18-compatible improved Perlin noise lattice. */
public final class ImprovedNoise118 {
    private static final int[][] GRADIENTS = new int[][] {
            { 1, 1, 0 }, { -1, 1, 0 }, { 1, -1, 0 }, { -1, -1, 0 },
            { 1, 0, 1 }, { -1, 0, 1 }, { 1, 0, -1 }, { -1, 0, -1 },
            { 0, 1, 1 }, { 0, -1, 1 }, { 0, 1, -1 }, { 0, -1, -1 },
            { 1, 1, 0 }, { 0, -1, 1 }, { -1, 1, 0 }, { 0, -1, -1 }
    };

    private final byte[] permutations = new byte[256];
    public final double xo;
    public final double yo;
    public final double zo;

    public ImprovedNoise118(RandomSource118 random) {
        if (random == null) {
            throw new NullPointerException("random");
        }
        xo = random.nextDouble() * 256.0D;
        yo = random.nextDouble() * 256.0D;
        zo = random.nextDouble() * 256.0D;
        for (int i = 0; i < 256; ++i) {
            permutations[i] = (byte)i;
        }
        for (int i = 0; i < 256; ++i) {
            int j = random.nextInt(256 - i);
            byte value = permutations[i];
            permutations[i] = permutations[i + j];
            permutations[i + j] = value;
        }
    }

    public double noise(double x, double y, double z) {
        return noise(x, y, z, 0.0D, 0.0D);
    }

    /**
     * Samples with the optional vertical quantisation used by legacy blended-noise paths.
     * For ordinary 1.18 noise sampling, yScale and yMax are both zero.
     */
    public double noise(double x, double y, double z, double yScale, double yMax) {
        double shiftedX = x + xo;
        double shiftedY = y + yo;
        double shiftedZ = z + zo;
        int cellX = floor(shiftedX);
        int cellY = floor(shiftedY);
        int cellZ = floor(shiftedZ);
        double localX = shiftedX - cellX;
        double localY = shiftedY - cellY;
        double localZ = shiftedZ - cellZ;
        double quantisedY = 0.0D;
        if (yScale != 0.0D) {
            double limitedY = yMax >= 0.0D && yMax < localY ? yMax : localY;
            quantisedY = Math.floor(limitedY / yScale + 1.0E-7F) * yScale;
        }
        return sampleAndLerp(cellX, cellY, cellZ, localX,
                localY - quantisedY, localZ, localY);
    }

    private double sampleAndLerp(int cellX, int cellY, int cellZ,
                                 double localX, double localY,
                                 double localZ, double unquantisedY) {
        int hashX0 = permutation(cellX);
        int hashX1 = permutation(cellX + 1);
        int hashXY00 = permutation(hashX0 + cellY);
        int hashXY01 = permutation(hashX0 + cellY + 1);
        int hashXY10 = permutation(hashX1 + cellY);
        int hashXY11 = permutation(hashX1 + cellY + 1);

        double n000 = grad(permutation(hashXY00 + cellZ), localX, localY, localZ);
        double n100 = grad(permutation(hashXY10 + cellZ), localX - 1.0D, localY, localZ);
        double n010 = grad(permutation(hashXY01 + cellZ), localX, localY - 1.0D, localZ);
        double n110 = grad(permutation(hashXY11 + cellZ), localX - 1.0D, localY - 1.0D, localZ);
        double n001 = grad(permutation(hashXY00 + cellZ + 1), localX, localY, localZ - 1.0D);
        double n101 = grad(permutation(hashXY10 + cellZ + 1), localX - 1.0D, localY, localZ - 1.0D);
        double n011 = grad(permutation(hashXY01 + cellZ + 1), localX, localY - 1.0D, localZ - 1.0D);
        double n111 = grad(permutation(hashXY11 + cellZ + 1), localX - 1.0D, localY - 1.0D, localZ - 1.0D);

        double fadeX = fade(localX);
        double fadeY = fade(unquantisedY);
        double fadeZ = fade(localZ);
        double low = lerp(fadeY,
                lerp(fadeX, n000, n100),
                lerp(fadeX, n010, n110));
        double high = lerp(fadeY,
                lerp(fadeX, n001, n101),
                lerp(fadeX, n011, n111));
        return lerp(fadeZ, low, high);
    }

    private int permutation(int index) {
        return permutations[index & 255] & 255;
    }

    private static double grad(int hash, double x, double y, double z) {
        int[] gradient = GRADIENTS[hash & 15];
        return gradient[0] * x + gradient[1] * y + gradient[2] * z;
    }

    private static int floor(double value) {
        return (int)Math.floor(value);
    }

    private static double fade(double value) {
        return value * value * value * (value * (value * 6.0D - 15.0D) + 10.0D);
    }

    private static double lerp(double t, double start, double end) {
        return start + t * (end - start);
    }
}
