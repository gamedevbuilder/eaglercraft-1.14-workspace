import net.minecraft.world.gen.v118.Overworld118TerrainSampler;

/** Reproducibility/slide tests for the Y=0..256 terrain-only 1.18 sampler. */
public final class Overworld118TerrainSamplerTest {
    private static void assertBits(String what, double a, double b) {
        if (Double.doubleToLongBits(a) != Double.doubleToLongBits(b)) {
            throw new AssertionError(what + " not bit-repeatable: " + a + " vs " + b);
        }
    }

    private static void assertBits(String what, float a, float b) {
        if (Float.floatToIntBits(a) != Float.floatToIntBits(b)) {
            throw new AssertionError(what + " not bit-repeatable: " + a + " vs " + b);
        }
    }

    private static void verify(long seed, boolean amplified, int x, int z) {
        Overworld118TerrainSampler sampler = new Overworld118TerrainSampler(seed, amplified);
        float[] terrainA = new float[3];
        float[] terrainB = new float[3];
        sampler.getTerrainParameters(x, z, terrainA);
        sampler.getTerrainParameters(x, z, terrainB);
        for (int i = 0; i < 3; ++i) {
            assertBits("terrain parameter " + i, terrainA[i], terrainB[i]);
        }
        double[] columnA = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
        double[] columnB = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
        sampler.fillColumn(columnA, x, z);
        sampler.fillColumn(columnB, x, z);
        for (int i = 0; i < columnA.length; ++i) {
            assertBits("column density yCell=" + i, columnA[i], columnB[i]);
            if (Double.isNaN(columnA[i]) || Double.isInfinite(columnA[i])) {
                throw new AssertionError("non-finite density at yCell=" + i);
            }
        }
        double expectedFloor = amplified ? 0.4D : 0.1171875D;
        assertBits("bottom slide target", expectedFloor, columnA[0]);
        assertBits("top slide target", -0.078125D, columnA[Overworld118TerrainSampler.CELL_COUNT_Y]);
    }

    public static void main(String[] args) {
        verify(0L, false, 0, 0);
        verify(123456789L, false, -4096, 312);
        verify(8675309L, false, 123456, -654320);
        verify(0L, true, 0, 0);
        verify(-987654321L, true, -17, -31);
        verify(8675309L, true, 24576, 32768);
        System.out.println("PASS: 1.18 terrain column reproducibility and Y=0/256 slides (6 cases)");
    }
}
