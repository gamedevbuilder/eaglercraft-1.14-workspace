package net.minecraft.world.gen.river;

public final class RiverNetwork {
    private static final char[] FLOW_GLYPHS = {'0', '1', '2', '3', '4', '5', '6', '7'};

    private final int regionX;
    private final int regionZ;
    private final int gridMinX;
    private final int gridMinZ;
    private final int gridWidth;
    private final int gridDepth;
    private final int coreMinX;
    private final int coreMinZ;
    private final int coreCells;
    private final int[] accumulation;
    private final byte[] flowDirection;
    private final boolean[] sources;
    private final boolean[] mouths;
    private final boolean[] lakes;
    private final boolean[] safetyCapped;
    private final int sourceCount;
    private final int routeCount;
    private final int confluenceCount;
    private final int mouthCount;
    private final int lakeCount;
    private final int unresolvedEndpointCount;
    private final RiverSegment[] segments;
    private final RiverSpatialIndex spatialIndex;

    RiverNetwork(int regionX, int regionZ, int gridMinX, int gridMinZ, int gridWidth, int gridDepth,
            int coreMinX, int coreMinZ, int coreCells, int[] accumulation, byte[] flowDirection,
            boolean[] sources, boolean[] mouths, boolean[] lakes, boolean[] safetyCapped,
            RiverSegment[] segments, int sourceCount, int routeCount, int confluenceCount, int mouthCount,
            int lakeCount, int unresolvedEndpointCount) {
        this.regionX = regionX;
        this.regionZ = regionZ;
        this.gridMinX = gridMinX;
        this.gridMinZ = gridMinZ;
        this.gridWidth = gridWidth;
        this.gridDepth = gridDepth;
        this.coreMinX = coreMinX;
        this.coreMinZ = coreMinZ;
        this.coreCells = coreCells;
        this.accumulation = accumulation;
        this.flowDirection = flowDirection;
        this.sources = sources;
        this.mouths = mouths;
        this.lakes = lakes;
        this.safetyCapped = safetyCapped;
        this.sourceCount = sourceCount;
        this.routeCount = routeCount;
        this.confluenceCount = confluenceCount;
        this.mouthCount = mouthCount;
        this.lakeCount = lakeCount;
        this.unresolvedEndpointCount = unresolvedEndpointCount;
        this.segments = segments;
        this.spatialIndex = new RiverSpatialIndex(segments, RiverConfig.SPATIAL_INDEX_MARGIN_BLOCKS);
    }

    public int getRegionX() {
        return this.regionX;
    }

    public int getRegionZ() {
        return this.regionZ;
    }

    public int getAccumulationAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index < 0 ? 0 : this.accumulation[index];
    }

    public byte getFlowDirectionAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index < 0 ? (byte)-1 : this.flowDirection[index];
    }

    public boolean isSourceAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index >= 0 && this.sources[index];
    }

    public boolean isMouthAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index >= 0 && this.mouths[index];
    }

    public boolean isLakeAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index >= 0 && this.lakes[index];
    }

    public boolean isSafetyCappedAtCell(int absoluteCellX, int absoluteCellZ) {
        int index = this.index(absoluteCellX, absoluteCellZ);
        return index >= 0 && this.safetyCapped[index];
    }

    public int getSourceCount() {
        return this.sourceCount;
    }

    public int getRouteCount() {
        return this.routeCount;
    }

    public int getConfluenceCount() {
        return this.confluenceCount;
    }

    public int getMouthCount() {
        return this.mouthCount;
    }

    public int getLakeCount() {
        return this.lakeCount;
    }

    public int getUnresolvedEndpointCount() {
        return this.unresolvedEndpointCount;
    }

    public RiverSegment[] getSegmentsForChunk(int chunkX, int chunkZ) {
        return this.spatialIndex.getSegmentsForChunk(chunkX, chunkZ);
    }

    RiverSegment[] getSegments() {
        return this.segments;
    }

    public int getCoreMinX() {
        return this.coreMinX;
    }

    public int getCoreMinZ() {
        return this.coreMinZ;
    }

    public int getCoreCells() {
        return this.coreCells;
    }

    public String dumpAscii() {
        StringBuilder output = new StringBuilder((this.coreCells * 2 + 8) * (this.coreCells + 3));
        output.append("region ").append(this.regionX).append(',').append(this.regionZ)
                .append(" | flow 0-7: W,NW,N,NE,E,SE,S,SW; class 1-9; S:source M:mouth L:lake !:cap\n");
        output.append("summary sources=").append(this.sourceCount)
                .append(" routes=").append(this.routeCount)
                .append(" confluences=").append(this.confluenceCount)
                .append(" mouths=").append(this.mouthCount)
                .append(" lakes=").append(this.lakeCount)
                .append(" unresolved=").append(this.unresolvedEndpointCount).append('\n');
        output.append('+');
        for (int x = 0; x < this.coreCells; ++x) {
            output.append("--");
        }
        output.append("+\n");

        for (int z = 0; z < this.coreCells; ++z) {
            output.append('|');
            for (int x = 0; x < this.coreCells; ++x) {
                int index = this.index(this.coreMinX + x, this.coreMinZ + z);
                int area = index < 0 ? 0 : this.accumulation[index];
                if (area == 0) {
                    output.append("  ");
                } else {
                    int drainageClass = Math.min(9, Math.max(1,
                            area / RiverConfig.SOURCE_DRAINAGE_WEIGHT));
                    char glyph;
                    if (this.safetyCapped[index]) {
                        glyph = '!';
                    } else if (this.lakes[index]) {
                        glyph = 'L';
                    } else if (this.sources[index]) {
                        glyph = 'S';
                    } else if (this.mouths[index]) {
                        glyph = 'M';
                    } else {
                        int direction = this.flowDirection[index];
                        glyph = direction >= 0 && direction < FLOW_GLYPHS.length
                                ? FLOW_GLYPHS[direction] : '*';
                    }
                    output.append(glyph).append((char)('0' + drainageClass));
                }
            }
            output.append("|\n");
        }

        output.append('+');
        for (int x = 0; x < this.coreCells; ++x) {
            output.append("--");
        }
        return output.append("+\n").toString();
    }

    private int index(int absoluteCellX, int absoluteCellZ) {
        int x = absoluteCellX - this.gridMinX;
        int z = absoluteCellZ - this.gridMinZ;
        if (x < 0 || z < 0 || x >= this.gridWidth || z >= this.gridDepth) {
            return -1;
        }
        return z * this.gridWidth + x;
    }
}
