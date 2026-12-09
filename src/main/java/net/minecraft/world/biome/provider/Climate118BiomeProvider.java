package net.minecraft.world.biome.provider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.lax1dude.eaglercraft.Random;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biomes;
import net.minecraft.world.gen.feature.structure.Structure;
import net.minecraft.world.gen.v118.Climate118BiomeSampler;
import net.minecraft.world.gen.v118.RiverConfig118;
import net.minecraft.world.gen.v118.RiverField118;
import net.minecraft.world.gen.v118.Overworld118TerrainSampler;

/**
 * 1.18 multi-noise surface climate provider adapted to 1.14's 2D biome model.
 * The provider samples one biome per 4x4 X/Z quart and caches 4x4 quart cells
 * per chunk. It is used only by the promoted Default / Amplified generators;
 * the legacy layered provider remains untouched for every other world type.
 */
public final class Climate118BiomeProvider extends BiomeProvider {
    private static final int CACHE_SIZE = 128;

    private final Overworld118TerrainSampler terrainSampler;
    private final Climate118BiomeSampler climateSampler;
    private final RiverField118 riverField;
    private final ChunkBiomeCache[] chunkCache = new ChunkBiomeCache[CACHE_SIZE];
    private final Biome[] surfaceBiomes;
    private ChunkBiomeCache lastCache;
    private final List<Biome> spawnBiomes = new ArrayList<Biome>(32);
    private long cacheClock;

    public Climate118BiomeProvider(long worldSeed, Overworld118TerrainSampler terrainSampler) {
        if (terrainSampler == null) {
            throw new NullPointerException("terrainSampler");
        }
        this.terrainSampler = terrainSampler;
        this.climateSampler = new Climate118BiomeSampler(worldSeed, terrainSampler);
        this.riverField = new RiverField118(worldSeed, terrainSampler);
        for (int i = 0; i < chunkCache.length; ++i) {
            chunkCache[i] = new ChunkBiomeCache();
        }

        String[] surfaceIds = climateSampler.getSurfaceBiomeIds();
        List<Biome> biomeList = new ArrayList<Biome>(surfaceIds.length);
        for (String surfaceId : surfaceIds) {
            Biome biome = mapBiomeId(surfaceId);
            if (biome != null && !biomeList.contains(biome)) {
                biomeList.add(biome);
                topBlocksCache.add(biome.getSurfaceBuilderConfig().getTop());
            }
        }
        this.surfaceBiomes = biomeList.toArray(new Biome[biomeList.size()]);
        buildSpawnBiomeList();
    }

    public Overworld118TerrainSampler getTerrainSampler() {
        return terrainSampler;
    }

    public RiverField118 getRiverField() {
        return riverField;
    }

    public Climate118BiomeSampler getClimateSampler() {
        return climateSampler;
    }

    /** Block X and block Z (the second base-class argument is named y). */
    @Override
    public Biome getBiome(int x, int z) {
        return getQuartBiome(x >> 2, z >> 2);
    }

    /**
     * Returns a block-resolution array, as expected by the 1.14 chunk biome
     * storage and map/structure callers. Four-by-four block columns resolve to
     * the same cached quart biome.
     */
    @Override
    public Biome[] getBiomes(int x, int z, int width, int length, boolean cacheFlag) {
        if (width <= 0 || length <= 0) {
            return new Biome[0];
        }
        Biome[] result = new Biome[width * length];
        int index = 0;
        for (int dz = 0; dz < length; ++dz) {
            int quartZ = (z + dz) >> 2;
            for (int dx = 0; dx < width; ++dx) {
                result[index++] = getQuartBiome((x + dx) >> 2, quartZ);
            }
        }
        return result;
    }

    @Override
    public Set<Biome> getBiomesInSquare(int centerX, int centerZ, int sideLength) {
        int minX = (centerX - sideLength) >> 2;
        int minZ = (centerZ - sideLength) >> 2;
        int maxX = (centerX + sideLength) >> 2;
        int maxZ = (centerZ + sideLength) >> 2;
        Set<Biome> result = new HashSet<Biome>();
        for (int quartZ = minZ; quartZ <= maxZ; ++quartZ) {
            for (int quartX = minX; quartX <= maxX; ++quartX) {
                result.add(getQuartBiome(quartX, quartZ));
            }
        }
        return result;
    }

    @Override
    public BlockPos findBiomePosition(int x, int z, int range, List<Biome> biomes, Random random) {
        if (biomes == null || biomes.isEmpty()) {
            return null;
        }
        int minX = (x - range) >> 2;
        int minZ = (z - range) >> 2;
        int maxX = (x + range) >> 2;
        int maxZ = (z + range) >> 2;
        BlockPos result = null;
        int matches = 0;
        for (int quartZ = minZ; quartZ <= maxZ; ++quartZ) {
            for (int quartX = minX; quartX <= maxX; ++quartX) {
                if (biomes.contains(getQuartBiome(quartX, quartZ))) {
                    if (result == null || random.nextInt(matches + 1) == 0) {
                        result = new BlockPos(quartX << 2, 0, quartZ << 2);
                    }
                    ++matches;
                }
            }
        }
        return result;
    }

