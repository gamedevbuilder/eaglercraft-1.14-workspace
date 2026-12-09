package net.minecraft.world.gen.v118;

/** Small primitive-function contract used by the 1.18 terrain splines. */
@FunctionalInterface
public interface ToFloatFunction118<T> {
    float apply(T value);
}
