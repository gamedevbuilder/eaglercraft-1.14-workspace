package net.minecraft.world.gen.v118;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Piecewise cubic Hermite spline used by Minecraft 1.18 terrain shaping.
 * This implementation is deliberately standalone and uses only Java 11 APIs.
 */
public interface CubicSpline118<T> {
    float apply(T value);

    static <T> CubicSpline118<T> constant(float value) {
        return new Constant<T>(value);
    }

    static <T> Builder<T> builder(ToFloatFunction118<T> coordinate) {
        return new Builder<T>(coordinate, value -> value);
    }

    static <T> Builder<T> builder(ToFloatFunction118<T> coordinate,
                                  ToFloatFunction118<Float> valueTransformer) {
        return new Builder<T>(coordinate, valueTransformer);
    }

    final class Constant<T> implements CubicSpline118<T> {
        private final float value;

        public Constant(float value) {
            this.value = value;
        }

        @Override
        public float apply(T ignored) {
            return value;
        }

        public float value() {
            return value;
        }
    }

    final class Multipoint<T> implements CubicSpline118<T> {
        private final ToFloatFunction118<T> coordinate;
        private final float[] locations;
        private final List<CubicSpline118<T>> values;
        private final float[] derivatives;

        public Multipoint(ToFloatFunction118<T> coordinate, float[] locations,
                          List<CubicSpline118<T>> values, float[] derivatives) {
            if (locations.length == 0 || locations.length != values.size()
                    || locations.length != derivatives.length) {
                throw new IllegalArgumentException("Spline point arrays must be non-empty and equal length");
            }
            this.coordinate = coordinate;
            this.locations = locations.clone();
            this.values = Collections.unmodifiableList(new ArrayList<CubicSpline118<T>>(values));
            this.derivatives = derivatives.clone();
            for (int i = 1; i < this.locations.length; ++i) {
                if (!(this.locations[i] > this.locations[i - 1])) {
                    throw new IllegalArgumentException("Spline locations must be strictly ascending");
                }
            }
        }

        @Override
        public float apply(T object) {
            float x = coordinate.apply(object);
            int low = 0;
            int high = locations.length;
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (x < locations[mid]) {
                    high = mid;
                } else {
                    low = mid + 1;
                }
            }
            int index = low - 1;
            int last = locations.length - 1;
            if (index < 0) {
                return values.get(0).apply(object) + derivatives[0] * (x - locations[0]);
            }
            if (index == last) {
                return values.get(last).apply(object) + derivatives[last] * (x - locations[last]);
            }

            float start = locations[index];
            float end = locations[index + 1];
            float span = end - start;
            float t = (x - start) / span;
            float startValue = values.get(index).apply(object);
            float endValue = values.get(index + 1).apply(object);
            float delta = endValue - startValue;
            float tangentStart = derivatives[index] * span - delta;
            float tangentEnd = -derivatives[index + 1] * span + delta;
            return lerp(t, startValue, endValue)
                    + t * (1.0F - t) * lerp(t, tangentStart, tangentEnd);
        }

        public float[] locations() {
            return locations.clone();
        }

        private static float lerp(float t, float a, float b) {
            return a + t * (b - a);
        }
    }

    final class Builder<T> {
        private final ToFloatFunction118<T> coordinate;
        private final ToFloatFunction118<Float> valueTransformer;
        private final List<Float> locations = new ArrayList<Float>();
        private final List<CubicSpline118<T>> values = new ArrayList<CubicSpline118<T>>();
        private final List<Float> derivatives = new ArrayList<Float>();

        private Builder(ToFloatFunction118<T> coordinate,
                        ToFloatFunction118<Float> valueTransformer) {
            if (coordinate == null || valueTransformer == null) {
                throw new NullPointerException("Spline functions must not be null");
            }
            this.coordinate = coordinate;
            this.valueTransformer = valueTransformer;
        }

        public Builder<T> addPoint(float location, float value, float derivative) {
            return addPoint(location, new Constant<T>(valueTransformer.apply(value)), derivative);
        }

        public Builder<T> addPoint(float location, CubicSpline118<T> value, float derivative) {
            if (value == null) {
                throw new NullPointerException("Spline value must not be null");
            }
            int size = locations.size();
            if (size > 0 && location <= locations.get(size - 1)) {
                throw new IllegalArgumentException("Spline points must be registered in ascending order");
            }
            locations.add(location);
            values.add(value);
            derivatives.add(derivative);
            return this;
        }

        public CubicSpline118<T> build() {
            if (locations.isEmpty()) {
                throw new IllegalStateException("Cannot build an empty spline");
            }
            float[] locationArray = new float[locations.size()];
            float[] derivativeArray = new float[derivatives.size()];
            for (int i = 0; i < locationArray.length; ++i) {
                locationArray[i] = locations.get(i);
                derivativeArray[i] = derivatives.get(i);
            }
            return new Multipoint<T>(coordinate, locationArray, values, derivativeArray);
        }
    }

    static float lerp(float t, float start, float end) {
        return start + t * (end - start);
    }
}
