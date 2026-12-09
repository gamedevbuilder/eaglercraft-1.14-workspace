package net.minecraft.world.gen.v118;

/** Source-derived 1.18.0 surface-table and exact-nearest-search fixtures. */
public final class Climate118BiomeSamplerTest {
    private static long q(float value) {
        return Climate118BiomeSampler.quantizeCoord(value);
    }

    private static void expect(Climate118BiomeSampler sampler, String label,
                               String expected, float temperature, float humidity,
                               float continentalness, float erosion, float depth,
                               float weirdness) {
        long[] target = {q(temperature), q(humidity), q(continentalness),
                q(erosion), q(depth), q(weirdness)};
        String actual = sampler.findBiomeForTarget(target);
        String brute = sampler.findBiomeForTargetBruteForce(target);
        if (!expected.equals(actual) || !actual.equals(brute)) {
            throw new AssertionError(label + " expected=" + expected + " tree=" + actual
                    + " brute=" + brute);
        }
    }

    public static void main(String[] args) {
        Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(0L, false);
        Climate118BiomeSampler sampler = new Climate118BiomeSampler(0L, terrain);
        if (sampler.getSurfaceParameterPointCount() != 7576) {
            throw new AssertionError("Expected 7,576 1.18.0 surface points, got "
                    + sampler.getSurfaceParameterPointCount());
        }
        if (sampler.getSurfaceBiomeIds().length != 48) {
            throw new AssertionError("Expected 48 distinct 1.18.0 surface biome ids, got "
                    + sampler.getSurfaceBiomeIds().length);
        }

        // Hand-derived target fixtures exercise the major 1.18.0 table branches.
        expect(sampler, "mushroom island", "mushroom_fields", 0.0F, 0.0F,
                -1.1F, 0.0F, 0.0F, 0.0F);
        expect(sampler, "deep frozen ocean", "deep_frozen_ocean", -0.8F, 0.0F,
                -0.8F, 0.0F, 0.0F, 0.0F);
        expect(sampler, "warm ocean", "warm_ocean", 0.8F, 0.0F,
                -0.3F, 0.0F, 0.0F, 0.0F);
        expect(sampler, "frozen river", "frozen_river", -0.8F, 0.0F,
                0.0F, 0.3F, 0.0F, 0.0F);
        expect(sampler, "temperate river", "river", 0.0F, 0.0F,
                0.0F, 0.3F, 0.0F, 0.0F);
        expect(sampler, "hot dry inland", "desert", 0.8F, -0.7F,
                0.4F, 0.1F, 0.0F, -0.8F);
        expect(sampler, "frozen peak", "frozen_peaks", -0.8F, 0.0F,
                0.5F, -0.9F, 0.0F, 0.8F);
        expect(sampler, "cold slope grove", "grove", -0.8F, 0.0F,
                0.0F, -0.9F, 0.0F, 0.3F);

        // Deterministic randomized targets compare the kd/R-tree-style indexed
        // search against the exact full scan and preserve first-entry ties.
        long state = 0x4d595df4d0f33173L;
        long[] target = new long[6];
        for (int i = 0; i < 10000; ++i) {
            for (int axis = 0; axis < 6; ++axis) {
                state ^= state << 13;
                state ^= state >>> 7;
                state ^= state << 17;
                target[axis] = (state % 30001L) - 15000L;
            }
            String indexed = sampler.findBiomeForTarget(target);
            String brute = sampler.findBiomeForTargetBruteForce(target);
            if (!indexed.equals(brute)) {
                throw new AssertionError("Indexed nearest lookup differs at target " + i
                        + ": " + indexed + " != " + brute);
            }
        }

        // Samples are deterministic and the sampler retains the generator's
        // exact Stage 2 terrain sampler instance rather than constructing one.
        long[] first = new long[6];
        long[] second = new long[6];
        sampler.sampleTargetPoint(17, -29, first);
        sampler.sampleTargetPoint(17, -29, second);
        for (int i = 0; i < 6; ++i) {
            if (first[i] != second[i]) throw new AssertionError("Climate target is not deterministic");
        }
        if (sampler.getTerrainSampler() != terrain) {
            throw new AssertionError("Climate sampler did not retain shared Stage 2 terrain sampler");
        }

        System.out.println("PASS: 1.18.0 surface parameter table points="
                + sampler.getSurfaceParameterPointCount() + " uniqueBiomes="
                + sampler.getSurfaceBiomeIds().length + " fixtures=8 indexed-vs-brute=10000");
    }
}
