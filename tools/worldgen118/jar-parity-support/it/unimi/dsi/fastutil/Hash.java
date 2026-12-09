package it.unimi.dsi.fastutil;
public interface Hash {
    interface Strategy<K> { int hashCode(K object); boolean equals(K first, K second); }
}
