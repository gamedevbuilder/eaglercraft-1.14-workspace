package net.minecraft.world.gen.v118;

/**
 * 1.18 overworld terrain-shaping splines (continentalness, erosion and ridges).
 * No 1.18 registries, codecs, biome classes or world-height assumptions are used.
 */
public final class TerrainShaper118 {
    private static final float GLOBAL_OFFSET = -0.50375F;
    private static final ToFloatFunction118<Float> IDENTITY = value -> value;

    private final CubicSpline118<Point> offsetSampler;
    private final CubicSpline118<Point> factorSampler;
    private final CubicSpline118<Point> jaggednessSampler;

    private TerrainShaper118(CubicSpline118<Point> offsetSampler,
                             CubicSpline118<Point> factorSampler,
                             CubicSpline118<Point> jaggednessSampler) {
        this.offsetSampler = offsetSampler;
        this.factorSampler = factorSampler;
        this.jaggednessSampler = jaggednessSampler;
    }

    public static TerrainShaper118 overworld(boolean amplified) {
        ToFloatFunction118<Float> offsetTransform = amplified
                ? TerrainShaper118::amplifiedOffset : IDENTITY;
        ToFloatFunction118<Float> factorTransform = amplified
                ? TerrainShaper118::amplifiedFactor : IDENTITY;
        ToFloatFunction118<Float> jaggednessTransform = amplified
                ? TerrainShaper118::amplifiedJaggedness : IDENTITY;

        CubicSpline118<Point> beach = buildErosionOffsetSpline(
                -0.15F, 0.0F, 0.0F, 0.1F, 0.0F, -0.03F,
                false, false, offsetTransform);
        CubicSpline118<Point> low = buildErosionOffsetSpline(
                -0.1F, 0.03F, 0.1F, 0.1F, 0.01F, -0.03F,
                false, false, offsetTransform);
        CubicSpline118<Point> mid = buildErosionOffsetSpline(
                -0.1F, 0.03F, 0.1F, 0.7F, 0.01F, -0.03F,
                true, true, offsetTransform);
        CubicSpline118<Point> high = buildErosionOffsetSpline(
                -0.05F, 0.03F, 0.1F, 1.0F, 0.01F, 0.01F,
                true, true, offsetTransform);

        CubicSpline118<Point> offset = CubicSpline118.builder(Coordinate.CONTINENTS, offsetTransform)
                .addPoint(-1.1F, 0.044F, 0.0F)
                .addPoint(-1.02F, -0.2222F, 0.0F)
                .addPoint(-0.51F, -0.2222F, 0.0F)
                .addPoint(-0.44F, -0.12F, 0.0F)
                .addPoint(-0.18F, -0.12F, 0.0F)
                .addPoint(-0.16F, beach, 0.0F)
                .addPoint(-0.15F, beach, 0.0F)
                .addPoint(-0.1F, low, 0.0F)
                .addPoint(0.25F, mid, 0.0F)
                .addPoint(1.0F, high, 0.0F)
                .build();

        CubicSpline118<Point> factor = CubicSpline118.builder(Coordinate.CONTINENTS, IDENTITY)
                .addPoint(-0.19F, 3.95F, 0.0F)
                .addPoint(-0.15F, getErosionFactor(6.25F, true, IDENTITY), 0.0F)
                .addPoint(-0.1F, getErosionFactor(5.47F, true, factorTransform), 0.0F)
                .addPoint(0.03F, getErosionFactor(5.08F, true, factorTransform), 0.0F)
                .addPoint(0.06F, getErosionFactor(4.69F, false, factorTransform), 0.0F)
                .build();

        CubicSpline118<Point> jaggedness = CubicSpline118.builder(Coordinate.CONTINENTS, jaggednessTransform)
                .addPoint(-0.11F, 0.0F, 0.0F)
                .addPoint(0.03F, buildErosionJaggednessSpline(
                        1.0F, 0.5F, 0.0F, 0.0F, jaggednessTransform), 0.0F)
                .addPoint(0.65F, buildErosionJaggednessSpline(
                        1.0F, 1.0F, 1.0F, 0.0F, jaggednessTransform), 0.0F)
                .build();

        return new TerrainShaper118(offset, factor, jaggedness);
    }

    public Point makePoint(float continents, float erosion, float weirdness) {
        return new Point(continents, erosion, peaksAndValleys(weirdness), weirdness);
    }

    public float offset(Point point) {
        return offsetSampler.apply(point) + GLOBAL_OFFSET;
    }

    public float factor(Point point) {
        return factorSampler.apply(point);
    }

    public float jaggedness(Point point) {
        return jaggednessSampler.apply(point);
    }

