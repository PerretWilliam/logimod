package fr.perret.logimod.furnace;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FurnaceStatsTest {
    @Test
    void modulesMultiplySpeedAndFuel() {
        var stats = new FurnaceStats(2.0F, 3.0F, 0.0F)
                .with(new FurnaceStats(1.5F, 0.5F, 0.0F))
                .with(new FurnaceStats(1.5F, 0.5F, 0.0F));

        assertEquals(new FurnaceStats(4.5F, 0.75F, 0.0F), stats);
    }

    @Test
    void duplicationNeverExceedsCertainty() {
        var module = new FurnaceStats(1.0F, 1.0F, 0.75F);

        assertEquals(1.0F, FurnaceStats.VANILLA.with(module).with(module).duplication());
    }

    @Test
    void speedAloneDoesNotChangeTheItemsPerFuel() {
        // Burn time used for one item: ticks to cook it (200 / speed) times the burn per tick.
        var fast = new FurnaceStats(4.0F, 1.0F, 0.0F);

        assertEquals(200.0F, 200.0F / fast.speed() * fast.burnPerTick());
    }
}
