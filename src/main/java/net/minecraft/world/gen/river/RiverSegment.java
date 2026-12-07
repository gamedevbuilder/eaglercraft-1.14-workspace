package net.minecraft.world.gen.river;

public final class RiverSegment {
    private final int startX;
    private final int startZ;
    private final int endX;
    private final int endZ;
    private final int accumulation;
    private final byte flowDirection;

    public RiverSegment(int startX, int startZ, int endX, int endZ, int accumulation, byte flowDirection) {
        this.startX = startX;
        this.startZ = startZ;
        this.endX = endX;
        this.endZ = endZ;
        this.accumulation = accumulation;
        this.flowDirection = flowDirection;
    }

    public int getStartX() {
        return this.startX;
    }

    public int getStartZ() {
        return this.startZ;
    }

    public int getEndX() {
        return this.endX;
    }

    public int getEndZ() {
        return this.endZ;
    }

    public int getAccumulation() {
        return this.accumulation;
    }

    public byte getFlowDirection() {
        return this.flowDirection;
    }
}
