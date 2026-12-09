package com.google.common.collect;
import java.util.stream.Collector;
import java.util.stream.Collectors;
public final class ImmutableList {
 private ImmutableList() {}
 public static <T> Collector<T, ?, java.util.List<T>> toImmutableList() { return Collectors.toList(); }
}
