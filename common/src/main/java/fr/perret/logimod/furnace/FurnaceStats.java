package fr.perret.logimod.furnace;

/**
 * Speed and consumption of a furnace, or the effect of a module on them. Kept free of Minecraft types so it can be unit
 * tested.
 *
 * @param speed cooking speed, 1 for a vanilla furnace
 * @param fuelMultiplier items cooked per fuel, 1 for a vanilla furnace
 * @param duplication chance to double the result of an ore, 0 to 1
 * @param lavaCapacity size in mB of the tank the furnace burns lava from, 0 for none
 */
public record FurnaceStats(float speed, float fuelMultiplier, float duplication, int lavaCapacity) {
    public static final FurnaceStats VANILLA = new FurnaceStats(1.0F, 1.0F, 0.0F);

    public FurnaceStats(float speed, float fuelMultiplier, float duplication) {
        this(speed, fuelMultiplier, duplication, 0);
    }

    /** Multipliers multiply, chances and tanks add up: a result is at most doubled. */
    public FurnaceStats with(FurnaceStats module) {
        return new FurnaceStats(
                speed * module.speed,
                fuelMultiplier * module.fuelMultiplier,
                Math.min(1.0F, duplication + module.duplication),
                lavaCapacity + module.lavaCapacity);
    }

    /** Burn time used per tick. A faster furnace burns as much more, so a fuel always cooks the same item count. */
    public float burnPerTick() {
        return speed / fuelMultiplier;
    }
}
