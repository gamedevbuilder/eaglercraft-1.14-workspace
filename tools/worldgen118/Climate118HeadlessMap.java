package net.minecraft.world.gen.v118;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Headless Stage 3 diagnostic renderer. Each image pixel is one 4x4 biome
 * quart; the paired height pixel is the sampled 1.18 terrain column at that
 * quart's block origin. Run with: java ... Climate118HeadlessMap [size] [seed,...] [outdir]
 */
public final class Climate118HeadlessMap {
    private static final Map<String, Integer> BIOME_COLORS = new HashMap<String, Integer>();

    static {
        color("plains", 0x91B85B); color("sunflower_plains", 0xB9C85D);
        color("snowy_plains", 0xD7E6E8); color("ice_spikes", 0xB6DCE8);
        color("desert", 0xE4CD83); color("swamp", 0x526B42);
        color("forest", 0x397A45); color("flower_forest", 0x8BAE59);
        color("birch_forest", 0x91A96A); color("dark_forest", 0x294E37);
        color("old_growth_birch_forest", 0xA2BA70);
        color("old_growth_pine_taiga", 0x496F55);
        color("old_growth_spruce_taiga", 0x345D4A);
        color("taiga", 0x65865A); color("snowy_taiga", 0xA1B7A3);
        color("savanna", 0xB4A34D); color("savanna_plateau", 0x9B8741);
        color("windswept_savanna", 0xC17C4F);
        color("windswept_hills", 0x777E70); color("windswept_gravelly_hills", 0x999B91);
        color("windswept_forest", 0x4F7160);
        color("jungle", 0x287A42); color("sparse_jungle", 0x578B4E);
        color("bamboo_jungle", 0x5DA34D);
        color("badlands", 0xB96A38); color("eroded_badlands", 0xCE8554);
        color("wooded_badlands", 0xA65E39); color("meadow", 0x87B96A);
        color("grove", 0xB3C6B0); color("snowy_slopes", 0xD4DEE0);
        color("frozen_peaks", 0xEAF0F2); color("jagged_peaks", 0xD0DCE0);
        color("stony_peaks", 0x888B82);
        color("river", 0x4E8CC6); color("frozen_river", 0xB2D9E8);
        color("beach", 0xD8C788); color("snowy_beach", 0xDCE5E6);
        color("stony_shore", 0x767E7D);
        color("warm_ocean", 0x3D9B8C); color("lukewarm_ocean", 0x398C9D);
        color("deep_lukewarm_ocean", 0x286C8A); color("ocean", 0x326E9C);
        color("deep_ocean", 0x234E81); color("cold_ocean", 0x447DAA);
        color("deep_cold_ocean", 0x2B5D89); color("frozen_ocean", 0x8FBBCB);
        color("deep_frozen_ocean", 0x638FAF); color("mushroom_fields", 0xA36CA6);
    }

    private static void color(String name, int rgb) { BIOME_COLORS.put(name, rgb); }

    private static int heightColor(double y) {
        if (y < 63.0D) {
            double t = Math.max(0.0D, Math.min(1.0D, (y + 64.0D) / 127.0D));
            return blend(0x132E58, 0x78AFC2, t);
        }
        if (y < 78.0D) return blend(0xC6B77D, 0x719C53, (y - 63.0D) / 15.0D);
        if (y < 120.0D) return blend(0x719C53, 0x5E7651, (y - 78.0D) / 42.0D);
        if (y < 180.0D) return blend(0x5E7651, 0x817D73, (y - 120.0D) / 60.0D);
        return blend(0x817D73, 0xF0F3F4, Math.min(1.0D, (y - 180.0D) / 75.0D));
    }

