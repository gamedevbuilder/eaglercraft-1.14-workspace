package net.minecraft.world.gen;

import java.util.List;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FlowingFluidBlock;
import net.minecraft.block.DoublePlantBlock;
import net.minecraft.entity.EntityClassification;
import net.minecraft.util.SharedSeedRandom;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.village.VillageSiege;
import net.minecraft.world.IWorld;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biomes;
import net.minecraft.world.biome.provider.BiomeProvider;
import net.minecraft.world.biome.provider.Climate118BiomeProvider;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.v118.Overworld118TerrainSampler;
import net.minecraft.world.gen.v118.RiverConfig118;
import net.minecraft.world.gen.v118.RiverField118;
import net.minecraft.fluid.Fluids;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.spawner.CatSpawner;
import net.minecraft.world.spawner.PatrolSpawner;
import net.minecraft.world.spawner.PhantomSpawner;
import net.minecraft.world.spawner.WorldEntitySpawner;

/** Separate 1.18 terrain-density generator; retains 1.14 content and chunk format. */
public class Overworld118ChunkGenerator extends NoiseChunkGenerator<OverworldGenSettings> {
    private static final double[] UNUSED_DEPTH_SCALE = {0.0D, 1.0D};
    private final Overworld118TerrainSampler terrainSampler;
    private final RiverField118 riverField;
    private static final class RiverChunkScratch {
        int chunkX;
        int chunkZ;
        int sampleCount;
        boolean valid;
        boolean complete;
        final double[] samples = new double[25 * RiverField118.OUTPUT_SIZE];
        final double[] sample = new double[RiverField118.OUTPUT_SIZE];
        final double[] neighborSample = new double[RiverField118.OUTPUT_SIZE];
        final boolean[] sampled = new boolean[25];

        void begin(int x, int z) {
            chunkX = x;
            chunkZ = z;
            sampleCount = 0;
            valid = true;
            complete = false;
            for (int i = 0; i < sampled.length; ++i) sampled[i] = false;
        }

        void record(int cellX, int cellZ) {
            if (!valid) return;
            int localX = cellX - (chunkX << 2);
            int localZ = cellZ - (chunkZ << 2);
            if (localX < 0 || localX > 4 || localZ < 0 || localZ > 4) return;
            int slot = localZ * 5 + localX;
            if (!sampled[slot]) {
                System.arraycopy(sample, 0, samples, slot * RiverField118.OUTPUT_SIZE,
                        RiverField118.OUTPUT_SIZE);
                sampled[slot] = true;
                ++sampleCount;
            }
        }

        void finish() { complete = valid && sampleCount == 25; }
    }

    private final ThreadLocal<RiverChunkScratch> riverChunkScratch = new ThreadLocal<RiverChunkScratch>() {
        @Override protected RiverChunkScratch initialValue() { return new RiverChunkScratch(); }
    };
    private final PhantomSpawner phantomSpawner = new PhantomSpawner();
    private final PatrolSpawner patrolSpawner = new PatrolSpawner();
    private final CatSpawner catSpawner = new CatSpawner();
    private final VillageSiege villageSiege = new VillageSiege();

    public Overworld118ChunkGenerator(IWorld worldIn, BiomeProvider provider, OverworldGenSettings settingsIn) {
        super(worldIn, provider, 4, 8, 256, settingsIn, true);
        if (provider instanceof Climate118BiomeProvider) {
            // The climate provider and terrain generator share one set of
            // continentalness/erosion/ridge/offset noise instances.
            this.terrainSampler = ((Climate118BiomeProvider)provider).getTerrainSampler();
        } else {
            WorldType worldType = worldIn.getWorldInfo().getGenerator();
            boolean amplified = worldType == WorldType.AMPLIFIED || worldType == WorldType.AMPLIFIED_118;
            this.terrainSampler = new Overworld118TerrainSampler(worldIn.getSeed(), amplified);
        }
        this.riverField = provider instanceof Climate118BiomeProvider
                ? ((Climate118BiomeProvider)provider).getRiverField()
                : new RiverField118(worldIn.getSeed(), this.terrainSampler);
    }

