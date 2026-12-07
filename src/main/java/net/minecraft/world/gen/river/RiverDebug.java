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

        int geometryMismatches = checkSegmentSeam(west, east, horizontal, vertical);
        mismatches += geometryMismatches;
        LOGGER.info("River {}-adjacent border self-check: regions ({},{}) and ({},{}), {} data mismatches, {} geometry mismatches",
                horizontal ? "horizontal" : "vertical",
                west.getRegionX(), west.getRegionZ(), east.getRegionX(), east.getRegionZ(),
                mismatches - geometryMismatches, geometryMismatches);
        return mismatches;
    }

    private static int checkSegmentSeam(RiverNetwork first, RiverNetwork second,
            boolean horizontal, boolean vertical) {
        RiverSegment[] firstSegments = first.getSegments();
        RiverSegment[] secondSegments = second.getSegments();
        boolean[] matched = new boolean[secondSegments.length];
        double seamX = (first.getCoreMinX() + first.getCoreCells()) * (double)RiverConfig.COARSE_CELL_SIZE;
        double seamZ = (first.getCoreMinZ() + first.getCoreCells()) * (double)RiverConfig.COARSE_CELL_SIZE;
        int mismatches = 0;
        for (RiverSegment firstSegment : firstSegments) {
            if (!nearSeam(firstSegment, horizontal, seamX, seamZ)) {
                continue;
            }
            int matchIndex = -1;
            for (int i = 0; i < secondSegments.length; ++i) {
                if (!matched[i] && nearSeam(secondSegments[i], horizontal, seamX, seamZ)
                        && sameSegment(firstSegment, secondSegments[i])) {
                    matchIndex = i;
                    break;
                }
            }
            if (matchIndex < 0) {
                ++mismatches;
            } else {
                matched[matchIndex] = true;
            }
        }
        for (int i = 0; i < secondSegments.length; ++i) {
            if (!matched[i] && nearSeam(secondSegments[i], horizontal, seamX, seamZ)) {
                ++mismatches;
            }
        }
        return mismatches;
    }

    private static boolean nearSeam(RiverSegment segment, boolean horizontal, double seamX, double seamZ) {
        double midpointX = (segment.getStartX() + segment.getEndX()) * 0.5D;
        double midpointZ = (segment.getStartZ() + segment.getEndZ()) * 0.5D;
        double midpoint = horizontal ? midpointX : midpointZ;
        double seam = horizontal ? seamX : seamZ;
        return Math.abs(midpoint - seam) <= RiverConfig.COARSE_CELL_SIZE;
    }

    private static boolean sameSegment(RiverSegment first, RiverSegment second) {
        return close(first.getStartX(), second.getStartX())
                && close(first.getStartZ(), second.getStartZ())
                && close(first.getEndX(), second.getEndX())
                && close(first.getEndZ(), second.getEndZ())
                && close(first.getTangentX(), second.getTangentX())
                && close(first.getTangentZ(), second.getTangentZ())
                && close(first.getAccumulation(), second.getAccumulation())
                && close(first.getWidth(), second.getWidth())
                && close(first.getDepth(), second.getDepth())
                && close(first.getWidthAt(0.0D), second.getWidthAt(0.0D))
                && close(first.getWidthAt(1.0D), second.getWidthAt(1.0D))
                && close(first.getDepthAt(0.0D), second.getDepthAt(0.0D))
                && close(first.getDepthAt(1.0D), second.getDepthAt(1.0D))
                && close(first.getWaterLevelAt(0.0D), second.getWaterLevelAt(0.0D))
                && close(first.getWaterLevelAt(1.0D), second.getWaterLevelAt(1.0D))
                && first.getFlowDirection() == second.getFlowDirection()
                && first.getCurvatureSign() == second.getCurvatureSign()
                && first.getStyleId() == second.getStyleId();
    }

    private static boolean close(double first, double second) {
        return Math.abs(first - second) <= 0.000001D;
    }

    public static boolean checkSpatialIndex() {
        RiverSegment crossing = new RiverSegment(0.0D, 0.0D, 32.0D, 0.0D,
                1.0D, 0.0D, 64.0D, 64.0D, 4.0D, 4.0D, 2.0D, 2.0D,
                64.0D, 64.0D, (byte)4, (byte)0, (byte)0);
        RiverSegment distant = new RiverSegment(200.0D, 200.0D, 200.0D, 240.0D,
                0.0D, 1.0D, 32.0D, 32.0D, 3.0D, 3.0D, 2.0D, 2.0D,
                32.0D, 32.0D, (byte)6, (byte)0, (byte)0);
        RiverSegment nearby = new RiverSegment(80.0D, 80.0D, 80.0D, 112.0D,
                0.0D, 1.0D, 16.0D, 16.0D, 2.0D, 2.0D, 1.0D, 1.0D,
                16.0D, 16.0D, (byte)6, (byte)0, (byte)0);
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
