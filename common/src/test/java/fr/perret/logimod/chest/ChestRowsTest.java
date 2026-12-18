package fr.perret.logimod.chest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChestRowsTest {
    @Test
    void smallChestsShowEveryRow() {
        assertEquals(3, ChestRows.visible(27));
        assertEquals(6, ChestRows.visible(54));
        assertEquals(0, ChestRows.maxScroll(27));
        assertEquals(0, ChestRows.maxScroll(54));
    }

    @Test
    void largeChestsScroll() {
        assertEquals(6, ChestRows.visible(81));
        assertEquals(3, ChestRows.maxScroll(81));
        assertEquals(30, ChestRows.maxScroll(324));
    }

    @Test
    void visibleSlotsFollowTheScroll() {
        assertEquals(0, ChestRows.inventorySlot(0, 0, 81));
        assertEquals(27, ChestRows.inventorySlot(3, 0, 81));
        assertEquals(80, ChestRows.inventorySlot(3, 53, 81));
        assertEquals(-1, ChestRows.inventorySlot(0, 27, 27));
    }
}
