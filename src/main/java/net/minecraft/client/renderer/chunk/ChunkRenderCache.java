package net.minecraft.client.renderer.chunk;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.IFluidState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IEnviromentBlockReader;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.v118.RiverConfig118;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class ChunkRenderCache implements IEnviromentBlockReader {
    protected final int chunkStartX;
    protected final int chunkStartZ;
    protected final BlockPos cacheStartPos;
    protected final int cacheSizeX;
    protected final int cacheSizeY;
    protected final int cacheSizeZ;
    protected final Chunk[][] chunks;
    protected final World world;
    private byte[] wetDistance;
    private boolean wetDistanceBuilt;
    private final BlockPos.MutableBlockPos wetScratchPos = new BlockPos.MutableBlockPos();

    public static ChunkRenderCache generateCache(World worldIn, BlockPos from, BlockPos to, int padding) {
        int i = from.getX() - padding >> 4;
        int j = from.getZ() - padding >> 4;
        int k = to.getX() + padding >> 4;
        int l = to.getZ() + padding >> 4;
        Chunk[][] achunk = new Chunk[k - i + 1][l - j + 1];

        for (int i1 = i; i1 <= k; ++i1) {
            for (int j1 = j; j1 <= l; ++j1) {
                achunk[i1 - i][j1 - j] = worldIn.getChunk(i1, j1);
            }
        }

        boolean flag = true;

        for (int l1 = from.getX() >> 4; l1 <= to.getX() >> 4; ++l1) {
            for (int k1 = from.getZ() >> 4; k1 <= to.getZ() >> 4; ++k1) {
                Chunk chunk = achunk[l1 - i][k1 - j];
                if (!chunk.isEmptyBetween(from.getY(), to.getY())) {
                    flag = false;
                }
            }
        }

        if (flag) {
            return null;
        } else {
            int i2 = 1;
            BlockPos blockpos = from.add(-1, -1, -1);
            BlockPos blockpos1 = to.add(1, 1, 1);
            return new ChunkRenderCache(worldIn, i, j, achunk, blockpos, blockpos1);
        }
    }

    public ChunkRenderCache(World worldIn, int chunkStartXIn, int chunkStartZIn, Chunk[][] chunksIn, BlockPos startPos, BlockPos endPos) {
        this.world = worldIn;
        this.chunkStartX = chunkStartXIn;
        this.chunkStartZ = chunkStartZIn;
        this.chunks = chunksIn;
        this.cacheStartPos = startPos;
        this.cacheSizeX = endPos.getX() - startPos.getX() + 1;
        this.cacheSizeY = endPos.getY() - startPos.getY() + 1;
        this.cacheSizeZ = endPos.getZ() - startPos.getZ() + 1;
    }

    public BlockState getBlockState(BlockPos pos) {
        int i = (pos.getX() >> 4) - this.chunkStartX;
        int j = (pos.getZ() >> 4) - this.chunkStartZ;
        return this.chunks[i][j].getBlockState(pos);
    }

    /**
     * Returns the precomputed Chebyshev water distance for a block in this
     * compiled 16^3 section: 1 for touching, 2 for the outer ring, 0 otherwise.
     * The 20^3 source mask includes the exact two-block compilation border.
     */
    public float getWetShoreMultiplier(BlockPos pos) {
        int baseX = this.cacheStartPos.getX() + 2;
        int baseY = this.cacheStartPos.getY() + 2;
        int baseZ = this.cacheStartPos.getZ() + 2;
        int x = pos.getX() - baseX;
        int y = pos.getY() - baseY;
        int z = pos.getZ() - baseZ;
        if (x < 0 || x >= 16 || y < 0 || y >= 16 || z < 0 || z >= 16) return 1.0F;
        if (!this.wetDistanceBuilt) buildWetDistance();
        int distance = this.wetDistance[(y << 8) | (z << 4) | x] & 255;
        return distance == 1 ? RiverConfig118.WET_DISTANCE_1_MULTIPLIER
                : distance == 2 ? RiverConfig118.WET_DISTANCE_2_MULTIPLIER : 1.0F;
    }

    private void buildWetDistance() {
        this.wetDistanceBuilt = true;
        this.wetDistance = new byte[4096];
        final int borderSize = 20;
        byte[] waterMask = new byte[borderSize * borderSize * borderSize];
        int baseX = this.cacheStartPos.getX();
        int baseY = this.cacheStartPos.getY();
        int baseZ = this.cacheStartPos.getZ();
        boolean anyWater = false;
        for (int y = 0; y < borderSize; ++y) {
            for (int z = 0; z < borderSize; ++z) {
                int row = (y * borderSize + z) * borderSize;
                for (int x = 0; x < borderSize; ++x) {
                    BlockState state = getBlockState(this.wetScratchPos.setPos(baseX + x, baseY + y, baseZ + z));
                    if (state.getBlock() == Blocks.WATER) {
                        waterMask[row + x] = 1;
                        anyWater = true;
                    }
                }
            }
        }
        if (!anyWater) return;

        // Build an eligibility mask once, then dilate outward from water cells.
        // This follows the compile-time cache strategy: no radius scan occurs
        // on the face-rendering path, and underwater sections with no eligible
        // shoreline material return before doing the dilation work.
        byte[] eligibleMask = new byte[4096];
        int eligibleCount = 0;
        int sectionBaseX = baseX + 2;
        int sectionBaseY = baseY + 2;
        int sectionBaseZ = baseZ + 2;
        for (int y = 0; y < 16; ++y) {
            for (int z = 0; z < 16; ++z) {
                for (int x = 0; x < 16; ++x) {
                    BlockState state = getBlockState(this.wetScratchPos.setPos(
                            sectionBaseX + x, sectionBaseY + y, sectionBaseZ + z));
                    if (RiverConfig118.isWetEligible(state.getBlock())) {
                        eligibleMask[(y << 8) | (z << 4) | x] = 1;
                        ++eligibleCount;
                    }
                }
            }
        }
        if (eligibleCount == 0) return;

        // The source mask is 20^3 (the 16^3 section plus a two-block border).
        // Each water source contributes the d=1 neighbourhood and d=2 shell.
        for (int wy = 0; wy < borderSize; ++wy) {
            for (int wz = 0; wz < borderSize; ++wz) {
                int row = (wy * borderSize + wz) * borderSize;
                for (int wx = 0; wx < borderSize; ++wx) {
                    if (waterMask[row + wx] == 0) continue;
                    for (int dy = -2; dy <= 2; ++dy) {
                        int ty = wy + dy - 2;
                        if (ty < 0 || ty >= 16) continue;
                        for (int dz = -2; dz <= 2; ++dz) {
                            int tz = wz + dz - 2;
                            if (tz < 0 || tz >= 16) continue;
                            for (int dx = -2; dx <= 2; ++dx) {
                                int distance = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
                                if (distance == 0 || distance > 2) continue;
                                int tx = wx + dx - 2;
                                if (tx < 0 || tx >= 16) continue;
                                int target = (ty << 8) | (tz << 4) | tx;
                                if (eligibleMask[target] == 0) continue;
                                int previous = this.wetDistance[target] & 255;
                                if (previous == 0 || distance < previous) {
                                    this.wetDistance[target] = (byte)distance;
                                }
                            }
                        }
                    }
                }
            }
        }

    }

    public IFluidState getFluidState(BlockPos pos) {
        int i = (pos.getX() >> 4) - this.chunkStartX;
        int j = (pos.getZ() >> 4) - this.chunkStartZ;
        return this.chunks[i][j].getFluidState(pos);
    }

    @OnlyIn(Dist.CLIENT)
    public int getCombinedLight(BlockPos pos, int minLight) {
        int i = this.getLightFor(LightType.SKY, pos);
        int j = this.getLightFor(LightType.BLOCK, pos);
        if (j < minLight) {
            j = minLight;
        }
        return i << 20 | j << 4;
    }

    public int getLightFor(LightType type, BlockPos pos) {
        return this.world.getLightFor(type, pos);
    }

    public Biome getBiome(BlockPos pos) {
        int i = (pos.getX() >> 4) - this.chunkStartX;
        int j = (pos.getZ() >> 4) - this.chunkStartZ;
        return this.chunks[i][j].getBiome(pos);
    }

    public TileEntity getTileEntity(BlockPos pos) {
        return this.getTileEntity(pos, Chunk.CreateEntityType.IMMEDIATE);
    }

    public TileEntity getTileEntity(BlockPos pos, Chunk.CreateEntityType creationType) {
        int i = (pos.getX() >> 4) - this.chunkStartX;
        int j = (pos.getZ() >> 4) - this.chunkStartZ;
        return this.chunks[i][j].getTileEntity(pos, creationType);
    }
}
