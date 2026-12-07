package net.minecraft.world.gen.river;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MutableBoundingBox;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.feature.structure.StructureStart;

public final class RiverCarver {
    private RiverCarver() {
    }

    public static void carve(IChunk chunk, RiverNetwork network, long seed) {
        ChunkPos chunkPos = chunk.getPos();
        RiverSegment[] segments = network.getSegmentsForChunk(chunkPos.x, chunkPos.z);
        if (segments.length == 0) {
            return;
        }

        MutableBoundingBox[] protectedStructures = getStructureBounds(chunk);
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.getDefaultState();
        BlockState air = Blocks.AIR.getDefaultState();
        BlockState gravel = Blocks.GRAVEL.getDefaultState();
        BlockState sand = Blocks.SAND.getDefaultState();
        BlockState dirt = Blocks.DIRT.getDefaultState();
        BlockState stone = Blocks.STONE.getDefaultState();
        int startX = chunkPos.getXStart();
        int startZ = chunkPos.getZStart();
        boolean changed = false;

        for (int localZ = 0; localZ < 16; ++localZ) {
            for (int localX = 0; localX < 16; ++localX) {
                int worldX = startX + localX;
                int worldZ = startZ + localZ;
                int originalSurface = chunk.getTopBlockY(Heightmap.Type.WORLD_SURFACE_WG, localX, localZ) + 1;
                if (originalSurface <= 1 || intersectsStructure(protectedStructures, worldX, worldZ)) {
                    continue;
                }

                double nearestDistanceSquared = Double.POSITIVE_INFINITY;
                double nearestSide = 0.0D;
                double nearestRadius = 0.0D;
                double nearestWaterLevel = Double.POSITIVE_INFINITY;
                double nearestDepth = 0.0D;
                double nearestWidth = 0.0D;
                int nearestCurvature = 0;
                double minimumChannelProfile = Double.POSITIVE_INFINITY;
                double minimumBankProfile = Double.POSITIVE_INFINITY;

                for (RiverSegment segment : segments) {
                    double startXSeg = segment.getStartX();
                    double startZSeg = segment.getStartZ();
                    double deltaX = segment.getEndX() - startXSeg;
                    double deltaZ = segment.getEndZ() - startZSeg;
                    double lengthSquared = deltaX * deltaX + deltaZ * deltaZ;
                    if (lengthSquared <= 0.0D) {
                        continue;
                    }
                    double t = ((worldX - startXSeg) * deltaX + (worldZ - startZSeg) * deltaZ)
                            / lengthSquared;
                    t = Math.max(0.0D, Math.min(1.0D, t));
                    double nearestX = startXSeg + deltaX * t;
                    double nearestZ = startZSeg + deltaZ * t;
                    double offsetX = worldX - nearestX;
                    double offsetZ = worldZ - nearestZ;
                    double distanceSquared = offsetX * offsetX + offsetZ * offsetZ;
                    double width = segment.getWidthAt(t);
                    double radius = Math.max(1.0D, width * 0.5D);
                    double bankWidth = RiverConfig.BANK_WIDTH_BASE_BLOCKS + width * 0.25D;
                    double tangentX = segment.getTangentX();
                    double tangentZ = segment.getTangentZ();
                    double side = tangentX * offsetZ - tangentZ * offsetX;
                    boolean innerBend = segment.getCurvatureSign() != 0
                            && side * segment.getCurvatureSign() > 0.0D;
                    boolean outerBend = segment.getCurvatureSign() != 0
                            && side * segment.getCurvatureSign() < 0.0D;
                    double outerBankScale = outerBend ? 0.72D : innerBend ? 1.28D : 1.0D;
                    double floodplainWidth = width >= RiverConfig.FLOODPLAIN_MIN_WIDTH_BLOCKS
                            ? width * 0.4D : 0.0D;
                    double totalRadius = radius + bankWidth * outerBankScale + floodplainWidth;
                    if (distanceSquared > totalRadius * totalRadius) {
                        continue;
                    }

                    double waterLevel = segment.getWaterLevelAt(t);
                    double depth = segment.getDepthAt(t);
                    double distance = Math.sqrt(distanceSquared);
                    double targetSurface;
                    if (distance <= radius) {
                        double across = distance / radius;
                        double bendDepthScale = innerBend ? 0.82D : 1.0D;
                        targetSurface = waterLevel - depth * bendDepthScale * (1.0D - across * across);
                        if (targetSurface < minimumChannelProfile) {
                            minimumChannelProfile = targetSurface;
                            nearestDistanceSquared = distanceSquared;
                            nearestSide = side;
                            nearestRadius = radius;
                            nearestWaterLevel = waterLevel;
                            nearestDepth = depth;
                            nearestWidth = width;
                            nearestCurvature = segment.getCurvatureSign();
                        }
                    } else {
                        double bankDistance = distance - radius;
                        double actualBankWidth = bankWidth * outerBankScale;
                        double bankProgress = Math.min(1.0D, bankDistance / actualBankWidth);
                        double blend = smoothStep(bankProgress);
                        if (outerBend) {
                            blend = smoothStep(Math.min(1.0D, bankProgress * 1.35D));
                        } else if (innerBend) {
                            blend = smoothStep(bankProgress * 0.72D);
                        }
                        double bankSurface = waterLevel + 1.0D
                                + (originalSurface - waterLevel - 1.0D) * blend;
                        targetSurface = Math.max(waterLevel + 1.0D, bankSurface);
                        if (floodplainWidth > 0.0D && bankDistance > actualBankWidth) {
                            double floodProgress = Math.min(1.0D,
                                    (bankDistance - actualBankWidth) / floodplainWidth);
                            double floodBlend = smoothStep(floodProgress);
                            double floodSurface = waterLevel + 1.0D
                                    + (originalSurface - waterLevel - 1.0D) * floodBlend;
                            targetSurface = Math.max(waterLevel + 1.0D, floodSurface);
                        }
                        minimumBankProfile = Math.min(minimumBankProfile, targetSurface);
                    }
                }

                boolean channel = minimumChannelProfile != Double.POSITIVE_INFINITY;
                double minimumProfile = channel ? minimumChannelProfile
                        : minimumBankProfile == Double.POSITIVE_INFINITY ? originalSurface : minimumBankProfile;
                if (minimumProfile == originalSurface && !channel) {
                    continue;
                }
                int waterHeight = channel ? Math.max(1, Math.min(255, (int)Math.floor(nearestWaterLevel))) : 0;
                int targetHeight = Math.max(RiverConfig.MIN_CARVE_FLOOR_Y,
                        Math.min(255, (int)Math.floor(minimumProfile)));
                if (channel) {
                    targetHeight = Math.max(targetHeight,
                            waterHeight - RiverConfig.MAX_CARVE_DEPTH_BLOCKS);
                }
                boolean exposedBar = channel && isExposedBar(seed, worldX, worldZ, nearestDistanceSquared,
                        nearestRadius, nearestSide, nearestCurvature);

                if (channel) {
                    if (exposedBar) {
                        targetHeight = Math.max(targetHeight, waterHeight);
                    }
                    BlockState bed = chooseBed(seed, worldX, worldZ, nearestWidth, nearestDepth,
                            gravel, sand, stone, exposedBar);
                    if (originalSurface > targetHeight) {
                        for (int y = originalSurface - 1; y >= targetHeight; --y) {
                            position.setPos(worldX, y, worldZ);
                            chunk.setBlockState(position, y < waterHeight && !exposedBar ? water : air, false);
                        }
                    } else if (originalSurface < targetHeight) {
                        for (int y = originalSurface; y < targetHeight; ++y) {
                            position.setPos(worldX, y, worldZ);
                            chunk.setBlockState(position, bed, false);
                        }
                    }
                    if (targetHeight > 0) {
                        position.setPos(worldX, targetHeight - 1, worldZ);
                        chunk.setBlockState(position, bed, false);
                    }
                    if (!exposedBar) {
                        for (int y = targetHeight; y < waterHeight; ++y) {
                            position.setPos(worldX, y, worldZ);
                            chunk.setBlockState(position, water, false);
                        }
                    }
                    changed = true;
                } else {
                    if (originalSurface > targetHeight) {
                        for (int y = originalSurface - 1; y >= targetHeight; --y) {
                            position.setPos(worldX, y, worldZ);
                            chunk.setBlockState(position, air, false);
                        }
                        position.setPos(worldX, targetHeight - 1, worldZ);
                        chunk.setBlockState(position, dirt, false);
                    } else if (originalSurface < targetHeight) {
                        for (int y = originalSurface; y < targetHeight; ++y) {
                            position.setPos(worldX, y, worldZ);
                            chunk.setBlockState(position, dirt, false);
                        }
                    }
                    changed = true;
                }
            }
        }

        if (changed) {
            Heightmap.func_222690_a(chunk,
                    java.util.EnumSet.of(Heightmap.Type.WORLD_SURFACE_WG, Heightmap.Type.OCEAN_FLOOR_WG));
        }
    }