    public Overworld118TerrainSampler getTerrainSampler() {
        return terrainSampler;
    }

    @Override
    protected void func_222548_a(double[] densityColumn, int cellX, int cellZ) {
        int blockX = cellX * Overworld118TerrainSampler.CELL_WIDTH;
        int blockZ = cellZ * Overworld118TerrainSampler.CELL_WIDTH;
        this.terrainSampler.fillColumn(densityColumn, blockX, blockZ);
        if (RiverConfig118.RIVERS_ENABLED) {
            RiverChunkScratch scratch = riverChunkScratch.get();
            this.riverField.sample(blockX, blockZ, scratch.sample);
            this.riverField.carveDensityColumn(densityColumn, scratch.sample);
            scratch.record(cellX, cellZ);
        }
    }

    @Override
    public void makeBase(IWorld worldIn, IChunk chunkIn) {
        RiverChunkScratch scratch = riverChunkScratch.get();
        if (RiverConfig118.RIVERS_ENABLED) scratch.begin(chunkIn.getPos().x, chunkIn.getPos().z);
        else scratch.valid = false;
        super.makeBase(worldIn, chunkIn);
        scratch.finish();
    }

    /** Retained abstract hook; the new column implementation does not use the 1.14 depth/scale blend. */
    @Override
    protected double[] func_222549_a(int cellX, int cellZ) {
        return UNUSED_DEPTH_SCALE;
    }

    /** Retained abstract hook; 1.18's gradient is evaluated directly per cell corner. */
    @Override
    protected double func_222545_a(double offset, double factor, int yCell) {
        return 0.0D;
    }

