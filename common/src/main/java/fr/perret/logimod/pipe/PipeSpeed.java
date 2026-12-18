package fr.perret.logimod.pipe;

/**
 * Transfer speed of a pipe material.
 *
 * @param intervalTicks ticks between two transfers, before counting the distance
 * @param ticksPerBlock ticks added per block of distance; above 0, so that a long pipe is never as fast as a short one
 * @param itemsPerOp items moved by one transfer
 */
public record PipeSpeed(int intervalTicks, float ticksPerBlock, int itemsPerOp) {
    /** Speed of a pipe without a material, or whose material has no pipe section. */
    public static final PipeSpeed DEFAULT = new PipeSpeed(20, 1.0F, 1);

    /** A path is as slow as its slowest pipe, value by value: materials need no explicit ranking. */
    public PipeSpeed slowest(PipeSpeed other) {
        return new PipeSpeed(
                Math.max(intervalTicks, other.intervalTicks),
                Math.max(ticksPerBlock, other.ticksPerBlock),
                Math.min(itemsPerOp, other.itemsPerOp));
    }

    public int interval(int distance) {
        return (int) Math.ceil(intervalTicks + distance * (double) ticksPerBlock);
    }
}