    private static int blend(int a, int b, double t) {
        int r = (int)(((a >> 16) & 255) * (1.0D - t) + ((b >> 16) & 255) * t);
        int g = (int)(((a >> 8) & 255) * (1.0D - t) + ((b >> 8) & 255) * t);
        int bl = (int)((a & 255) * (1.0D - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static double surfaceHeight(double[] densities) {
        for (int y = densities.length - 2; y >= 0; --y) {
            double lower = densities[y];
            double upper = densities[y + 1];
            if (lower > 0.0D && upper <= 0.0D) {
                double t = lower / (lower - upper);
                return y * Overworld118TerrainSampler.CELL_HEIGHT
                        + t * Overworld118TerrainSampler.CELL_HEIGHT;
            }
        }
        return densities[densities.length - 1] > 0.0D ? 256.0D : 0.0D;
    }

    public static void main(String[] args) throws Exception {
        int size = args.length > 0 ? Integer.parseInt(args[0]) : 2048;
        String[] seedText = args.length > 1 ? args[1].split(",") : new String[]{"0", "12345", "8675309"};
        File out = new File(args.length > 2 ? args[2] : "worldgen118-stage3-maps");
        if (size < 16 || size > 4096) throw new IllegalArgumentException("size must be 16..4096");
        if (!out.exists() && !out.mkdirs()) throw new IllegalStateException("Cannot create " + out);

        for (String text : seedText) {
            long seed = Long.parseLong(text.trim());
            boolean amplified = false;
            Overworld118TerrainSampler terrain = new Overworld118TerrainSampler(seed, amplified);
            Climate118BiomeSampler climate = new Climate118BiomeSampler(seed, terrain);
            RiverField118 riverField = new RiverField118(seed, terrain);
            BufferedImage biomes = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            BufferedImage heights = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            BufferedImage hydrology = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            double[] density = new double[Overworld118TerrainSampler.COLUMN_SAMPLE_COUNT];
            double[] river = new double[RiverField118.OUTPUT_SIZE];
            Map<String, Integer> counts = new HashMap<String, Integer>();
            int riverPixels = 0;
            int lakePixels = 0;
            long start = System.nanoTime();

            for (int z = 0; z < size; ++z) {
                int quartZ = z - size / 2;
                for (int x = 0; x < size; ++x) {
                    int quartX = x - size / 2;
                    String id = climate.sampleBiomeId(quartX, quartZ);
                    Integer rgb = BIOME_COLORS.get(id);
                    if (rgb == null) throw new IllegalStateException("No map colour for 1.18 biome id " + id);
                    biomes.setRGB(x, z, rgb.intValue());
                    Integer old = counts.get(id);
                    counts.put(id, old == null ? 1 : old + 1);

                    int blockX = (quartX << 2) + 2;
                    int blockZ = (quartZ << 2) + 2;
                    terrain.fillColumn(density, blockX, blockZ);
                    double height = surfaceHeight(density);
                    heights.setRGB(x, z, heightColor(height));
                    riverField.sample(blockX, blockZ, river);
                    if (riverField.isRiverBiome(river)) {
                        hydrology.setRGB(x, z, 0x286FA8);
                        ++riverPixels;
                    } else if (river[4] >= 0.62D) {
                        hydrology.setRGB(x, z, 0x39A6B8);
                        ++lakePixels;
                    } else {
                        hydrology.setRGB(x, z, heightColor(height));
                    }
                }
            }

            String stem = "seed-" + seed + "-" + size;
            File biomeFile = new File(out, stem + "-biomes.png");
            File heightFile = new File(out, stem + "-height.png");
            File hydrologyFile = new File(out, stem + "-hydrology.png");
            ImageIO.write(biomes, "png", biomeFile);
            ImageIO.write(heights, "png", heightFile);
            ImageIO.write(hydrology, "png", hydrologyFile);
            long elapsed = System.nanoTime() - start;
            System.out.println("seed=" + seed + " size=" + size + " pixels=" + ((long)size * size)
                    + " elapsedMs=" + (elapsed / 1_000_000.0D)
                    + " biomes=" + counts.size() + " counts=" + counts
                    + " riverPixels=" + riverPixels + " lakePixels=" + lakePixels
                    + " biomePng=" + biomeFile.getAbsolutePath()
                    + " heightPng=" + heightFile.getAbsolutePath()
                    + " hydrologyPng=" + hydrologyFile.getAbsolutePath());
        }
    }
}
