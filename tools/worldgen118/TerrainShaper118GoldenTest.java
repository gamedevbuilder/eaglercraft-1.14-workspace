import net.minecraft.world.gen.v118.TerrainShaper118;

/**
 * Fixed source-derived values from 1.18.0 TerrainShaper.overworld(boolean)
 * and CubicSpline.Multipoint.apply, evaluated at the documented inputs below.
 */
public final class TerrainShaper118GoldenTest {
    private static final float[][] INPUTS = {
            {0.03F, -1.0F, -0.7F},
            {0.25F, -0.5F, 0.56666666F},
            {0.65F, -0.85F, 0.8F},
            {-0.1F, -1.0F, -0.7F},
            {1.0F, -0.5F, 0.8F},
            {-0.16F, 0.2F, 0.4F}
    };

    private static final float[][] NORMAL = {
            {0.311587989F, 6.30000019F, 0.575093925F},
            {0.122179329F, 2.67000008F, 0.0561622456F},
            {0.655515254F, 4.69000006F, 0.113452733F},
            {0.147309959F, 6.30000019F, 0.00838329270F},
            {0.311918199F, 2.67000008F, 0.0368443429F},
            {-0.503750026F, 5.89062500F, 0.0F}
    };

    private static final float[][] AMPLIFIED = {
            {1.16181564F, 0.696902692F, 1.15018785F},
            {0.781915009F, 0.435136914F, 0.112324491F},
            {1.84108639F, 0.605005205F, 0.226905465F},
            {0.832307518F, 0.696902692F, 0.0167665854F},
            {1.14970636F, 0.435136914F, 0.0736886859F},
            {-0.503750026F, 5.89062500F, 0.0F}
    };

    private static void verify(boolean amplified, float[][] expected) {
        TerrainShaper118 terrain = TerrainShaper118.overworld(amplified);
        for (int i = 0; i < INPUTS.length; ++i) {
            float[] input = INPUTS[i];
            TerrainShaper118.Point point = terrain.makePoint(input[0], input[1], input[2]);
            float[] actual = {terrain.offset(point), terrain.factor(point), terrain.jaggedness(point)};
            for (int k = 0; k < actual.length; ++k) {
                float error = Math.abs(actual[k] - expected[i][k]);
                if (!(error <= 1.0E-6F)) {
                    throw new AssertionError("TerrainShaper " + (amplified ? "amplified" : "normal")
                            + " point=" + i + " value=" + k + " expected=" + expected[i][k]
                            + " actual=" + actual[k] + " error=" + error);
                }
            }
            TerrainShaper118.Point repeated = terrain.makePoint(input[0], input[1], input[2]);
            if (Float.floatToIntBits(actual[0]) != Float.floatToIntBits(terrain.offset(repeated))
                    || Float.floatToIntBits(actual[1]) != Float.floatToIntBits(terrain.factor(repeated))
                    || Float.floatToIntBits(actual[2]) != Float.floatToIntBits(terrain.jaggedness(repeated))) {
                throw new AssertionError("TerrainShaper was not repeatable at point " + i);
            }
        }
    }

    public static void main(String[] args) {
        verify(false, NORMAL);
        verify(true, AMPLIFIED);
        System.out.println("PASS: Stage 1 TerrainShaper normal/amplified source golden values (12 points)");
    }
}
