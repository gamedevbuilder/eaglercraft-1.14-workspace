package com.mojang.datafixers.util;

public final class Pair<F, S> {
    private final F first;
    private final S second;
    private Pair(F first, S second) { this.first = first; this.second = second; }
    public static <F, S> Pair<F, S> of(F first, S second) { return new Pair<F, S>(first, second); }
    public F getFirst() { return first; }
    public S getSecond() { return second; }
}
