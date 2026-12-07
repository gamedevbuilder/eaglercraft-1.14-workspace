package net.minecraft.world.gen.river;

public final class RiverSegment {
    private final double startX;
    private final double startZ;
    private final double endX;
    private final double endZ;
    private final double tangentX;
    private final double tangentZ;
    private final double startAccumulation;
    private final double endAccumulation;
    private final double startWidth;
    private final double endWidth;
    private final double startDepth;
    private final double endDepth;
    private final double startWaterLevel;
    private final double endWaterLevel;
    private final byte flowDirection;
    private final byte curvatureSign;
    private final byte styleId;

    public RiverSegment(double startX, double startZ, double endX, double endZ,
            double tangentX, double tangentZ, double startAccumulation, double endAccumulation,
            double startWidth, double endWidth, double startDepth, double endDepth,
            double startWaterLevel, double endWaterLevel, byte flowDirection, byte curvatureSign, byte styleId) {
        this.startX = startX;
        this.startZ = startZ;
        this.endX = endX;
        this.endZ = endZ;
        this.tangentX = tangentX;
        this.tangentZ = tangentZ;
        this.startAccumulation = startAccumulation;
        this.endAccumulation = endAccumulation;
        this.startWidth = startWidth;
        this.endWidth = endWidth;
        this.startDepth = startDepth;
        this.endDepth = endDepth;
        this.startWaterLevel = startWaterLevel;
        this.endWaterLevel = endWaterLevel;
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
        return this.getAccumulationAt(0.5D);
    }

    public double getAccumulationAt(double t) {
        return lerp(this.startAccumulation, this.endAccumulation, t);
    }

    public double getWidth() {
        return this.getWidthAt(0.5D);
    }

    public double getWidthAt(double t) {
        return lerp(this.startWidth, this.endWidth, t);
    }

    public double getDepth() {
        return this.getDepthAt(0.5D);
    }

    public double getDepthAt(double t) {
        return lerp(this.startDepth, this.endDepth, t);
    }

    public double getWaterLevelAt(double t) {
        return lerp(this.startWaterLevel, this.endWaterLevel, t);
    }

    public double getStartWaterLevel() {
        return this.startWaterLevel;
    }

    public double getEndWaterLevel() {
        return this.endWaterLevel;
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

    private static double lerp(double start, double end, double amount) {
        return start + (end - start) * amount;
    }
}
