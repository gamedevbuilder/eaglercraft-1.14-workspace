package net.minecraft.world.gen.v118;

/** Minecraft 1.18's xoroshiro128++ generator (64-bit state and output). */
final class Xoroshiro128PlusPlus118 {
    private long seedLo;
    private long seedHi;

    Xoroshiro128PlusPlus118(long seedLo, long seedHi) {
        if ((seedLo | seedHi) == 0L) {
            seedLo = -7046029254386353131L;
            seedHi = 7640891576956012809L;
        }
        this.seedLo = seedLo;
        this.seedHi = seedHi;
    }

    long nextLong() {
        long lo = seedLo;
        long hi = seedHi;
        long result = Long.rotateLeft(lo + hi, 17) + lo;
        hi ^= lo;
        seedLo = Long.rotateLeft(lo, 49) ^ hi ^ (hi << 21);
        seedHi = Long.rotateLeft(hi, 28);
        return result;
    }
}
