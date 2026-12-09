package net.minecraft.world.gen.v118;

/** Minimal Java 11/TeaVM-safe subset of Minecraft 1.18 RandomSource. */
public interface RandomSource118 {
    RandomSource118 fork();

    PositionalRandomFactory118 forkPositional();

    int nextInt();

    int nextInt(int bound);

    long nextLong();

    boolean nextBoolean();

    float nextFloat();

    double nextDouble();
}