    private static MutableBoundingBox[] getStructureBounds(IChunk chunk) {
        List<MutableBoundingBox> bounds = new ArrayList<>();
        for (StructureStart structure : chunk.getStructureStarts().values()) {
            if (structure.isValid()) {
                bounds.add(structure.getBoundingBox());
            }
        }
        return bounds.toArray(new MutableBoundingBox[0]);
    }

    private static boolean intersectsStructure(MutableBoundingBox[] bounds, int x, int z) {
        for (MutableBoundingBox boundsEntry : bounds) {
            if (x >= boundsEntry.minX && x <= boundsEntry.maxX
                    && z >= boundsEntry.minZ && z <= boundsEntry.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static BlockState chooseBed(long seed, int x, int z, double width, double depth,
            BlockState gravel, BlockState sand, BlockState stone, boolean exposedBar) {
        if (exposedBar) {
            return sand;
        }
        int hash = positionHash(seed, x, z);
        if (Math.floorMod(hash, 97) == 0) {
            return stone;
        }
        return width >= 12.0D && Math.floorMod(hash >>> 8, 5) == 0 ? sand : gravel;
    }

    private static boolean isExposedBar(long seed, int x, int z, double distanceSquared, double radius,
            double side, int curvature) {
        if (curvature == 0 || side * curvature <= 0.0D) {
            return false;
        }
        double normalized = Math.sqrt(distanceSquared) / radius;
        return normalized >= 0.58D && normalized <= 0.92D
                && Math.floorMod(positionHash(seed, x, z), 13) == 0;
    }

    private static int positionHash(long seed, int x, int z) {
        long value = seed ^ ((long)x * 341873128712L) ^ ((long)z * 132897987541L);
        value ^= value >>> 30;
        value *= 0xbf58476d1ce4e5b9L;
        value ^= value >>> 27;
        value *= 0x94d049bb133111ebL;
        value ^= value >>> 31;
        return (int)value;
    }

    private static double smoothStep(double value) {
        return value * value * (3.0D - 2.0D * value);
    }
}
