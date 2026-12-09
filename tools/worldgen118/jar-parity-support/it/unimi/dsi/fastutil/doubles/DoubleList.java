package it.unimi.dsi.fastutil.doubles;

public interface DoubleList {
    int size();
    double getDouble(int index);
    double set(int index, double value);
    DoubleListIterator iterator();
    default java.util.stream.Stream<Double> stream() {
        return java.util.stream.IntStream.range(0, size()).mapToObj(this::getDouble);
    }
}
