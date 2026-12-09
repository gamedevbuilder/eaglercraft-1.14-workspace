package net.minecraft.world.gen.v118;

import net.lax1dude.eaglercraft.crypto.MD5Digest;

/**
 * Vanilla 1.18 XoroshiroRandomSource, including its MD5-based positional
 * factory. This avoids relying on java.util.Random for 1.18 worldgen streams.
 */
public final class XoroshiroRandomSource118 implements RandomSource118 {
    private static final long GOLDEN_RATIO_64 = -7046029254386353131L;
    private static final long SILVER_RATIO_64 = 7640891576956012809L;
    private static final float FLOAT_UNIT = 5.9604645E-8F;
    private static final double DOUBLE_UNIT = 1.1102230246251565E-16D;

    private Xoroshiro128PlusPlus118 random;

    /** Creates a vanilla 1.18 Xoroshiro source from a 64-bit world seed. */
    public XoroshiroRandomSource118(long seed) {
        long lo = seed ^ SILVER_RATIO_64;
        long hi = lo + GOLDEN_RATIO_64;
        random = new Xoroshiro128PlusPlus118(mixStafford13(lo), mixStafford13(hi));
    }

    /** Creates a source from the exact two 64-bit state words. */
    XoroshiroRandomSource118(long seedLo, long seedHi) {
        random = new Xoroshiro128PlusPlus118(seedLo, seedHi);
    }

    private static long mixStafford13(long value) {
        value = (value ^ (value >>> 30)) * -4658895280553007687L;
        value = (value ^ (value >>> 27)) * -7723592293110705685L;
        return value ^ (value >>> 31);
    }

    @Override
    public RandomSource118 fork() {
        return new XoroshiroRandomSource118(random.nextLong(), random.nextLong());
    }

    @Override
    public PositionalRandomFactory118 forkPositional() {
        return new XoroshiroPositionalRandomFactory118(random.nextLong(), random.nextLong());
    }

    @Override
    public int nextInt() {
        return (int)random.nextLong();
    }

    @Override
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("Bound must be positive");
        }
        long unsigned = nextInt() & 0xffffffffL;
        long product = unsigned * (long)bound;
        long low = product & 0xffffffffL;
        if (low < (long)bound) {
            long threshold = (0x100000000L - (long)bound) % (long)bound;
            while (low < threshold) {
                unsigned = nextInt() & 0xffffffffL;
                product = unsigned * (long)bound;
                low = product & 0xffffffffL;
            }
        }
        return (int)(product >>> 32);
    }

    @Override
    public long nextLong() {
        return random.nextLong();
    }

    @Override
    public boolean nextBoolean() {
        return (random.nextLong() & 1L) != 0L;
    }

    @Override
    public float nextFloat() {
        return (float)(nextBits(24)) * FLOAT_UNIT;
    }

    @Override
    public double nextDouble() {
        return (double)nextBits(53) * DOUBLE_UNIT;
    }

    private long nextBits(int bits) {
        return random.nextLong() >>> (64 - bits);
    }

    private static final class XoroshiroPositionalRandomFactory118 implements PositionalRandomFactory118 {
        private final long seedLo;
        private final long seedHi;

        private XoroshiroPositionalRandomFactory118(long seedLo, long seedHi) {
            this.seedLo = seedLo;
            this.seedHi = seedHi;
        }

        @Override
        public RandomSource118 fromHashOf(String name) {
            if (name == null) {
                throw new NullPointerException("name");
            }
            byte[] input;
            try {
                input = name.getBytes("UTF-8");
            } catch (java.io.UnsupportedEncodingException ex) {
                throw new IllegalStateException("UTF-8 is unavailable", ex);
            }
            MD5Digest md5 = new MD5Digest();
            md5.update(input, 0, input.length);
            byte[] hash = new byte[16];
            md5.doFinal(hash, 0);
            long hashLo = readLongBigEndian(hash, 0);
            long hashHi = readLongBigEndian(hash, 8);
            return new XoroshiroRandomSource118(hashLo ^ seedLo, hashHi ^ seedHi);
        }

        @Override
        public RandomSource118 at(int x, int y, int z) {
            long value = (long)x * 3129871L ^ (long)z * 116129781L ^ (long)y;
            value = value * value * 42317861L + value * 11L;
            long coordinateSeed = value >> 16;
            return new XoroshiroRandomSource118(coordinateSeed ^ seedLo, seedHi);
        }

        private static long readLongBigEndian(byte[] bytes, int offset) {
            return ((long)(bytes[offset] & 255) << 56)
                    | ((long)(bytes[offset + 1] & 255) << 48)
                    | ((long)(bytes[offset + 2] & 255) << 40)
                    | ((long)(bytes[offset + 3] & 255) << 32)
                    | ((long)(bytes[offset + 4] & 255) << 24)
                    | ((long)(bytes[offset + 5] & 255) << 16)
                    | ((long)(bytes[offset + 6] & 255) << 8)
                    | (long)(bytes[offset + 7] & 255);
        }
    }
}
