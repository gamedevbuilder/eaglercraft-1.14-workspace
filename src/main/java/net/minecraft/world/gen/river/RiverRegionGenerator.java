package net.minecraft.world.gen.river;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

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
    private static final int SEAM_OVERLAP_CELLS = 1;

    private final long seed;
    private final TerrainHeightSampler heightSampler;
    private final int[] basinHeights = new int[BASIN_CELLS];
    private final int[] basinCosts = new int[BASIN_CELLS];
    private final int[] basinParents = new int[BASIN_CELLS];
    private final boolean[] basinVisited = new boolean[BASIN_CELLS];
    private final int[] basinPath = new int[BASIN_CELLS];
    private final Map<Long, Integer> heightCache = new LinkedHashMap<Long, Integer>(
            RiverConfig.TERRAIN_CACHE_SIZE, 0.75F, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Integer> eldest) {
            return this.size() > RiverConfig.TERRAIN_CACHE_SIZE;
        }
    };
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
        long key = regionKey(regionX, regionZ);
        RiverNetwork network = this.cache.get(key);
        if (network == null) {
            network = this.buildRegion(regionX, regionZ);
            this.cache.put(key, network);
            if (RiverConfig.DEBUG_SELF_CHECK && !this.selfCheckComplete) {
                RiverNetwork adjacent = this.buildRegion(regionX + 1, regionZ);
                this.cache.put(regionKey(regionX + 1, regionZ), adjacent);
                RiverDebug.checkAdjacentRegions(network, adjacent);
                RiverNetwork verticalAdjacent = this.buildRegion(regionX, regionZ + 1);
                this.cache.put(regionKey(regionX, regionZ + 1), verticalAdjacent);
                RiverDebug.checkAdjacentRegions(network, verticalAdjacent);
                RiverDebug.checkSpatialIndex();
                this.selfCheckComplete = true;
            }
            if (RiverConfig.DEBUG_DUMP) {
                LOGGER.info("{}", RiverDebug.dumpRegion(network));
            }
        }
        return network;
    }

    private RiverNetwork buildRegion(int regionX, int regionZ) {
        long buildStarted = Util.nanoTime();
        int cellsPerRegion = RiverConfig.REGION_SIZE_BLOCKS / RiverConfig.COARSE_CELL_SIZE;
        int coreMinX = regionX * cellsPerRegion;
        int coreMinZ = regionZ * cellsPerRegion;
        int sourceReach = RiverConfig.MAX_UPSTREAM_SOURCE_DISTANCE_CELLS;
        int margin = sourceReach + RiverConfig.BASIN_WINDOW_RADIUS_CELLS + 2;
        int gridMinX = coreMinX - margin;
        int gridMinZ = coreMinZ - margin;
        int gridWidth = cellsPerRegion + margin * 2;
        int gridDepth = cellsPerRegion + margin * 2;
        int size = gridWidth * gridDepth;
        int[] heights = new int[size];
        Arrays.fill(heights, Integer.MIN_VALUE);
        int[] accumulation = new int[size];
        int[] waterLevels = new int[size];
        Arrays.fill(waterLevels, Integer.MAX_VALUE);
        byte[] flowDirection = new byte[size];
        Arrays.fill(flowDirection, (byte)-1);
        boolean[] sources = new boolean[size];
        boolean[] mouths = new boolean[size];
        boolean[] lakes = new boolean[size];
        boolean[] safetyCapped = new boolean[size];
        int[] routeIndices = new int[RiverConfig.MAX_ROUTE_SAFETY_STEPS + 1];
        this.samplingNanos = 0L;
        this.samplingCount = 0;
        int routeCount = 0;
        int unresolvedEndpoints = 0;

        int candidateMinX = coreMinX - sourceReach - SEAM_OVERLAP_CELLS;
        int candidateMaxX = coreMinX + cellsPerRegion - 1 + sourceReach + SEAM_OVERLAP_CELLS;
        int candidateMinZ = coreMinZ - sourceReach - SEAM_OVERLAP_CELLS;
        int candidateMaxZ = coreMinZ + cellsPerRegion - 1 + sourceReach + SEAM_OVERLAP_CELLS;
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
                Set<Long> visited = new HashSet<>();
                int routeLength = 0;
                int cellX = sourceX;
                int cellZ = sourceZ;
                boolean reachedMouth = false;
                boolean reachedLake = false;
                boolean safetyCapHit = false;
                int routeSteps = 0;

                while (routeSteps < RiverConfig.MAX_ROUTE_SAFETY_STEPS) {
                    long currentKey = cellKey(cellX, cellZ);
                    if (!visited.add(currentKey)) {
                        int currentIndex = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                        if (currentIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                            lakes[currentIndex] = true;
                        }
                        reachedLake = true;
                        break;
                    }
                    int currentIndex = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                    routeIndices[routeLength++] = currentIndex;
                    int currentHeight = this.sampleHeight(cellX, cellZ, heights, gridMinX, gridMinZ, gridWidth,
                            gridDepth);
                    if (currentHeight <= RiverConfig.SEA_LEVEL + 1) {
                        if (currentIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                            mouths[currentIndex] = true;
                        }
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

                    if (nextDirection >= 0) {
                        if (currentIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                            flowDirection[currentIndex] = (byte)nextDirection;
                        }
                        cellX += ROUTE_X[nextDirection];
                        cellZ += ROUTE_Z[nextDirection];
                        ++routeSteps;
                        continue;
                    }

                    int escapeLength = this.findBasinEscape(cellX, cellZ, currentHeight, heights,
                            gridMinX, gridMinZ, gridWidth, gridDepth);
                    if (escapeLength < 2) {
                        if (currentIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                            lakes[currentIndex] = true;
                        }
                        reachedLake = true;
                        break;
                    }

                    boolean basinLooped = false;
                    int basinCenterX = cellX;
                    int basinCenterZ = cellZ;
                    for (int pathIndex = 1; pathIndex < escapeLength; ++pathIndex) {
                        if (routeSteps >= RiverConfig.MAX_ROUTE_SAFETY_STEPS) {
                            break;
                        }
                        int from = this.basinPath[pathIndex - 1];
                        int to = this.basinPath[pathIndex];
                        int fromX = basinCenterX + from % BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                        int fromZ = basinCenterZ + from / BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                        int toX = basinCenterX + to % BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                        int toZ = basinCenterZ + to / BASIN_WIDTH - RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
                        int fromIndex = index(fromX, fromZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                        int direction = directionBetween(toX - fromX, toZ - fromZ);
                        if (fromIndex >= 0 && withinSourceInfluence(fromX, fromZ, sourceX, sourceZ)) {
                            flowDirection[fromIndex] = (byte)direction;
                        }
                        cellX = toX;
                        cellZ = toZ;
                        ++routeSteps;
                        if (!visited.add(cellKey(cellX, cellZ))) {
                            int loopIndex = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                            if (loopIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                                lakes[loopIndex] = true;
                            }
                            reachedLake = true;
                            basinLooped = true;
                            break;
                        }
                        int toIndex = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                        routeIndices[routeLength++] = toIndex;
                        int pathHeight = this.sampleHeight(cellX, cellZ, heights, gridMinX, gridMinZ, gridWidth,
                                gridDepth);
                        if (pathHeight <= RiverConfig.SEA_LEVEL + 1) {
                            if (toIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                                mouths[toIndex] = true;
                            }
                            reachedMouth = true;
                            break;
                        }
                    }
                    if (basinLooped || reachedMouth
                            || routeSteps >= RiverConfig.MAX_ROUTE_SAFETY_STEPS) {
                        break;
                    }
                }

                if (!reachedMouth && !reachedLake && routeSteps >= RiverConfig.MAX_ROUTE_SAFETY_STEPS) {
                    int endpointIndex = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                    if (endpointIndex >= 0 && withinSourceInfluence(cellX, cellZ, sourceX, sourceZ)) {
                        safetyCapped[endpointIndex] = true;
                    }
                    safetyCapHit = true;
                    if (routeLength == 0 || routeIndices[routeLength - 1] != endpointIndex) {
                        routeIndices[routeLength++] = endpointIndex;
                    }
                    LOGGER.warn("River route safety cap hit: seed {}, source ({},{}), endpoint ({},{}), {} steps",
                            this.seed, sourceX, sourceZ, cellX, cellZ, routeSteps);
                }

                int routeWaterLevel = sourceHeight;
                for (int i = 0; i < routeLength; ++i) {
                    int routeIndex = routeIndices[i];
                    if (routeIndex >= 0) {
                        routeWaterLevel = Math.min(routeWaterLevel, heights[routeIndex]);
                        waterLevels[routeIndex] = Math.min(waterLevels[routeIndex], routeWaterLevel);
                    }
                }

                boolean routeIntersectsCore = false;
                for (int i = 0; i < routeLength; ++i) {
                    int routeIndex = routeIndices[i];
                    if (routeIndex >= 0) {
                        int routeX = gridMinX + routeIndex % gridWidth;
                        int routeZ = gridMinZ + routeIndex / gridWidth;
                        if (withinSourceInfluence(routeX, routeZ, sourceX, sourceZ)) {
                            accumulation[routeIndex] += RiverConfig.SOURCE_DRAINAGE_WEIGHT;
                            routeIntersectsCore |= isInsideCore(routeX, routeZ, coreMinX, coreMinZ, cellsPerRegion);
                        }
                    }
                }
                if (routeIntersectsCore) {
                    ++routeCount;
                    if (safetyCapHit) {
                        ++unresolvedEndpoints;
                    }
                }
                if (reachedMouth && routeLength > 0) {
                    int mouthIndex = routeIndices[routeLength - 1];
                    int mouthX = gridMinX + mouthIndex % gridWidth;
                    int mouthZ = gridMinZ + mouthIndex / gridWidth;
                    if (mouthIndex >= 0 && withinSourceInfluence(mouthX, mouthZ, sourceX, sourceZ)) {
                        mouths[mouthIndex] = true;
                    }
                }
            }
        }

        RiverSegment[] segments = buildSegments(this.seed, heights, accumulation, waterLevels, flowDirection,
                gridMinX, gridMinZ, gridWidth, gridDepth);
        RiverNetwork network = new RiverNetwork(regionX, regionZ, gridMinX, gridMinZ, gridWidth, gridDepth,
                coreMinX, coreMinZ, cellsPerRegion, accumulation, flowDirection, sources, mouths, lakes,
                safetyCapped, segments,
                countRegion(sources, gridMinX, gridMinZ, gridWidth, coreMinX, coreMinZ, cellsPerRegion), routeCount,
                countConfluences(accumulation, gridMinX, gridMinZ, gridWidth, coreMinX, coreMinZ, cellsPerRegion),
                countRegion(mouths, gridMinX, gridMinZ, gridWidth, coreMinX, coreMinZ, cellsPerRegion),
                countRegion(lakes, gridMinX, gridMinZ, gridWidth, coreMinX, coreMinZ, cellsPerRegion),
                unresolvedEndpoints);
        if (RiverConfig.DEBUG_TIMINGS) {
            long buildNanos = Util.nanoTime() - buildStarted;
            LOGGER.info("River region ({},{}): {} coarse samples in {} ms; total cold build {} ms",
                    regionX, regionZ, this.samplingCount, this.samplingNanos / 1000000.0D,
                    buildNanos / 1000000.0D);
        }
        return network;
    }

    private int sampleHeight(int cellX, int cellZ, int[] heights, int gridMinX, int gridMinZ, int gridWidth,
            int gridDepth) {
        int index = index(cellX, cellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
        if (index >= 0) {
            int height = heights[index];
            if (height == Integer.MIN_VALUE) {
                long key = cellKey(cellX, cellZ);
                Integer cached = this.heightCache.get(key);
                if (cached == null) {
                    height = this.sampleAbsoluteHeight(cellX, cellZ);
                    this.heightCache.put(key, height);
                } else {
                    height = cached;
                }
                heights[index] = height;
            }
            return height;
        }

        long key = cellKey(cellX, cellZ);
        Integer cached = this.heightCache.get(key);
        if (cached != null) {
            return cached;
        }
        int height = this.sampleAbsoluteHeight(cellX, cellZ);
        this.heightCache.put(key, height);
        return height;
    }

    private int sampleAbsoluteHeight(int cellX, int cellZ) {
        int worldX = cellX * RiverConfig.COARSE_CELL_SIZE;
        int worldZ = cellZ * RiverConfig.COARSE_CELL_SIZE;
        long sampleStarted = Util.nanoTime();
        int height = this.heightSampler.sampleHeight(worldX, worldZ);
        this.samplingNanos += Util.nanoTime() - sampleStarted;
        ++this.samplingCount;
        return height;
    }

    private int findBasinEscape(int centerX, int centerZ, int centerHeight, int[] heights, int gridMinX,
            int gridMinZ, int gridWidth, int gridDepth) {
        int radius = RiverConfig.BASIN_WINDOW_RADIUS_CELLS;
        int center = radius * BASIN_WIDTH + radius;
        Arrays.fill(this.basinCosts, Integer.MAX_VALUE);
        Arrays.fill(this.basinParents, -1);
        Arrays.fill(this.basinVisited, false);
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

    private static RiverSegment[] buildSegments(long seed, int[] heights, int[] accumulation, int[] waterLevels,
            byte[] flowDirection, int gridMinX, int gridMinZ, int gridWidth, int gridDepth) {
        ArrayList<RiverSegment> segments = new ArrayList<>();
        for (int index = 0; index < accumulation.length; ++index) {
            int direction = flowDirection[index];
            if (accumulation[index] <= 0 || direction < 0) {
                continue;
            }
            int cellX = gridMinX + index % gridWidth;
            int cellZ = gridMinZ + index / gridWidth;
            int nextCellX = cellX + ROUTE_X[direction];
            int nextCellZ = cellZ + ROUTE_Z[direction];
            int nextIndex = index(nextCellX, nextCellZ, gridMinX, gridMinZ, gridWidth, gridDepth);
            if (nextIndex < 0) {
                continue;
            }

            int downstreamDirection = flowDirection[nextIndex] >= 0
                    ? flowDirection[nextIndex] : direction;
            double startTangentX = ROUTE_X[direction];
            double startTangentZ = ROUTE_Z[direction];
            double startTangentLength = Math.sqrt(startTangentX * startTangentX
                    + startTangentZ * startTangentZ);
            startTangentX /= startTangentLength;
            startTangentZ /= startTangentLength;
            double endTangentX = ROUTE_X[downstreamDirection];
            double endTangentZ = ROUTE_Z[downstreamDirection];
            double endTangentLength = Math.sqrt(endTangentX * endTangentX + endTangentZ * endTangentZ);
            endTangentX /= endTangentLength;
            endTangentZ /= endTangentLength;

            double edgeLength = Math.sqrt(ROUTE_X[direction] * ROUTE_X[direction]
                    + ROUTE_Z[direction] * ROUTE_Z[direction]) * RiverConfig.COARSE_CELL_SIZE;
            int startDrop = localDrop(heights[index], heights[nextIndex]);
            int endDrop = startDrop;
            if (flowDirection[nextIndex] >= 0) {
                int followingX = nextCellX + ROUTE_X[downstreamDirection];
                int followingZ = nextCellZ + ROUTE_Z[downstreamDirection];
                int followingIndex = index(followingX, followingZ, gridMinX, gridMinZ, gridWidth, gridDepth);
                if (followingIndex >= 0) {
                    endDrop = localDrop(heights[nextIndex], heights[followingIndex]);
                }
            }

            double startOffset = smoothNoise(seed, cellX, cellZ) * meanderAmplitude(startDrop);
            double endOffset = smoothNoise(seed, nextCellX, nextCellZ) * meanderAmplitude(endDrop);
            double startX = cellX * (double)RiverConfig.COARSE_CELL_SIZE - startTangentZ * startOffset;
            double startZ = cellZ * (double)RiverConfig.COARSE_CELL_SIZE + startTangentX * startOffset;
            double endX = nextCellX * (double)RiverConfig.COARSE_CELL_SIZE - endTangentZ * endOffset;
            double endZ = nextCellZ * (double)RiverConfig.COARSE_CELL_SIZE + endTangentX * endOffset;
            double handleLength = edgeLength / 3.0D;
            double control1X = startX + startTangentX * handleLength;
            double control1Z = startZ + startTangentZ * handleLength;
            double control2X = endX - endTangentX * handleLength;
            double control2Z = endZ - endTangentZ * handleLength;

            double startAccumulation = accumulation[index];
            double endAccumulation = Math.max(startAccumulation, accumulation[nextIndex]);
            double startContributors = startAccumulation / RiverConfig.SOURCE_DRAINAGE_WEIGHT;
            double endContributors = endAccumulation / RiverConfig.SOURCE_DRAINAGE_WEIGHT;
            double startWidth = widthForContributors(startContributors);
            double endWidth = widthForContributors(endContributors);
            double startDepth = depthForContributors(startContributors);
            double endDepth = depthForContributors(endContributors);
            int rawStartWaterLevel = waterLevels[index] == Integer.MAX_VALUE
                    ? heights[index] : waterLevels[index];
            int rawEndWaterLevel = waterLevels[nextIndex] == Integer.MAX_VALUE
                    ? heights[nextIndex] : waterLevels[nextIndex];
            double startWaterLevel = rawStartWaterLevel;
            double endWaterLevel = Math.min(startWaterLevel, rawEndWaterLevel);
            int steps = Math.max(1,
                    (int)Math.ceil(edgeLength / RiverConfig.CENTRELINE_SAMPLE_SPACING_BLOCKS));
            for (int step = 0; step < steps; ++step) {
                double t0 = step / (double)steps;
                double t1 = (step + 1) / (double)steps;
                double mid = (t0 + t1) * 0.5D;
                double pointX = cubic(startX, control1X, control2X, endX, t0);
                double pointZ = cubic(startZ, control1Z, control2Z, endZ, t0);
                double nextX = cubic(startX, control1X, control2X, endX, t1);
                double nextZ = cubic(startZ, control1Z, control2Z, endZ, t1);
                double derivativeX = cubicDerivative(startX, control1X, control2X, endX, mid);
                double derivativeZ = cubicDerivative(startZ, control1Z, control2Z, endZ, mid);
                double tangentLength = Math.sqrt(derivativeX * derivativeX + derivativeZ * derivativeZ);
                if (tangentLength > 0.0D) {
                    derivativeX /= tangentLength;
                    derivativeZ /= tangentLength;
                }
                double secondX = cubicSecondDerivative(startX, control1X, control2X, endX, mid);
                double secondZ = cubicSecondDerivative(startZ, control1Z, control2Z, endZ, mid);
                double curvature = derivativeX * secondZ - derivativeZ * secondX;
                byte curvatureSign = (byte)(curvature > 0.0D ? 1 : curvature < 0.0D ? -1 : 0);
                segments.add(new RiverSegment(pointX, pointZ, nextX, nextZ,
                        derivativeX, derivativeZ,
                        lerp(startAccumulation, endAccumulation, t0),
                        lerp(startAccumulation, endAccumulation, t1),
                        lerp(startWidth, endWidth, t0), lerp(startWidth, endWidth, t1),
                        lerp(startDepth, endDepth, t0), lerp(startDepth, endDepth, t1),
                        lerp(startWaterLevel, endWaterLevel, t0),
                        lerp(startWaterLevel, endWaterLevel, t1),
                        (byte)direction, curvatureSign, (byte)0));
            }
        }
        return segments.toArray(new RiverSegment[0]);
    }

    private static int localDrop(int firstHeight, int secondHeight) {
        if (firstHeight == Integer.MIN_VALUE || secondHeight == Integer.MIN_VALUE) {
            return 0;
        }
        return Math.abs(firstHeight - secondHeight);
    }

    private static double meanderAmplitude(int localDrop) {
        return Math.max(0.0D, RiverConfig.MAX_MEANDER_BLOCKS - localDrop * 0.5D);
    }

    private static double smoothNoise(long seed, int cellX, int cellZ) {
        int spacing = RiverConfig.MEANDER_NOISE_SPACING_CELLS;
        int x0 = Math.floorDiv(cellX, spacing) * spacing;
        int z0 = Math.floorDiv(cellZ, spacing) * spacing;
        double x = smoothStep(Math.floorMod(cellX, spacing) / (double)spacing);
        double z = smoothStep(Math.floorMod(cellZ, spacing) / (double)spacing);
        double top = lerp(hashNoise(seed, x0, z0), hashNoise(seed, x0 + spacing, z0), x);
        double bottom = lerp(hashNoise(seed, x0, z0 + spacing),
                hashNoise(seed, x0 + spacing, z0 + spacing), x);
        return lerp(top, bottom, z);
    }

    private static double hashNoise(long seed, int x, int z) {
        return (sourceHash(seed, x, z) >>> 1) / 1073741823.5D - 1.0D;
    }

    private static double smoothStep(double value) {
        return value * value * (3.0D - 2.0D * value);
    }

    private static double widthForContributors(double contributors) {
        if (contributors <= 1.0D) {
            return 4.0D;
        }
        if (contributors <= 2.0D) {
            return lerp(4.0D, 12.0D, contributors - 1.0D);
        }
        if (contributors <= 4.0D) {
            return lerp(12.0D, 20.0D, (contributors - 2.0D) / 2.0D);
        }
        return 20.0D;
    }

    private static double depthForContributors(double contributors) {
        if (contributors <= 1.0D) {
            return 2.0D;
        }
        if (contributors <= 2.0D) {
            return lerp(2.0D, 3.0D, contributors - 1.0D);
        }
        if (contributors <= 4.0D) {
            return lerp(3.0D, 5.0D, (contributors - 2.0D) / 2.0D);
        }
        return 5.0D;
    }

    private static double cubic(double p0, double p1, double p2, double p3, double t) {
        double inverse = 1.0D - t;
        return inverse * inverse * inverse * p0 + 3.0D * inverse * inverse * t * p1
                + 3.0D * inverse * t * t * p2 + t * t * t * p3;
    }

    private static double cubicDerivative(double p0, double p1, double p2, double p3, double t) {
        double inverse = 1.0D - t;
        return 3.0D * inverse * inverse * (p1 - p0) + 6.0D * inverse * t * (p2 - p1)
                + 3.0D * t * t * (p3 - p2);
    }

    private static double cubicSecondDerivative(double p0, double p1, double p2, double p3, double t) {
        return 6.0D * (1.0D - t) * (p2 - 2.0D * p1 + p0)
                + 6.0D * t * (p3 - 2.0D * p2 + p1);
    }

    private static double lerp(double start, double end, double amount) {
        return start + (end - start) * amount;
    }

    private static int countRegion(boolean[] values, int gridMinX, int gridMinZ, int gridWidth,
            int coreMinX, int coreMinZ, int coreCells) {
        int result = 0;
        for (int z = coreMinZ; z < coreMinZ + coreCells; ++z) {
            for (int x = coreMinX; x < coreMinX + coreCells; ++x) {
                if (values[index(x, z, gridMinX, gridMinZ, gridWidth, values.length / gridWidth)]) {
                    ++result;
                }
            }
        }
        return result;
    }

    private static int countConfluences(int[] accumulation, int gridMinX, int gridMinZ, int gridWidth,
            int coreMinX, int coreMinZ, int coreCells) {
        int result = 0;
        for (int z = coreMinZ; z < coreMinZ + coreCells; ++z) {
            for (int x = coreMinX; x < coreMinX + coreCells; ++x) {
                int cellIndex = index(x, z, gridMinX, gridMinZ, gridWidth, accumulation.length / gridWidth);
                if (accumulation[cellIndex] >= RiverConfig.SOURCE_DRAINAGE_WEIGHT * 2) {
                    ++result;
                }
            }
        }
        return result;
    }

    private static int directionBetween(int dx, int dz) {
        for (int direction = 0; direction < ROUTE_X.length; ++direction) {
            if (ROUTE_X[direction] == dx && ROUTE_Z[direction] == dz) {
                return direction;
            }
        }
        return -1;
    }

    private static boolean isInsideCore(int cellX, int cellZ, int coreMinX, int coreMinZ, int coreCells) {
        return cellX >= coreMinX && cellX < coreMinX + coreCells
                && cellZ >= coreMinZ && cellZ < coreMinZ + coreCells;
    }

    private static boolean withinSourceInfluence(int cellX, int cellZ, int sourceX, int sourceZ) {
        return Math.max(Math.abs(cellX - sourceX), Math.abs(cellZ - sourceZ))
                <= RiverConfig.MAX_UPSTREAM_SOURCE_DISTANCE_CELLS;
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

    private static long cellKey(int cellX, int cellZ) {
        return ((long)cellX << 32) ^ (cellZ & 0xffffffffL);
    }

    private static long regionKey(int regionX, int regionZ) {
        return ((long)regionX << 32) ^ (regionZ & 0xffffffffL);
    }

    public interface TerrainHeightSampler {
        int sampleHeight(int blockX, int blockZ);
    }
}
