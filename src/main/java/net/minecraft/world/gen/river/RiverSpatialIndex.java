package net.minecraft.world.gen.river;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RiverSpatialIndex {
    private static final RiverSegment[] EMPTY = new RiverSegment[0];
    private final Map<Long, RiverSegment[]> chunkBuckets = new HashMap<>();
    private final int marginBlocks;

    public RiverSpatialIndex(RiverSegment[] segments, int marginBlocks) {
        this.marginBlocks = Math.max(0, marginBlocks);
        Map<Long, List<RiverSegment>> mutableBuckets = new HashMap<>();
        for (RiverSegment segment : segments) {
            double minimumX = Math.min(segment.getStartX(), segment.getEndX());
            double maximumX = Math.max(segment.getStartX(), segment.getEndX());
            double minimumZ = Math.min(segment.getStartZ(), segment.getEndZ());
            double maximumZ = Math.max(segment.getStartZ(), segment.getEndZ());
            int minimumChunkX = ceilDiv((int)Math.floor(minimumX) - 15 - this.marginBlocks, 16);
            int maximumChunkX = Math.floorDiv((int)Math.ceil(maximumX) + this.marginBlocks, 16);
            int minimumChunkZ = ceilDiv((int)Math.floor(minimumZ) - 15 - this.marginBlocks, 16);
            int maximumChunkZ = Math.floorDiv((int)Math.ceil(maximumZ) + this.marginBlocks, 16);
            for (int chunkZ = minimumChunkZ; chunkZ <= maximumChunkZ; ++chunkZ) {
                for (int chunkX = minimumChunkX; chunkX <= maximumChunkX; ++chunkX) {
                    long key = chunkKey(chunkX, chunkZ);
                    mutableBuckets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(segment);
                }
            }
        }

        for (Map.Entry<Long, List<RiverSegment>> entry : mutableBuckets.entrySet()) {
            this.chunkBuckets.put(entry.getKey(), entry.getValue().toArray(new RiverSegment[0]));
        }
    }

    public RiverSegment[] getSegmentsForChunk(int chunkX, int chunkZ) {
        RiverSegment[] candidates = this.chunkBuckets.get(chunkKey(chunkX, chunkZ));
        if (candidates == null) {
            return EMPTY;
        }

        int minimumX = chunkX * 16 - this.marginBlocks;
        int maximumX = chunkX * 16 + 15 + this.marginBlocks;
        int minimumZ = chunkZ * 16 - this.marginBlocks;
        int maximumZ = chunkZ * 16 + 15 + this.marginBlocks;
        RiverSegment[] matches = new RiverSegment[candidates.length];
        int count = 0;
        for (RiverSegment segment : candidates) {
            if (intersects(segment, minimumX, minimumZ, maximumX, maximumZ)) {
                matches[count++] = segment;
            }
        }
        if (count == 0) {
            return EMPTY;
        }
        RiverSegment[] result = new RiverSegment[count];
        System.arraycopy(matches, 0, result, 0, count);
        return result;
    }

    private static boolean intersects(RiverSegment segment, int minimumX, int minimumZ, int maximumX,
            int maximumZ) {
        double x = segment.getStartX();
        double z = segment.getStartZ();
        double deltaX = segment.getEndX() - x;
        double deltaZ = segment.getEndZ() - z;
        double first = 0.0D;
        double last = 1.0D;

        if (deltaX == 0.0D) {
            if (x < minimumX || x > maximumX) {
                return false;
            }
        } else {
            double enter = (minimumX - x) / deltaX;
            double exit = (maximumX - x) / deltaX;
            if (enter > exit) {
                double swap = enter;
                enter = exit;
                exit = swap;
            }
            first = Math.max(first, enter);
            last = Math.min(last, exit);
        }

        if (deltaZ == 0.0D) {
            return z >= minimumZ && z <= maximumZ && first <= last;
        }
        double enter = (minimumZ - z) / deltaZ;
        double exit = (maximumZ - z) / deltaZ;
        if (enter > exit) {
            double swap = enter;
            enter = exit;
            exit = swap;
        }
        first = Math.max(first, enter);
        last = Math.min(last, exit);
        return first <= last;
    }

    private static int ceilDiv(int value, int divisor) {
        return -Math.floorDiv(-value, divisor);
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long)chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }
}