    public CubicSpline118<Point> offsetSampler() {
        return offsetSampler;
    }

    public CubicSpline118<Point> factorSampler() {
        return factorSampler;
    }

    public CubicSpline118<Point> jaggednessSampler() {
        return jaggednessSampler;
    }

    public static float peaksAndValleys(float weirdness) {
        return -(Math.abs(Math.abs(weirdness) - 0.6666667F) - 0.33333334F) * 3.0F;
    }

    private static float amplifiedOffset(float value) {
        return value < 0.0F ? value : value * 2.0F;
    }

    private static float amplifiedFactor(float value) {
        return 1.25F - 6.25F / (value + 5.0F);
    }

    private static float amplifiedJaggedness(float value) {
        return value * 2.0F;
    }

    private static CubicSpline118<Point> buildErosionJaggednessSpline(
            float lowRidgeAmplitude, float highRidgeAmplitude,
            float lowWeirdnessAmplitude, float highWeirdnessAmplitude,
            ToFloatFunction118<Float> transform) {
        CubicSpline118<Point> low = buildRidgeJaggednessSpline(
                lowRidgeAmplitude, lowWeirdnessAmplitude, transform);
        CubicSpline118<Point> high = buildRidgeJaggednessSpline(
                highRidgeAmplitude, highWeirdnessAmplitude, transform);
        return CubicSpline118.builder(Coordinate.EROSION, transform)
                .addPoint(-1.0F, low, 0.0F)
                .addPoint(-0.78F, high, 0.0F)
                .addPoint(-0.5775F, high, 0.0F)
                .addPoint(-0.375F, 0.0F, 0.0F)
                .build();
    }

    private static CubicSpline118<Point> buildRidgeJaggednessSpline(
            float ridgeAmplitude, float weirdnessAmplitude,
            ToFloatFunction118<Float> transform) {
        float lowerPeak = peaksAndValleys(0.4F);
        float upperPeak = peaksAndValleys(0.56666666F);
        float midpoint = (lowerPeak + upperPeak) / 2.0F;
        CubicSpline118.Builder<Point> builder = CubicSpline118.builder(Coordinate.RIDGES, transform)
                .addPoint(lowerPeak, 0.0F, 0.0F);
        builder.addPoint(midpoint,
                weirdnessAmplitude > 0.0F
                        ? buildWeirdnessJaggednessSpline(weirdnessAmplitude, transform)
                        : CubicSpline118.constant(0.0F),
                0.0F);
        builder.addPoint(1.0F,
                ridgeAmplitude > 0.0F
                        ? buildWeirdnessJaggednessSpline(ridgeAmplitude, transform)
                        : CubicSpline118.constant(0.0F),
                0.0F);
        return builder.build();
    }

    private static CubicSpline118<Point> buildWeirdnessJaggednessSpline(
            float amplitude, ToFloatFunction118<Float> transform) {
        return CubicSpline118.builder(Coordinate.WEIRDNESS, transform)
                .addPoint(-0.01F, 0.63F * amplitude, 0.0F)
                .addPoint(0.01F, 0.3F * amplitude, 0.0F)
                .build();
    }

    private static CubicSpline118<Point> getErosionFactor(
            float targetFactor, boolean shattered, ToFloatFunction118<Float> transform) {
        CubicSpline118<Point> base = CubicSpline118.builder(Coordinate.WEIRDNESS, transform)
                .addPoint(-0.2F, 6.3F, 0.0F)
                .addPoint(0.2F, targetFactor, 0.0F)
                .build();

        CubicSpline118.Builder<Point> builder = CubicSpline118.builder(Coordinate.EROSION, transform)
                .addPoint(-0.6F, base, 0.0F)
                .addPoint(-0.5F, CubicSpline118.builder(Coordinate.WEIRDNESS, transform)
                        .addPoint(-0.05F, 6.3F, 0.0F)
                        .addPoint(0.05F, 2.67F, 0.0F).build(), 0.0F)
                .addPoint(-0.35F, base, 0.0F)
                .addPoint(-0.25F, base, 0.0F)
                .addPoint(-0.1F, CubicSpline118.builder(Coordinate.WEIRDNESS, transform)
                        .addPoint(-0.05F, 2.67F, 0.0F)
                        .addPoint(0.05F, 6.3F, 0.0F).build(), 0.0F)
                .addPoint(0.03F, base, 0.0F);

        if (shattered) {
            CubicSpline118<Point> weirdness = CubicSpline118.builder(Coordinate.WEIRDNESS, transform)
                    .addPoint(0.0F, targetFactor, 0.0F)
                    .addPoint(0.1F, 0.625F, 0.0F)
                    .build();
            CubicSpline118<Point> ridges = CubicSpline118.builder(Coordinate.RIDGES, transform)
                    .addPoint(-0.9F, targetFactor, 0.0F)
                    .addPoint(-0.69F, weirdness, 0.0F)
                    .build();
            builder.addPoint(0.35F, targetFactor, 0.0F)
                    .addPoint(0.45F, ridges, 0.0F)
                    .addPoint(0.55F, ridges, 0.0F)
                    .addPoint(0.62F, targetFactor, 0.0F);
        } else {
            CubicSpline118<Point> positiveRidge = CubicSpline118.builder(Coordinate.RIDGES, transform)
                    .addPoint(-0.7F, base, 0.0F)
                    .addPoint(-0.15F, 1.37F, 0.0F)
                    .build();
            CubicSpline118<Point> negativeRidge = CubicSpline118.builder(Coordinate.RIDGES, transform)
                    .addPoint(0.45F, base, 0.0F)
                    .addPoint(0.7F, 1.56F, 0.0F)
                    .build();
            builder.addPoint(0.05F, negativeRidge, 0.0F)
                    .addPoint(0.4F, negativeRidge, 0.0F)
                    .addPoint(0.45F, positiveRidge, 0.0F)
                    .addPoint(0.55F, positiveRidge, 0.0F)
                    .addPoint(0.58F, targetFactor, 0.0F);
        }
        return builder.build();
    }

