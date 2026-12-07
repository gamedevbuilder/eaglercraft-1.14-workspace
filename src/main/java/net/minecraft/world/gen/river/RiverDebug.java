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
        if (east.getRegionX() != west.getRegionX() + 1 || east.getRegionZ() != west.getRegionZ()
                || east.getCoreCells() != west.getCoreCells()) {
            LOGGER.error("River border self-check requires horizontally adjacent regions");
            return -1;
        }

        int seamX = west.getCoreMinX() + west.getCoreCells();
        int mismatches = 0;
        for (int z = west.getCoreMinZ(); z < west.getCoreMinZ() + west.getCoreCells(); ++z) {
            for (int x = seamX - 1; x <= seamX; ++x) {
                if (west.getAccumulationAtCell(x, z) != east.getAccumulationAtCell(x, z)
                        || west.getFlowDirectionAtCell(x, z) != east.getFlowDirectionAtCell(x, z)
                        || west.isSourceAtCell(x, z) != east.isSourceAtCell(x, z)
                        || west.isMouthAtCell(x, z) != east.isMouthAtCell(x, z)) {
                    ++mismatches;
                }
            }
        }

        LOGGER.info("River adjacent-region border self-check: regions ({},{}) and ({},{}), {} mismatches",
                west.getRegionX(), west.getRegionZ(), east.getRegionX(), east.getRegionZ(), mismatches);
        return mismatches;
    }
}