    @Override
    public List<Biome> getBiomesToSpawnIn() {
        return spawnBiomes;
    }

    @Override
    public boolean hasStructure(Structure<?> structureIn) {
        Boolean cached = hasStructureCache.get(structureIn);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean found = false;
        for (Biome biome : surfaceBiomes) {
            if (biome.hasStructure(structureIn)) {
                found = true;
                break;
            }
        }
        hasStructureCache.put(structureIn, Boolean.valueOf(found));
        return found;
    }

    @Override
    public Set<BlockState> getSurfaceBlocks() {
        return topBlocksCache;
    }

    private Biome getQuartBiome(int quartX, int quartZ) {
        int chunkX = quartX >> 2;
        int chunkZ = quartZ >> 2;
        int localX = quartX & 3;
        int localZ = quartZ & 3;
        ChunkBiomeCache cache = lastCache;
        if (cache == null || !cache.valid || cache.chunkX != chunkX || cache.chunkZ != chunkZ) {
            cache = findChunkCache(chunkX, chunkZ);
            lastCache = cache;
        }
        cache.lastUsed = ++cacheClock;
        return cache.biomes[(localZ << 2) | localX];
    }

    private ChunkBiomeCache findChunkCache(int chunkX, int chunkZ) {
        ChunkBiomeCache oldest = chunkCache[0];
        for (int i = 0; i < chunkCache.length; ++i) {
            ChunkBiomeCache cache = chunkCache[i];
            if (cache.valid && cache.chunkX == chunkX && cache.chunkZ == chunkZ) {
                return cache;
            }
            if (!cache.valid) {
                oldest = cache;
            } else if (oldest.valid && cache.lastUsed < oldest.lastUsed) {
                oldest = cache;
            }
        }
        oldest.chunkX = chunkX;
        oldest.chunkZ = chunkZ;
        oldest.valid = true;
        lastCache = oldest;
        int quartBaseX = chunkX << 2;
        int quartBaseZ = chunkZ << 2;
        for (int localZ = 0; localZ < 4; ++localZ) {
            for (int localX = 0; localX < 4; ++localX) {
                String biomeId = climateSampler.sampleBiomeId(quartBaseX + localX, quartBaseZ + localZ);
                int blockX = (quartBaseX + localX) << 2;
                int blockZ = (quartBaseZ + localZ) << 2;
                Biome biome = mapBiomeId(biomeId);
                if (RiverConfig118.RIVERS_ENABLED) {
                    if (riverField.isRiverBiomeAt(blockX + 2, blockZ + 2) && biome != null
                            && !isOceanOrBeachBiome(biome)) {
                        BlockPos climatePos = new BlockPos(blockX + 2, 64, blockZ + 2);
                        biome = biome.getTemperature(climatePos) < 0.15F
                                ? Biomes.FROZEN_RIVER : Biomes.RIVER;
                    }
                }
                oldest.biomes[(localZ << 2) | localX] = biome == null ? Biomes.PLAINS : biome;
            }
        }
        return oldest;
    }

    private static boolean isOceanOrBeachBiome(Biome biome) {
        return biome == Biomes.WARM_OCEAN || biome == Biomes.LUKEWARM_OCEAN
                || biome == Biomes.DEEP_LUKEWARM_OCEAN || biome == Biomes.OCEAN
                || biome == Biomes.DEEP_OCEAN || biome == Biomes.COLD_OCEAN
                || biome == Biomes.DEEP_COLD_OCEAN || biome == Biomes.FROZEN_OCEAN
                || biome == Biomes.DEEP_FROZEN_OCEAN || biome == Biomes.BEACH
                || biome == Biomes.SNOWY_BEACH || biome == Biomes.STONE_SHORE;
    }

    private void buildSpawnBiomeList() {
        // 1.18's spawn target is inland-only. Exclude oceans, beaches, rivers,
        // shores and mushroom fields so the 1.14 land search starts on viable
        // terrain. The later surface/valid-spawn-block scan picks exact Y.
        addSpawnBiome(Biomes.PLAINS);
        addSpawnBiome(Biomes.SUNFLOWER_PLAINS);
        addSpawnBiome(Biomes.FOREST);
        addSpawnBiome(Biomes.FLOWER_FOREST);
        addSpawnBiome(Biomes.BIRCH_FOREST);
        addSpawnBiome(Biomes.TALL_BIRCH_FOREST);
        addSpawnBiome(Biomes.DARK_FOREST);
        addSpawnBiome(Biomes.TAIGA);
        addSpawnBiome(Biomes.SNOWY_TAIGA);
        addSpawnBiome(Biomes.GIANT_TREE_TAIGA);
        addSpawnBiome(Biomes.GIANT_SPRUCE_TAIGA);
        addSpawnBiome(Biomes.JUNGLE);
        addSpawnBiome(Biomes.JUNGLE_EDGE);
        addSpawnBiome(Biomes.BAMBOO_JUNGLE);
        addSpawnBiome(Biomes.SAVANNA);
        addSpawnBiome(Biomes.SAVANNA_PLATEAU);
        addSpawnBiome(Biomes.SHATTERED_SAVANNA);
        addSpawnBiome(Biomes.DESERT);
        addSpawnBiome(Biomes.BADLANDS);
        addSpawnBiome(Biomes.ERODED_BADLANDS);
        addSpawnBiome(Biomes.WOODED_BADLANDS_PLATEAU);
        addSpawnBiome(Biomes.MOUNTAINS);
        addSpawnBiome(Biomes.GRAVELLY_MOUNTAINS);
        addSpawnBiome(Biomes.WOODED_MOUNTAINS);
        addSpawnBiome(Biomes.SNOWY_MOUNTAINS);
        addSpawnBiome(Biomes.SNOWY_TAIGA_HILLS);
        addSpawnBiome(Biomes.SNOWY_TUNDRA);
        addSpawnBiome(Biomes.ICE_SPIKES);
        addSpawnBiome(Biomes.SWAMP);
    }