    private static CubicSpline118<Point> buildErosionOffsetSpline(
            float ridgeFloor, float lowSlope, float valleyHeight,
            float mountainScale, float highSlope, float edgeOffset,
            boolean includeSharpPeaks, boolean preferHighPeaks,
            ToFloatFunction118<Float> transform) {
        CubicSpline118<Point> strongMountain = buildMountainRidgeSpline(
                lerp(mountainScale, 0.6F, 1.5F), preferHighPeaks, transform);
        CubicSpline118<Point> mediumMountain = buildMountainRidgeSpline(
                lerp(mountainScale, 0.6F, 1.0F), preferHighPeaks, transform);
        CubicSpline118<Point> lowMountain = buildMountainRidgeSpline(mountainScale, preferHighPeaks, transform);
        CubicSpline118<Point> ridgeA = ridgeSpline(ridgeFloor - 0.15F,
                0.5F * mountainScale, 0.5F * mountainScale,
                0.5F * mountainScale, 0.6F * mountainScale, 0.5F, transform);
        CubicSpline118<Point> ridgeB = ridgeSpline(ridgeFloor,
                highSlope * mountainScale, lowSlope * mountainScale,
                0.5F * mountainScale, 0.6F * mountainScale, 0.5F, transform);
        CubicSpline118<Point> ridgeC = ridgeSpline(ridgeFloor,
                highSlope, highSlope, lowSlope, valleyHeight, 0.5F, transform);
        CubicSpline118<Point> ridgeD = ridgeSpline(ridgeFloor,
                highSlope, highSlope, lowSlope, valleyHeight, 0.5F, transform);
        CubicSpline118<Point> steepRidge = CubicSpline118.builder(Coordinate.RIDGES, transform)
                .addPoint(-1.0F, ridgeFloor, 0.0F)
                .addPoint(-0.4F, ridgeC, 0.0F)
                .addPoint(0.0F, valleyHeight + 0.07F, 0.0F)
                .build();
        CubicSpline118<Point> finalRidge = ridgeSpline(-0.02F,
                edgeOffset, edgeOffset, lowSlope, valleyHeight, 0.0F, transform);

        CubicSpline118.Builder<Point> builder = CubicSpline118.builder(Coordinate.EROSION, transform)
                .addPoint(-0.85F, strongMountain, 0.0F)
                .addPoint(-0.7F, mediumMountain, 0.0F)
                .addPoint(-0.4F, lowMountain, 0.0F)
                .addPoint(-0.35F, ridgeA, 0.0F)
                .addPoint(-0.1F, ridgeB, 0.0F)
                .addPoint(0.2F, ridgeC, 0.0F);
        if (includeSharpPeaks) {
            builder.addPoint(0.4F, ridgeD, 0.0F)
                    .addPoint(0.45F, steepRidge, 0.0F)
                    .addPoint(0.55F, steepRidge, 0.0F)
                    .addPoint(0.58F, ridgeD, 0.0F);
        }
        return builder.addPoint(0.7F, finalRidge, 0.0F).build();
    }

