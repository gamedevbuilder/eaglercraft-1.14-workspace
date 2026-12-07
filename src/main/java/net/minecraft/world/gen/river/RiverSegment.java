package net.minecraft.world.gen.river;

public final class RiverSegment {
    private final double startX;
    private final double startZ;
    private final double endX;
    private final double endZ;
    private final double tangentX;
    private final double tangentZ;
    private final double accumulation;
    private final double width;
    private final double depth;
    private final byte flowDirection;
    private final byte curvatureSign;
    private final byte styleId;

    public RiverSegment(double startX, double startZ, double endX, double endZ,
            double tangentX, double tangentZ, double accumulation, double width, double depth,
            byte flowDirection, byte curvatureSign, byte styleId) {
        this.startX = startX;
        this.startZ = startZ;
        this.endX = endX;
        this.endZ = endZ;
        this.tangentX = tangentX;
        this.tangentZ = tangentZ;
        this.accumulation = accumulation;
        this.width = width;
        this.depth = depth;
        this.flowDirection = flowDirection;
        this.curvatureSign = curvatureSign;
        this.styleId = styleId;
    }

    public double getStartX() {
        return this.startX;
    }

    public double getStartZ() {
        return this.startZ;
    }

    public double getEndX() {
        return this.endX;
    }

    public double getEndZ() {
        return this.endZ;
    }

    public double getTangentX() {
        return this.tangentX;
    }

    public double getTangentZ() {
        return this.tangentZ;
    }

    public double getAccumulation() {
        return this.accumulation;
    }

    public double getWidth() {
        return this.width;
    }

    public double getDepth() {
        return this.depth;
    }

    public byte getFlowDirection() {
        return this.flowDirection;
    }

    public byte getCurvatureSign() {
        return this.curvatureSign;
    }

    public byte getStyleId() {
        return this.styleId;
    }
}