    private void addSpawnBiome(Biome biome) {
        if (!spawnBiomes.contains(biome)) {
            spawnBiomes.add(biome);
        }
    }

    /** Exact 1.18 surface-name to existing 1.14 biome mapping. */
    public static Biome mapBiomeId(String id) {
        if (id == null) return Biomes.PLAINS;
        switch (id) {
            case "plains":
            case "meadow":
                return Biomes.PLAINS;
            case "sunflower_plains":
                return Biomes.SUNFLOWER_PLAINS;
            case "snowy_plains":
                return Biomes.SNOWY_TUNDRA;
            case "ice_spikes":
                return Biomes.ICE_SPIKES;
            case "forest":
                return Biomes.FOREST;
            case "flower_forest":
                return Biomes.FLOWER_FOREST;
            case "birch_forest":
                return Biomes.BIRCH_FOREST;
            case "old_growth_birch_forest":
                return Biomes.TALL_BIRCH_FOREST;
            case "dark_forest":
                return Biomes.DARK_FOREST;
            case "taiga":
                return Biomes.TAIGA;
            case "snowy_taiga":
                return Biomes.SNOWY_TAIGA;
            case "old_growth_pine_taiga":
                return Biomes.GIANT_TREE_TAIGA;
            case "old_growth_spruce_taiga":
                return Biomes.GIANT_SPRUCE_TAIGA;
            case "sparse_jungle":
                return Biomes.JUNGLE_EDGE;
            case "jungle":
                return Biomes.JUNGLE;
            case "bamboo_jungle":
                return Biomes.BAMBOO_JUNGLE;
            case "savanna":
                return Biomes.SAVANNA;
            case "savanna_plateau":
                return Biomes.SAVANNA_PLATEAU;
            case "windswept_savanna":
                return Biomes.SHATTERED_SAVANNA;
            case "desert":
                return Biomes.DESERT;
            case "badlands":
                return Biomes.BADLANDS;
            case "eroded_badlands":
                return Biomes.ERODED_BADLANDS;
            case "wooded_badlands":
                return Biomes.WOODED_BADLANDS_PLATEAU;
            case "swamp":
                return Biomes.SWAMP;
            case "mushroom_fields":
                return Biomes.MUSHROOM_FIELDS;
            case "windswept_hills":
                return Biomes.MOUNTAINS;
            case "windswept_gravelly_hills":
                return Biomes.GRAVELLY_MOUNTAINS;
            case "windswept_forest":
                return Biomes.WOODED_MOUNTAINS;
            case "jagged_peaks":
            case "frozen_peaks":
            case "snowy_slopes":
                return Biomes.SNOWY_MOUNTAINS;
            case "grove":
                return Biomes.SNOWY_TAIGA_HILLS;
            case "stony_peaks":
                return Biomes.MOUNTAINS;
            case "stony_shore":
                return Biomes.STONE_SHORE;
            case "river":
                return Biomes.RIVER;
            case "frozen_river":
                return Biomes.FROZEN_RIVER;
            case "beach":
                return Biomes.BEACH;
            case "snowy_beach":
                return Biomes.SNOWY_BEACH;
            case "warm_ocean":
                return Biomes.WARM_OCEAN;
            case "lukewarm_ocean":
                return Biomes.LUKEWARM_OCEAN;
            case "deep_lukewarm_ocean":
                return Biomes.DEEP_LUKEWARM_OCEAN;
            case "ocean":
                return Biomes.OCEAN;
            case "deep_ocean":
                return Biomes.DEEP_OCEAN;
            case "cold_ocean":
                return Biomes.COLD_OCEAN;
            case "deep_cold_ocean":
                return Biomes.DEEP_COLD_OCEAN;
            case "frozen_ocean":
                return Biomes.FROZEN_OCEAN;
            case "deep_frozen_ocean":
                return Biomes.DEEP_FROZEN_OCEAN;
            default:
                return Biomes.PLAINS;
        }
    }

    private static final class ChunkBiomeCache {
        int chunkX;
        int chunkZ;
        boolean valid;
        long lastUsed;
        final Biome[] biomes = new Biome[16];
    }
}