    /** River water and shoreline materials are added only to the 1.18 generator. */
    @Override
    public void generateSurface(IChunk chunkIn) {
        super.generateSurface(chunkIn);
        if (!RiverConfig118.RIVERS_ENABLED) return;

        ChunkPos chunkPos = chunkIn.getPos();
        // Avoid flooding structure footprints. The generator keeps the terrain
        // density pass intact, but leaves surface hydrology out of chunks that
        // own starts (conservative until structure-piece bounds are available).
        if (hasStructureInfluence(chunkIn)) return;
        int startX = chunkPos.getXStart();
        int startZ = chunkPos.getZStart();
        RiverChunkScratch chunkScratch = riverChunkScratch.get();
        ensureRiverGrid(chunkPos, chunkScratch);
        double[] fieldGrid = chunkScratch.samples;
        double[] sample = chunkScratch.sample;
        double[] neighborSample = chunkScratch.neighborSample;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos floorPos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; ++z) {
            for (int x = 0; x < 16; ++x) {
                interpolateRiverSample(fieldGrid, x, z, sample);
                double distance = sample[0];
                double halfWidth = sample[1];
                double riverStrength = sample[2];
                double lakeStrength = sample[4];
                boolean riverCore = riverStrength >= RiverConfig118.RIVER_SURFACE_STRENGTH
                        && distance <= halfWidth * RiverConfig118.RIVER_CORE_WIDTH_FACTOR;
                boolean lakeCore = lakeStrength >= RiverConfig118.LAKE_SURFACE_STRENGTH;
                if (!riverCore && !lakeCore) {
                    if (riverStrength > RiverConfig118.RIVER_BANK_MATERIAL_STRENGTH) applyRiverBankMaterial(chunkIn, startX + x, startZ + z,
                            x, z, sample, floorPos);
                    continue;
                }

                int waterY = (int)Math.floor((lakeCore && lakeStrength > riverStrength)
                        ? sample[5] : sample[3]);
                int surfaceY = chunkIn.getTopBlockY(Heightmap.Type.WORLD_SURFACE_WG, x, z);
                if (surfaceY <= 0 || surfaceY > waterY || waterY >= 255) continue;

                int worldX = startX + x;
                int worldZ = startZ + z;
                BlockState floor = chunkIn.getBlockState(floorPos.setPos(worldX, surfaceY - 1, worldZ));
                if (!isNaturalRiverGround(floor.getBlock())) continue; // excludes structure footprints
                BlockState bed = chooseRiverBed(worldX, worldZ, floor.getBlock(), lakeCore);
                chunkIn.setBlockState(floorPos, bed, false);

                BlockState waterState = Blocks.WATER.getDefaultState();
                for (int y = surfaceY; y <= waterY; ++y) {
                    chunkIn.setBlockState(pos.setPos(worldX, y, worldZ), waterState, false);
                }
                if (chunkIn.getBiome(pos.setPos(worldX, waterY, worldZ)) == Biomes.FROZEN_RIVER) {
                    chunkIn.setBlockState(pos.setPos(worldX, waterY, worldZ), Blocks.ICE.getDefaultState(), false);
                }

                // A quantised drop between adjacent river samples becomes an
                // intentional falling-fluid column. Its tick is saved in the
                // chunk's normal fluid tick list; no custom current is added.
                if (riverCore && !lakeCore) {
                    int higher = highestAdjacentRiverLevel(fieldGrid, x, z, startX + x, startZ + z,
                            sample, neighborSample);
                    long waterfallHash = RiverConfig118.coordinateHash(this.seed, worldX, worldZ);
                    if (higher >= waterY + RiverConfig118.WATERFALL_MIN_DROP
                            && waterY + 1 < 255
                            && Math.floorMod(waterfallHash,
                                    (long)Math.max(1, RiverConfig118.WATERFALL_FREQUENCY_MODULUS)) == 0L) {
                        BlockState falling = Blocks.WATER.getDefaultState()
                                .with(FlowingFluidBlock.LEVEL, Integer.valueOf(8));
                        int top = Math.min(higher, 254);
                        for (int y = waterY + 1; y <= top; ++y) {
                            BlockPos.MutableBlockPos fallingPos = pos.setPos(worldX, y, worldZ);
                            chunkIn.setBlockState(fallingPos, falling, false);
                            chunkIn.getFluidsToBeTicked().scheduleTick(fallingPos.toImmutable(), Fluids.WATER, 1);
                        }
                    }
                }
            }
        }
    }

    private void ensureRiverGrid(ChunkPos chunkPos, RiverChunkScratch scratch) {
        if (scratch.complete && scratch.chunkX == chunkPos.x && scratch.chunkZ == chunkPos.z) return;
        int startX = chunkPos.getXStart();
        int startZ = chunkPos.getZStart();
        scratch.begin(chunkPos.x, chunkPos.z);
        for (int gridZ = 0; gridZ < 5; ++gridZ) {
            for (int gridX = 0; gridX < 5; ++gridX) {
                riverField.sample(startX + gridX * 4, startZ + gridZ * 4, scratch.sample);
                int at = (gridZ * 5 + gridX) * RiverField118.OUTPUT_SIZE;
                System.arraycopy(scratch.sample, 0, scratch.samples, at, RiverField118.OUTPUT_SIZE);
                scratch.sampled[gridZ * 5 + gridX] = true;
            }
        }
        scratch.complete = true;
    }

    private void applyRiverBankMaterial(IChunk chunk, int worldX, int worldZ, int localX, int localZ,
                                        double[] sample, BlockPos.MutableBlockPos pos) {
        int surfaceY = chunk.getTopBlockY(Heightmap.Type.WORLD_SURFACE_WG, localX, localZ);
        if (surfaceY <= 0 || surfaceY >= 255) return;
        double waterY = sample[3];
        if (surfaceY < waterY - 1.0D || surfaceY > waterY + 5.0D) return;
        pos.setPos(worldX, surfaceY - 1, worldZ);
        BlockState existing = chunk.getBlockState(pos);
        Block block = existing.getBlock();
        if (block != Blocks.GRASS_BLOCK && block != Blocks.DIRT && block != Blocks.COARSE_DIRT
                && block != Blocks.STONE && block != Blocks.GRAVEL && block != Blocks.SAND) return;
        long hash = RiverConfig118.coordinateHash(this.seed, worldX, worldZ);
        BlockState bank;
        if (Math.floorMod(hash, (long)RiverConfig118.RIVER_BANK_GRAVEL_MODULUS) == 0L)
            bank = Blocks.GRAVEL.getDefaultState();
        else if (Math.floorMod(hash, (long)RiverConfig118.RIVER_BANK_COARSE_DIRT_MODULUS) == 0L)
            bank = Blocks.COARSE_DIRT.getDefaultState();
        else if (Math.floorMod(hash, (long)RiverConfig118.RIVER_BANK_PODZOL_MODULUS) == 0L)
            bank = Blocks.PODZOL.getDefaultState();
        else if (surfaceY <= waterY + 2.0D) bank = Blocks.SAND.getDefaultState();
        else return;
        chunk.setBlockState(pos, bank, false);
    }

    private static boolean hasStructureInfluence(IChunk chunk) {
        if (!chunk.getStructureStarts().isEmpty()) return true;
        // References include starts in neighbouring chunks whose pieces can
        // overlap this one. Check every registered reference key, not just
        // villages/outposts, until structure-piece bounds can be tested exactly.
        for (java.util.Map.Entry<String, it.unimi.dsi.fastutil.longs.LongSet> entry
                : chunk.getStructureReferences().entrySet()) {
            if (!entry.getValue().isEmpty()) return true;
        }
        return false;
    }

    private static boolean isNaturalRiverGround(Block block) {
        return block == Blocks.STONE || block == Blocks.DIRT || block == Blocks.GRASS_BLOCK
                || block == Blocks.COARSE_DIRT || block == Blocks.PODZOL || block == Blocks.SAND
                || block == Blocks.RED_SAND || block == Blocks.GRAVEL || block == Blocks.CLAY;
    }

    private BlockState chooseRiverBed(int x, int z, Block existing, boolean lake) {
        long hash = RiverConfig118.coordinateHash(this.seed, x, z);
        int clayModulus = lake ? RiverConfig118.LAKE_BED_CLAY_MODULUS
                : RiverConfig118.RIVER_BED_CLAY_MODULUS;
        if (Math.floorMod(hash, (long)Math.max(1, clayModulus)) == 0L) return Blocks.CLAY.getDefaultState();
        if (Math.floorMod(hash, (long)Math.max(1, RiverConfig118.RIVER_BED_GRAVEL_MODULUS)) == 0L
                || existing == Blocks.GRAVEL) return Blocks.GRAVEL.getDefaultState();
        return Blocks.SAND.getDefaultState();
    }

    private int highestAdjacentRiverLevel(double[] grid, int x, int z, int worldX, int worldZ,
                                          double[] current, double[] neighbor) {
        int highest = (int)current[3];
        for (int direction = 0; direction < 4; ++direction) {
            int dx = direction == 0 ? -1 : direction == 1 ? 1 : 0;
            int dz = direction == 2 ? -1 : direction == 3 ? 1 : 0;
            int nx = x + dx;
            int nz = z + dz;
            if (nx < 0 || nx >= 16 || nz < 0 || nz >= 16) {
                // Evaluate the absolute neighbour at chunk edges so waterfall
                // decisions do not depend on which adjacent chunk generated first.
                riverField.sample(worldX + dx, worldZ + dz, neighbor);
            } else {
                interpolateRiverSample(grid, nx, nz, neighbor);
            }
            if (neighbor[2] > RiverConfig118.RIVER_ADJACENT_STRENGTH && neighbor[0] <= neighbor[1]) {
                highest = Math.max(highest, (int)Math.floor(neighbor[3]));
            }
        }
        return highest;
    }

    private static void interpolateRiverSample(double[] grid, int x, int z, double[] out) {
        int cellX = x >> 2;
        int cellZ = z >> 2;
        double tx = (double)(x & 3) / 4.0D;
        double tz = (double)(z & 3) / 4.0D;
        int a = (cellZ * 5 + cellX) * RiverField118.OUTPUT_SIZE;
        int b = (cellZ * 5 + cellX + 1) * RiverField118.OUTPUT_SIZE;
        int c = ((cellZ + 1) * 5 + cellX) * RiverField118.OUTPUT_SIZE;
        int d = ((cellZ + 1) * 5 + cellX + 1) * RiverField118.OUTPUT_SIZE;
        for (int i = 0; i < RiverField118.OUTPUT_SIZE; ++i) {
            double top = grid[a + i] + (grid[b + i] - grid[a + i]) * tx;
            double bottom = grid[c + i] + (grid[d + i] - grid[c + i]) * tx;
            out[i] = top + (bottom - top) * tz;
        }
    }

    @Override
    public void decorate(WorldGenRegion region) {
        super.decorate(region);
        if (!RiverConfig118.RIVERS_ENABLED) return;
        int chunkX = region.getMainChunkX();
        int chunkZ = region.getMainChunkZ();
        int startX = chunkX << 4;
        int startZ = chunkZ << 4;
        Random random = new Random(RiverConfig118.coordinateHash(region.getSeed(), chunkX, chunkZ));
        RiverChunkScratch chunkScratch = riverChunkScratch.get();
        ensureRiverGrid(new ChunkPos(chunkX, chunkZ), chunkScratch);
        double[] riverSample = chunkScratch.sample;
        if (hasStructureInfluence(region.getChunk(chunkX, chunkZ))) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos groundPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos underwaterPos = new BlockPos.MutableBlockPos();

        for (int attempt = 0; attempt < RiverConfig118.BANK_DECORATION_ATTEMPTS; ++attempt) {
            int x = startX + random.nextInt(16);
            int z = startZ + random.nextInt(16);
            interpolateRiverSample(chunkScratch.samples, x & 15, z & 15, riverSample);
            if (riverSample[2] < RiverConfig118.RIVER_DECORATION_MIN_STRENGTH
                    && riverSample[4] < RiverConfig118.LAKE_DECORATION_MIN_STRENGTH) continue;

            int y = region.getHeight(Heightmap.Type.WORLD_SURFACE, x, z);
            if (y <= 1 || y >= 254) continue;
            groundPos.setPos(x, y - 1, z);
            BlockState ground = region.getBlockState(groundPos);
            BlockPos plantPos = pos.setPos(x, y, z);
            if (region.getBlockState(plantPos).isAir()) {
                BlockState below = region.getBlockState(groundPos);
                if (below.getBlock() == Blocks.WATER && random.nextInt(RiverConfig118.LILY_PAD_CHANCE) == 0) {
                    BlockState lily = Blocks.LILY_PAD.getDefaultState();
                    if (lily.isValidPosition(region, plantPos)) region.setBlockState(plantPos, lily, 2);
                } else if (random.nextInt(RiverConfig118.SUGARCANE_CHANCE) == 0
                        && isSugarCaneGround(ground.getBlock()) && hasAdjacentWater(region, x, y - 1, z, underwaterPos)) {
                    BlockState cane = Blocks.SUGAR_CANE.getDefaultState();
                    if (cane.isValidPosition(region, plantPos)) region.setBlockState(plantPos, cane, 2);
                } else if (below.getBlock() == Blocks.WATER
                        && random.nextInt(RiverConfig118.AQUATIC_PLANT_CHANCE) == 0) {
                    underwaterPos.setPos(x, y - 2, z);
                    if (region.getBlockState(underwaterPos).getBlock() == Blocks.WATER) {
                        BlockState aquatic = random.nextInt(4) == 0 ? Blocks.KELP.getDefaultState()
                                : Blocks.SEAGRASS.getDefaultState();
                        if (aquatic.isValidPosition(region, underwaterPos)) {
                            region.setBlockState(underwaterPos, aquatic, 2);
                        }
                    }
                } else if (random.nextInt(RiverConfig118.BANK_GRASS_CHANCE) == 0) {
                    int plantChoice = random.nextInt(4);
                    if (plantChoice == 0) {
                        BlockState grass = Blocks.GRASS.getDefaultState();
                        if (grass.isValidPosition(region, plantPos)) region.setBlockState(plantPos, grass, 2);
                    } else if (plantChoice == 1) {
                        BlockState fern = Blocks.FERN.getDefaultState();
                        if (fern.isValidPosition(region, plantPos)) region.setBlockState(plantPos, fern, 2);
                    } else if (y + 1 < 255
                            && region.getBlockState(underwaterPos.setPos(x, y + 1, z)).isAir()) {
                        Block doublePlant = plantChoice == 2 ? Blocks.TALL_GRASS : Blocks.LARGE_FERN;
                        ((DoublePlantBlock)doublePlant).placeAt(region, plantPos, 2);
                    }
                } else if (random.nextInt(RiverConfig118.BANK_FLOWER_CHANCE) == 0) {
                    Block flower = random.nextBoolean() ? Blocks.DANDELION : Blocks.POPPY;
                    BlockState flowerState = flower.getDefaultState();
                    if (flowerState.isValidPosition(region, plantPos)) {
                        region.setBlockState(plantPos, flowerState, 2);
                    }
                }
            } else if (region.getBlockState(plantPos).getBlock() == Blocks.WATER
                    && random.nextInt(RiverConfig118.AQUATIC_PLANT_CHANCE) == 0) {
                underwaterPos.setPos(x, y - 1, z);
                if (region.getBlockState(underwaterPos).getBlock() == Blocks.WATER) {
                    BlockState plant = random.nextInt(4) == 0 ? Blocks.KELP.getDefaultState()
                            : Blocks.SEAGRASS.getDefaultState();
                    if (plant.isValidPosition(region, underwaterPos)) {
                        region.setBlockState(underwaterPos, plant, 2);
                    }
                }
            }
        }
    }

    private static boolean isSugarCaneGround(Block block) {
        return block == Blocks.SAND || block == Blocks.RED_SAND || block == Blocks.DIRT
                || block == Blocks.GRASS_BLOCK || block == Blocks.COARSE_DIRT;
    }

    private static boolean hasAdjacentWater(WorldGenRegion region, int x, int y, int z,
                                            BlockPos.MutableBlockPos pos) {
        return region.getBlockState(pos.setPos(x - 1, y, z)).getBlock() == Blocks.WATER
                || region.getBlockState(pos.setPos(x + 1, y, z)).getBlock() == Blocks.WATER
                || region.getBlockState(pos.setPos(x, y, z - 1)).getBlock() == Blocks.WATER
                || region.getBlockState(pos.setPos(x, y, z + 1)).getBlock() == Blocks.WATER;
    }

    public void spawnMobs(WorldGenRegion region) {
        int chunkX = region.getMainChunkX();
        int chunkZ = region.getMainChunkZ();
        Biome biome = region.getChunk(chunkX, chunkZ).getBiomes()[0];
        SharedSeedRandom random = new SharedSeedRandom();
        random.setDecorationSeed(region.getSeed(), chunkX << 4, chunkZ << 4);
        WorldEntitySpawner.performWorldGenSpawning(region, biome, chunkX, chunkZ, random);
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EntityClassification creatureType, BlockPos pos) {
        if (Feature.SWAMP_HUT.func_202383_b(this.world, pos)) {
            if (creatureType == EntityClassification.MONSTER) {
                return Feature.SWAMP_HUT.getSpawnList();
            }
            if (creatureType == EntityClassification.CREATURE) {
                return Feature.SWAMP_HUT.getCreatureSpawnList();
            }
        } else if (creatureType == EntityClassification.MONSTER) {
            if (Feature.PILLAGER_OUTPOST.isPositionInStructure(this.world, pos)) {
                return Feature.PILLAGER_OUTPOST.getSpawnList();
            }
            if (Feature.OCEAN_MONUMENT.isPositionInStructure(this.world, pos)) {
                return Feature.OCEAN_MONUMENT.getSpawnList();
            }
        }
        return super.getPossibleCreatures(creatureType, pos);
    }

    public void spawnMobs(ServerWorld worldIn, boolean spawnHostileMobs, boolean spawnPeacefulMobs) {
        phantomSpawner.tick(worldIn, spawnHostileMobs, spawnPeacefulMobs);
        patrolSpawner.tick(worldIn, spawnHostileMobs, spawnPeacefulMobs);
        catSpawner.tick(worldIn, spawnHostileMobs, spawnPeacefulMobs);
        villageSiege.func_225477_a(worldIn, spawnHostileMobs, spawnPeacefulMobs);
    }

    public int getGroundHeight() {
        return this.world.getSeaLevel() + 1;
    }

    public int getSeaLevel() {
        return 63;
    }
}
