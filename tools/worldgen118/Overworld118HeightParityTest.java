import net.minecraft.world.gen.v118.Overworld118TerrainSampler;

/**
 * Checks the inherited 1.14 NoiseChunkGenerator makeBase/func_222529_a
 * interpolation contract against the new 1.18 column samples. Both engine
 * paths call func_222548_a through func_222547_b; this test mirrors their
 * respective interpolation expressions and block/heightmap thresholds.
 */
public final class Overworld118HeightParityTest {
    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    // Same argument order and evaluation order as MathHelper.lerp2/lerp3
    // used by NoiseChunkGenerator.func_222529_a.
    private static double heightQueryLerp2(double y, double x,
                                            double b000, double b001,
                                            double b100, double b101) {
        return lerp(x, lerp(y, b000, b001), lerp(y, b100, b101));
    }

    private static double heightQueryLerp3(double y, double x, double z,
                                            double b000, double t000,
                                            double b100, double t100,
                                            double b010, double t010,
                                            double b110, double t110) {
        return lerp(z,
                heightQueryLerp2(y, x, b000, t000, b100, t100),
                heightQueryLerp2(y, x, b010, t010, b110, t110));
    }

    // Mirrors makeBase's vertical -> X -> Z interpolation sequence.
    private static double makeBaseLerp(double y, double x, double z,
                                       double b000, double t000,
                                       double b100, double t100,
                                       double b010, double t010,
                                       double b110, double t110) {
        double z0x0 = lerp(y, b000, t000);
        double z0x1 = lerp(y, b100, t100);
        double z1x0 = lerp(y, b010, t010);
        double z1x1 = lerp(y, b110, t110);
        double z0 = lerp(x, z0x0, z0x1);
        double z1 = lerp(x, z1x0, z1x1);
        return lerp(z, z0, z1);
    }

    private static void verify(long seed, boolean amplified, int blockX, int blockZ) {
        Overworld118TerrainSampler sampler = new Overworld118TerrainSampler(seed, amplified);
        int cellX = Math.floorDiv(blockX, 4);
        int cellZ = Math.floorDiv(blockZ, 4);
        int x0 = cellX * 4;
        int z0 = cellZ * 4;
        double xFraction = (double)Math.floorMod(blockX, 4) / 4.0D;
        double zFraction = (double)Math.floorMod(blockZ, 4) / 4.0D;
        double[] c00 = new double[33];
        double[] c10 = new double[33];
        double[] c01 = new double[33];
        double[] c11 = new double[33];
        sampler.fillColumn(c00, x0, z0);
        sampler.fillColumn(c10, x0 + 4, z0);
        sampler.fillColumn(c01, x0, z0 + 4);
        sampler.fillColumn(c11, x0 + 4, z0 + 4);

        int makeBaseOceanFloor = 0;
        int heightQueryOceanFloor = 0;
        int makeBaseWorldSurface = 0;
        int heightQueryWorldSurface = 0;
        for (int cellY = 31; cellY >= 0; --cellY) {
            for (int partY = 7; partY >= 0; --partY) {
                double yFraction = (double)partY / 8.0D;
                double makeBaseDensity = makeBaseLerp(yFraction, xFraction, zFraction,
                        c00[cellY], c00[cellY + 1],
                        c10[cellY], c10[cellY + 1],
                        c01[cellY], c01[cellY + 1],
                        c11[cellY], c11[cellY + 1]);
                double heightQueryDensity = heightQueryLerp3(yFraction, xFraction, zFraction,
                        c00[cellY], c00[cellY + 1],
                        c10[cellY], c10[cellY + 1],
                        c01[cellY], c01[cellY + 1],
                        c11[cellY], c11[cellY + 1]);
                if (Double.doubleToLongBits(makeBaseDensity)
                        != Double.doubleToLongBits(heightQueryDensity)) {
                    throw new AssertionError("makeBase/height-query density mismatch at y="
                            + (cellY * 8 + partY));
                }
                int y = cellY * 8 + partY;
                if (makeBaseDensity > 0.0D && makeBaseOceanFloor == 0) {
                    makeBaseOceanFloor = y + 1;
                }
                if (heightQueryDensity > 0.0D && heightQueryOceanFloor == 0) {
                    heightQueryOceanFloor = y + 1;
                }
                if ((makeBaseDensity > 0.0D || y < 63) && makeBaseWorldSurface == 0) {
                    makeBaseWorldSurface = y + 1;
                }
                if ((heightQueryDensity > 0.0D || y < 63) && heightQueryWorldSurface == 0) {
                    heightQueryWorldSurface = y + 1;
                }
            }
        }
        if (makeBaseOceanFloor != heightQueryOceanFloor
                || makeBaseWorldSurface != heightQueryWorldSurface) {
            throw new AssertionError("makeBase/height-query height mismatch");
        }
    }

    public static void main(String[] args) {
        verify(0L, false, 0, 0);
        verify(123456789L, false, -1, 3);
        verify(8675309L, false, 31, -37);
        verify(-987654321L, true, -17, -31);
        verify(8675309L, true, 24575, 32771);
        System.out.println("PASS: makeBase/func_222529_a density and heightmap interpolation parity (5 cases)");
    }
}
