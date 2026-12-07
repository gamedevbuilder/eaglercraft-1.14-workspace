package net.minecraft.world.gen.river;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.util.Util;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class RiverRegionGenerator {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final int[] SOURCE_RELIEF_X = {-RiverConfig.SOURCE_RELIEF_RADIUS_CELLS,
            RiverConfig.SOURCE_RELIEF_RADIUS_CELLS, 0, 0};
    private static final int[] SOURCE_RELIEF_Z = {0, 0, -RiverConfig.SOURCE_RELIEF_RADIUS_CELLS,
            RiverConfig.SOURCE_RELIEF_RADIUS_CELLS};
    private static final int[] ROUTE_X = {-1, -1, 0, 1, 1, 1, 0, -1};
    private static final int[] ROUTE_Z = {0, -1, -1, -1, 0, 1, 1, 1};
    private static final int BASIN_WIDTH = RiverConfig.BASIN_WINDOW_RADIUS_CELLS * 2 + 1;
    private static final int BASIN_CELLS = BASIN_WIDTH * BASIN_WIDTH;

    private final long seed;
    private final TerrainHeightSampler heightSampler;
    private final int[] basinHeights = new int[BASIN_CELLS];
    private final int[] basinCosts = new int[BASIN_CELLS];
    private final int[] basinParents = new int[BASIN_CELLS];
    private final boolean[] basinVisited = new boolean[BASIN_CELLS];
    private final int[] basinPath = new int[BASIN_CELLS];
    private long samplingNanos;
    private int samplingCount;
    private final Map<Long, RiverNetwork> cache = new LinkedHashMap<Long, RiverNetwork>(
            RiverConfig.REGION_CACHE_SIZE, 0.75F, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, RiverNetwork> eldest) {
            return this.size() > RiverConfig.REGION_CACHE_SIZE;
        }
    };
    private boolean selfCheckComplete;

    public RiverRegionGenerator(long seed, TerrainHeightSampler heightSampler) {
        this.seed = seed;
        this.heightSampler = heightSampler;
    }

    public synchronized RiverNetwork getRegion(int regionX, int regionZ) {
        long key = ((long)regionX << 32) ^ (regionZ & 0xffffffffL);
        RiverNetwork network = this.cache.get(key);
        if (network == null) {
            network = this.buildRegion(regionX, regionZ);
            this.cache.put(key, network);
            if (RiverConfig.DEBUG_SELF_CHECK && !this.selfCheckComplete) {
                RiverNetwork adjacent = this.buildRegion(regionX + 1, regionZ);
                this.cache.put(((long)(regionX + 1) << 32) ^ (regionZ & 0xffffffffL), adjacent);
                RiverDebug.checkAdjacentRegions(network, adjacent);
                this.selfCheckComplete = true;
            }
            if (RiverConfig.DEBUG_DUMP) {
                LOGGER.info("{}", RiverDebug.dumpRegion(network));
            }
        }
        return network;
    }

    private RiverNetwork buildRegion(int regionX, int regionZ) {
        // Absolute source coordinates and the fixed route bound make overlap results region-independent.
        int cellsPerRegion = RiverConfig.REGION_SIZE_BLOCKS / RiverConfig.COARSE_CELL_SIZE;
        int coreMinX = regionX * cellsPerRegion;
        int coreMinZ = regionZ * cellsPerRegion;
        int margin = RiverConfig.MAX_ROUTE_STEPS * 2 + RiverConfig.SOURCE_SPACING_CELLS + 2;
        int gridMinX = coreMinX - margin;
        int gridMinZ = coreMinZ - margin;
        int gridWidth = cellsPerRegion + margin * 2;
        int gridDepth = cellsPerRegion + margin * 2;
        int size = gridWidth * gridDepth;
        int[] heights = new int[size];
        java.util.Arrays.fill(heights, Integer.MIN_VALUE);
        int[] accumulation = new int[size];
        byte[] flowDirection = new byte[size];
        java.util.Arrays.fill(flowDirection, (byte)-1);
        boolean[] sources = new boolean[size];
        boolean[] mouths = new boolean[size];
        int[] routeIndices = new int[RiverConfig.MAX_ROUTE_STEPS + 1];
        this.samplingNanos = 0L;
        this.samplingCount = 0;

        int candidateMinX = coreMinX - RiverConfig.MAX_ROUTE_STEPS - RiverConfig.SOURCE_SPACING_CELLS;
        int candidateMaxX = coreMinX + cellsPerRegion - 1 + RiverConfig.MAX_ROUTE_STEPS
                + RiverConfig.SOURCE_SPACING_CELLS;
        int candidateMinZ = coreMinZ - RiverConfig.MAX_ROUTE_STEPS - RiverConfig.SOURCE_SPACING_CELLS;
        int candidateMaxZ = coreMinZ + cellsPerRegion - 1 + RiverConfig.MAX_ROUTE_STEPS
                + RiverConfig.SOURCE_SPACING_CELLS;
        int firstSourceX = ceilToMultiple(candidateMinX, RiverConfig.SOURCE_SPACING_CELLS);
        int firstSourceZ = ceilToMultiple(candidateMinZ, RiverConfig.SOURCE_SPACING_CELLS);
        int lastSourceX = Math.floorDiv(candidateMaxX, RiverConfig.SOURCE_SPACING_CELLS)
                * RiverConfig.SOURCE_SPACING_CELLS;
        int lastSourceZ = Math.floorDiv(candidateMaxZ, RiverConfig.SOURCE_SPACING_CELLS)
                * RiverConfig.SOURCE_SPACING_CELLS;

        for (int sourceZ = firstSourceZ; sourceZ <= lastSourceZ; sourceZ += RiverConfig.SOURCE_SPACING_CELLS) {
            for (int sourceX = firstSourceX; sourceX <= lastSourceX; sourceX += RiverConfig.SOURCE_SPACING_CELLS) {
                if (Math.floorMod(sourceHash(this.seed, sourceX, sourceZ),
                        RiverConfig.SOURCE_SELECTION_DENOMINATOR) != 0) {
                    continue;
                }
                int sourceIndex = index(sourceX, sourceZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                int sourceHeight = this.sampleHeight(sourceX, sourceZ, heights, gridMinX, gridMinZ, gridWidth,
                        gridDepth);
                if (sourceHeight < RiverConfig.MIN_SOURCE_HEIGHT) {
                    continue;
                }
                int minimumHeight = sourceHeight;
                int maximumHeight = sourceHeight;
                for (int i = 0; i < SOURCE_RELIEF_X.length; ++i) {
                    int sampled = this.sampleHeight(sourceX + SOURCE_RELIEF_X[i], sourceZ + SOURCE_RELIEF_Z[i],
                            heights, gridMinX, gridMinZ, gridWidth, gridDepth);
                    minimumHeight = Math.min(minimumHeight, sampled);
                    maximumHeight = Math.max(maximumHeight, sampled);
                }
                if (maximumHeight - minimumHeight < RiverConfig.MIN_SOURCE_RELIEF) {
                    continue;
                }

                sources[sourceIndex] = true;
                int routeLength = 0;
                int cellX = sourceX;
                int cellZ = sourceZ;
                boolean reachedMouth = false;
                boolean routeLooped = false;
                int routeSteps = 0;
                while (routeSteps <= RiverConfig.MAX_ROUTE_STEPS) {
                    int index = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                    if (containsRouteCell(routeIndices, routeLength, index)) {
                        break;
                    }
                    routeIndices[routeLength++] = index;
                    int currentHeight = this.sampleHeight(cellX, cellZ, heights, gridMinX, gridMinZ, gridWidth,
                            gridDepth);
                    if (currentHeight <= RiverConfig.SEA_LEVEL + 1) {
                        reachedMouth = true;
                        break;
                    }

                    int nextDirection = -1;
                    int nextHeight = currentHeight;
                    for (int pass = 0; pass < 2; ++pass) {
                        for (int direction = pass; direction < ROUTE_X.length; direction += 2) {
                            int nextX = cellX + ROUTE_X[direction];
                            int nextZ = cellZ + ROUTE_Z[direction];
                            int sampled = this.sampleHeight(nextX, nextZ, heights, gridMinX, gridMinZ, gridWidth,
                                    gridDepth);
                            if (sampled < nextHeight) {
                                nextHeight = sampled;
                                nextDirection = direction;
                            }
                        }
                        if (nextDirection >= 0) {
                            break;
                        }
                    }
                    if (nextDirection < 0) {
                        // Route through a locally filled depression to a lower spill point when one is nearby.
                        int escapeLength = this.findBasinEscape(cellX, cellZ, currentHeight, heights,
                                gridMinX, gridMinZ, gridWidth, gridDepth);
                        if (escapeLength < 2) {
                            break;
                        }
                        for (int pathIndex = 1; pathIndex < escapeLength; ++pathIndex) {
                            int from = this.basinPath[pathIndex - 1];
                            int to = this.basinPath[pathIndex];
                            int fromX = cellX + from % BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                            int fromZ = cellZ + from / BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                            int toX = cellX + to % BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                            int toZ = cellZ + to / BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                            int toIndex = index(toX, toZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                            if (containsRouteCell(routeIndices, routeLength, toIndex)) {
                                routeLooped = true;
                                break;
                            }
                            int pathDirection = directionBetween(toX - fromX, toZ - fromZ);
                            flowDirection[index(fromX, fromZ, gridMinX, gridMinZ, gridWidth, gridDepth)] =
                                    (byte)pathDirection;
                            cellX = toX;
                            cellZ = toZ;
                            ++routeSteps;
                            int pathHeight = this.sampleHeight(cellX, cellZ, heights, gridMinX, gridMinZ,
                                    gridWidth, gridDepth);
                            if (pathHeight <= RiverConfig.SEA_LEVEL + 1) {
                                routeIndices[routeLength++] = toIndex;
                                mouths[toIndex] = true;
                                reachedMouth = true;
                                break;
                            }
                            if (pathIndex < escapeLength - 1) {
                                routeIndices[routeLength++] = toIndex;
                            }
                            if (routeSteps >= RiverConfig.MAX_ROUTE_STEPS) {
                                break;
                            }
                        }
                        if (routeLooped || reachedMouth || routeSteps >= RiverConfig.MAX_ROUTE_STEPS) {
                            break;
                        }
                        continue;
                    }
                    flowDirection[index] = (byte)nextDirection;
                    cellX += ROUTE_X[nextDirection];
                    cellZ += ROUTE_Z[nextDirection];
                    ++routeSteps;
                }

                for (int i = 0; i < routeLength; ++i) {
                    accumulation[routeIndices[i]] += RiverConfig.SOURCE_DRAINAGE_WEIGHT;
                }
                if (reachedMouth && routeLength > 0) {
                    mouths[routeIndices[routeLength - 1]] = true;
                }
            }
        }

        if (RiverConfig.DEBUG_TIMINGS) {
            LOGGER.info("River coarse terrain sampling: region ({},{}), {} lazy samples at {}-block spacing "
                    + "in {} ms (cold build)", regionX, regionZ, this.samplingCount,
                    RiverConfig.COARSE_CELL_SIZE, this.samplingNanos / 1000000.0D);
        }

        return new RiverNetwork(regionX, regionZ, gridMinX, gridMinZ, gridWidth, gridDepth,
                coreMinX, coreMinZ, cellsPerRegion, accumulation, flowDirection, sources, mouths);
    }

    private int sampleHeight(int cellX, int cellZ, int[] heights, int gridMinX, int gridMinZ, int gridWidth,
            int gridDepth) {
        int index = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
        if (index < 0) {
            throw new IllegalStateException("River route exceeded its configured terrain sampling margin");
        }
        int height = heights[index];
        if (height == Integer.MIN_VALUE) {
            int worldX = cellX * RiverConfig.COARSE_CELL_SIZE;
            int worldZ = cellZ * RiverConfig.COARSE_CELL_SIZE;
            long sampleStarted = Util.nanoTime();
            height = this.heightSampler.sampleHeight(worldX, worldZ);
            this.samplingNanos += Util.nanoTime() - sampleStarted;
            ++this.samplingCount;
            heights[index] = height;
        }
        return height;
    }

    private int findBasinEscape(int centerX, int centerZ, int centerHeight, int[] heights, int gridMinX,
            int gridMinZ, int gridWidth, int gridDepth) {
        int radius = RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
        int center = radius * BASIN_WIDTH + radius;
        java.util.Arrays.fill(this.basinCosts, Integer.MAX_VALUE);
        java.util.Arrays.fill(this.basinParents, -1);
        java.util.Arrays.fill(this.basinVisited, false);
        for (int z = 0; z < BASIN_WIDTH; ++z) {
            for (int x = 0; x < BASIN_WIDTH; ++x) {
                this.basinHeights[z * BASIN_WIDTH + x] = this.sampleHeight(centerX + x - radius,
                        centerZ + z - radius, heights, gridMinX, gridMinZ, gridWidth, gridDepth);
            }
        }

        this.basinCosts[center] = centerHeight;
        int bestExit = -1;
        int bestSpillHeight = Integer.MAX_VALUE;
        for (int visitedCount = 0; visitedCount < BASIN_CELLS; ++visitedCount) {
            int current = -1;
            int currentCost = Integer.MAX_VALUE;
            for (int i = 0; i < BASIN_CELLS; ++i) {
                if (!this.basinVisited[i] && this.basinCosts[i] < currentCost) {
                    current = i;
                    currentCost = this.basinCosts[i];
                }
            }
            if (current < 0 || currentCost > bestSpillHeight) {
                break;
            }
            this.basinVisited[current] = true;
            int x = current % BASIN_WIDTH;
            int z = current / BASIN_WIDTH;
            if (Math.max(Math.abs(x - radius), Math.abs(z - radius)) > 1
                    && this.basinHeights[current] < centerHeight && currentCost < bestSpillHeight) {
                bestExit = current;
                bestSpillHeight = currentCost;
            }

            for (int direction = 0; direction < ROUTE_X.length; ++direction) {
                int nextX = x + ROUTE_X[direction];
                int nextZ = z + ROUTE_Z[direction];
                if (nextX < 0 || nextZ < 0 || nextX >= BASIN_WIDTH || nextZ >= BASIN_WIDTH) {
                    continue;
                }
                int next = nextZ * BASIN_WIDTH + nextX;
                int cost = Math.max(currentCost, this.basinHeights[next]);
                if (!this.basinVisited[next] && cost < this.basinCosts[next]) {
                    this.basinCosts[next] = cost;
                    this.basinParents[next] = current;
                }
            }
        }
        if (bestExit < 0) {
            return 0;
        }

        int pathLength = 0;
        for (int current = bestExit; current >= 0; current = this.basinParents[current]) {
            this.basinPath[pathLength++] = current;
            if (current == center) {
                break;
            }
        }
        if (this.basinPath[pathLength - 1] != center) {
            return 0;
        }
        for (int left = 0, right = pathLength - 1; left < right; ++left, --right) {
            int swap = this.basinPath[left];
            this.basinPath[left] = this.basinPath[right];
            this.basinPath[right] = swap;
        }
        return pathLength;
    }

    private static int directionBetween(int dx, int dz) {
        for (int direction = 0; direction < ROUTE_X.length; ++direction) {
            if (ROUTE_X[direction] == dx && ROUTE_Z[direction] == dz) {
                return direction;
            }
        }
        return -1;
    }

    private static boolean containsRouteCell(int[] routeIndices, int routeLength, int cellIndex) {
        for (int i = 0; i < routeLength; ++i) {
            if (routeIndices[i] == cellIndex) {
                return true;
            }
        }
        return false;
    }

    private static int index(int cellX, int cellZ, int gridMinX, int gridMinZ, int gridWidth, int gridDepth) {
        int x = cellX - gridMinX;
        int z = cellZ - gridMinZ;
        if (x < 0 || z < 0 || x >= gridWidth || z >= gridDepth) {
            return -1;
        }
        return z * gridWidth + x;
    }

    private static int ceilToMultiple(int value, int multiple) {
        return -Math.floorDiv(-value, multiple) * multiple;
    }

    private static int sourceHash(long seed, int x, int z) {
        long value = seed ^ ((long)x * 341873128712L) ^ ((long)z * 132897987541L);
        value ^= value >>> 30;
        value *= 0xbf58476d1ce4e5b9L;
        value ^= value >>> 27;
        value *= 0x94d049bb133111ebL;
        value ^= value >>> 31;
        return (int)value;
    }

    public interface TerrainHeightSampler {
        int sampleHeight(int blockX, int blockZ);
    }
}
