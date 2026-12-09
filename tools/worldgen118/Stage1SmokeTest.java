import net.minecraft.world.gen.v118.CubicSpline118;
import net.minecraft.world.gen.v118.ImprovedNoise118;
import net.minecraft.world.gen.v118.NormalNoise118;
import net.minecraft.world.gen.v118.PerlinNoise118;
import net.minecraft.world.gen.v118.XoroshiroRandomSource118;
import net.minecraft.world.gen.v118.TerrainShaper118;

/** Small deterministic smoke test for the isolated 1.18 noise/spline port. */
public final class Stage1SmokeTest {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void finite(String label, double value) {
        require(!Double.isNaN(value) && !Double.isInfinite(value),
                label + " was not finite: " + value);
        System.out.println(label + "=" + value);
    }

    public static void main(String[] args) {
        ImprovedNoise118 improvedA = new ImprovedNoise118(new XoroshiroRandomSource118(123456789L));
        ImprovedNoise118 improvedB = new ImprovedNoise118(new XoroshiroRandomSource118(123456789L));
        double improved = improvedA.noise(12.25D, 63.5D, -91.75D);
        double improvedRepeat = improvedB.noise(12.25D, 63.5D, -91.75D);
        finite("improved", improved);
        require(Double.doubleToLongBits(improved) == Double.doubleToLongBits(improvedRepeat),
                "ImprovedNoise must be repeatable for a fixed seed");

        PerlinNoise118 perlinA = new PerlinNoise118(new XoroshiroRandomSource118(987654321L), -3,
                1.0D, 0.5D, 0.25D, 0.125D);
        PerlinNoise118 perlinB = new PerlinNoise118(new XoroshiroRandomSource118(987654321L), -3,
                1.0D, 0.5D, 0.25D, 0.125D);
        double perlin = perlinA.getValue(1234.5D, 65.0D, -987.25D);
        finite("perlin", perlin);
        require(Double.doubleToLongBits(perlin)
                        == Double.doubleToLongBits(perlinB.getValue(1234.5D, 65.0D, -987.25D)),
                "PerlinNoise must be repeatable for a fixed seed");

        NormalNoise118 normalA = NormalNoise118.forWorldSeed(314159265L, "minecraft:temperature", -4,
                1.0D, 1.0D, 0.5D, 0.25D);
        NormalNoise118 normalB = NormalNoise118.forWorldSeed(314159265L, "minecraft:temperature", -4,
                1.0D, 1.0D, 0.5D, 0.25D);
        double normal = normalA.getValue(444.25D, 70.0D, -888.75D);
        finite("normal", normal);
        require(Double.doubleToLongBits(normal)
                        == Double.doubleToLongBits(normalB.getValue(444.25D, 70.0D, -888.75D)),
                "NormalNoise must be repeatable for a fixed seed");

        CubicSpline118<Float> spline = CubicSpline118.<Float>builder(value -> value)
                .addPoint(0.0F, 0.0F, 0.0F)
                .addPoint(1.0F, 1.0F, 0.0F)
                .build();
        require(Math.abs(spline.apply(0.5F) - 0.5F) < 1.0E-6F,
                "Cubic spline midpoint should interpolate to 0.5");

        TerrainShaper118 normalTerrain = TerrainShaper118.overworld(false);
        TerrainShaper118 amplifiedTerrain = TerrainShaper118.overworld(true);
        float[][] points = {
                {-1.0F, -0.5F, -0.8F},
                {-0.15F, 0.0F, -0.1F},
                {0.25F, -0.2F, 0.55F},
                {0.8F, 0.4F, 0.9F},
                {1.0F, 1.0F, -1.0F}
        };
        for (int i = 0; i < points.length; ++i) {
            TerrainShaper118.Point p = normalTerrain.makePoint(
                    points[i][0], points[i][1], points[i][2]);
            TerrainShaper118.Point q = amplifiedTerrain.makePoint(
                    points[i][0], points[i][1], points[i][2]);
            finite("terrain.offset." + i, normalTerrain.offset(p));
            finite("terrain.factor." + i, normalTerrain.factor(p));
            finite("terrain.jaggedness." + i, normalTerrain.jaggedness(p));
            finite("terrain.amplified.offset." + i, amplifiedTerrain.offset(q));
            finite("terrain.amplified.factor." + i, amplifiedTerrain.factor(q));
            finite("terrain.amplified.jaggedness." + i, amplifiedTerrain.jaggedness(q));
        }

        System.out.println("PASS: Stage 1 noise/spline smoke tests");
    }
}
