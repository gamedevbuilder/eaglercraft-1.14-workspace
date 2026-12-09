package it.unimi.dsi.fastutil.doubles;

public final class DoubleArrayList implements DoubleList {
    private double[] values;
    private int size;

    public DoubleArrayList(double[] initial) {
        values = initial.clone();
        size = initial.length;
    }

    @Override public int size() { return size; }
    @Override public double getDouble(int index) { return values[index]; }
    public void add(int index, double value) {
        ensure(size + 1);
        System.arraycopy(values, index, values, index + 1, size - index);
        values[index] = value;
        ++size;
    }
    public double set(int index, double value) {
        double old = values[index];
        values[index] = value;
        return old;
    }
    private void ensure(int needed) {
        if (needed > values.length) {
            double[] expanded = new double[Math.max(needed, values.length * 2 + 1)];
            System.arraycopy(values, 0, expanded, 0, size);
            values = expanded;
        }
    }
    @Override public DoubleListIterator iterator() {
        return new DoubleListIterator() {
            private int index;
            public boolean hasNext() { return index < size; }
            public int nextIndex() { return index; }
            public double nextDouble() { return values[index++]; }
        };
    }
}