    private static CubicSpline118<Point> buildMountainRidgeSpline(
            float mountainScale, boolean preferHighPeaks,
            ToFloatFunction118<Float> transform) {
        CubicSpline118.Builder<Point> builder = CubicSpline118.builder(Coordinate.RIDGES, transform);
        float left = mountainContinentalness(-1.0F, mountainScale, -0.7F);
        float right = mountainContinentalness(1.0F, mountainScale, -0.7F);
        float zeroPoint = calculateMountainRidgeZeroContinentalnessPoint(mountainScale);
        if (-0.65F < zeroPoint && zeroPoint < 1.0F) {
            float inner = mountainContinentalness(-0.65F, mountainScale, -0.7F);
            float shoulder = mountainContinentalness(-0.75F, mountainScale, -0.7F);
            float leftSlope = calculateSlope(left, shoulder, -1.0F, -0.75F);
            builder.addPoint(-1.0F, left, leftSlope)
                    .addPoint(-0.75F, shoulder, 0.0F)
                    .addPoint(-0.65F, inner, 0.0F);
            float atZero = mountainContinentalness(zeroPoint, mountainScale, -0.7F);
            float rightSlope = calculateSlope(atZero, right, zeroPoint, 1.0F);
            builder.addPoint(zeroPoint - 0.01F, atZero, 0.0F)
                    .addPoint(zeroPoint, atZero, rightSlope)
                    .addPoint(1.0F, right, rightSlope);
        } else {
            float slope = calculateSlope(left, right, -1.0F, 1.0F);
            if (preferHighPeaks) {
                builder.addPoint(-1.0F, Math.max(0.2F, left), 0.0F)
                        .addPoint(0.0F, lerp(0.5F, left, right), slope);
            } else {
                builder.addPoint(-1.0F, left, slope);
            }
            builder.addPoint(1.0F, right, slope);
        }
        return builder.build();
    }

    private static float mountainContinentalness(float ridge, float mountainScale, float lowerLimit) {
        float upperShift = 1.17F;
        float reciprocalRange = 0.46082947F;
        float upperScale = 1.0F - (1.0F - mountainScale) * 0.5F;
        float lowerScale = 0.5F * (1.0F - mountainScale);
        float translated = (ridge + upperShift) * reciprocalRange;
        float continentalness = translated * upperScale - lowerScale;
        return ridge < lowerLimit
                ? Math.max(continentalness, -0.2222F)
                : Math.max(continentalness, 0.0F);
    }

    private static float calculateMountainRidgeZeroContinentalnessPoint(float mountainScale) {
        float upperScale = 1.0F - (1.0F - mountainScale) * 0.5F;
        float lowerScale = 0.5F * (1.0F - mountainScale);
        return lowerScale / (0.46082947F * upperScale) - 1.17F;
    }

    private static CubicSpline118<Point> ridgeSpline(
            float startValue, float secondValue, float thirdValue,
            float fourthValue, float endValue, float minimumSlope,
            ToFloatFunction118<Float> transform) {
        float firstSlope = Math.max(0.5F * (secondValue - startValue), minimumSlope);
        float middleSlope = 5.0F * (thirdValue - secondValue);
        return CubicSpline118.builder(Coordinate.RIDGES, transform)
                .addPoint(-1.0F, startValue, firstSlope)
                .addPoint(-0.4F, secondValue, Math.min(firstSlope, middleSlope))
                .addPoint(0.0F, thirdValue, middleSlope)
                .addPoint(0.4F, fourthValue, 2.0F * (fourthValue - thirdValue))
                .addPoint(1.0F, endValue, 0.7F * (endValue - fourthValue))
                .build();
    }

    private static float calculateSlope(float startValue, float endValue,
                                        float startX, float endX) {
        return (endValue - startValue) / (endX - startX);
    }

    private static float lerp(float amount, float start, float end) {
        return start + amount * (end - start);
    }

    public static final class Point {
        private float continents;
        private float erosion;
        private float ridges;
        private float weirdness;

        public Point(float continents, float erosion, float ridges, float weirdness) {
            set(continents, erosion, ridges, weirdness);
        }

        void set(float continents, float erosion, float ridges, float weirdness) {
            this.continents = continents;
            this.erosion = erosion;
            this.ridges = ridges;
            this.weirdness = weirdness;
        }

        public float continents() {
            return continents;
        }

        public float erosion() {
            return erosion;
        }

        public float ridges() {
            return ridges;
        }

        public float weirdness() {
            return weirdness;
        }
    }

    private enum Coordinate implements ToFloatFunction118<Point> {
        CONTINENTS(Point::continents),
        EROSION(Point::erosion),
        WEIRDNESS(Point::weirdness),
        RIDGES(Point::ridges);

        private final ToFloatFunction118<Point> getter;

        Coordinate(ToFloatFunction118<Point> getter) {
            this.getter = getter;
        }

        @Override
        public float apply(Point point) {
            return getter.apply(point);
        }
    }
}
