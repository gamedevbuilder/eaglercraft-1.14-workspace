package net.minecraft.world.gen.river;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class RiverDebug {
    private static final Logger LOGGER = LogManager.getLogger();

    private RiverDebug() {
    }

    public static String dumpRegion(RiverNetwork network) {
        return network.dumpAscii();
    }

    public static int checkAdjacentRegions(RiverNetwork west, RiverNetwork east) {
        boolean horizontal = east.getRegionX() == west.getRegionX() + 1
                && east.getRegionZ() == west.getRegionZ();
        boolean vertical = east.getRegionX() == west.getRegionX()
                && east.getRegionZ() == west.getRegionZ() + 1;
        if ((!horizontal && !vertical) || east.getCoreCells() != west.getCoreCells()) {
            LOGGER.error("River border self-check requires adjacent regions");
            return -1;
        }

        int mismatches = 0;
        int minX = west.getCoreMinX();
        int minZ = west.getCoreMinZ();
        int cells = west.getCoreCells();
        for (int offset = 0; offset < cells; ++offset) {
            int x = horizontal ? minX + cells - 1 : minX + offset;
            int z = vertical ? minZ + cells - 1 : minZ + offset;
            for (int side = 0; side <= 1; ++side) {
                int compareX = horizontal ? x + side : x;
                int compareZ = vertical ? z + side : z;
                if (west.getAccumulationAtCell(compareX, compareZ)
                        != east.getAccumulationAtCell(compareX, compareZ)
                        || west.getFlowDirectionAtCell(compareX, compareZ)
                        != east.getFlowDirectionAtCell(compareX, compareZ)
                        || west.isSourceAtCell(compareX, compareZ) != east.isSourceAtCell(compareX, compareZ)
                        || west.isMouthAtCell(compareX, compareZ) != east.isMouthAtCell(compareX, compareZ)
                        || west.isLakeAtCell(compareX, compareZ) != east.isLakeAtCell(compareX, compareZ)
                        || west.isSafetyCappedAtCell(compareX, compareZ)
                        != east.isSafetyCappedAtCell(compareX, compareZ)) {
                    ++mismatches;
                }
            }
        }

        LOGGER.info("River {}-adjacent border self-check: regions ({},{}) and ({},{}), {} mismatches",
                horizontal ? "horizontal" : "vertical",
                west.getRegionX(), west.getRegionZ(), east.getRegionX(), east.getRegionZ(), mismatches);
        return mismatches;
    }

    public static boolean checkSpatialIndex() {
        RiverSegment crossing = new RiverSegment(0, 0, 32, 0, 64, (byte)4);
        RiverSegment distant = new RiverSegment(200, 200, 200, 240, 32, (byte)6);
        RiverSegment nearby = new RiverSegment(80, 80, 80, 112, 16, (byte)6);
        RiverSpatialIndex index = new RiverSpatialIndex(
                new RiverSegment[] {crossing, distant, nearby}, RiverConfig.SPATIAL_INDEX_MARGIN_BLOCKS);
        boolean originMatches = exactly(index.getSegmentsForChunk(0, 0), crossing);
        boolean upperMatches = exactly(index.getSegmentsForChunk(3, 5), nearby);
        if (!originMatches || !upperMatches) {
            LOGGER.error("River chunk spatial-index self-check failed: origin={}, upper={}",
                    originMatches, upperMatches);
            return false;
        }
        LOGGER.info("River chunk spatial-index self-check: passed exact intersection-plus-margin queries");
        return true;
    }

    private static boolean exactly(RiverSegment[] actual, RiverSegment expected) {
        if (actual.length != 1) {
            return false;
        }
        return actual[0] == expected;
    }
}
