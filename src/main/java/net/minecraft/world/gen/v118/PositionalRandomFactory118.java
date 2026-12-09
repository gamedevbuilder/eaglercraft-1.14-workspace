package net.minecraft.world.gen.v118;

/** Named and coordinate-derived random streams used by 1.18 world generation. */
public interface PositionalRandomFactory118 {
    RandomSource118 fromHashOf(String name);

    RandomSource118 at(int x, int y, int z);
}
