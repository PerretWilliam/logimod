package fr.perret.logimod.chest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChestPagesTest {
    @Test
    void smallChestsShowOneRowPerNineSlots() {
        assertEquals(3, ChestPages.rows(27));
        assertEquals(6, ChestPages.rows(54));
        assertEquals(1, ChestPages.pageCount(54));
    }

    @Test
    void largeChestsShowSixRowsPerPage() {
        assertEquals(6, ChestPages.rows(81));
        assertEquals(2, ChestPages.pageCount(55));
        assertEquals(3, ChestPages.pageCount(162));
    }

    @Test
    void visibleSlotsMapToTheCurrentPage() {
        assertEquals(0, ChestPages.inventorySlot(0, 0, 81));
        assertEquals(54, ChestPages.inventorySlot(1, 0, 81));
        assertEquals(80, ChestPages.inventorySlot(1, 26, 81));
        assertEquals(-1, ChestPages.inventorySlot(1, 27, 81));
    }

    @Test
    void pageIsClampedToTheInventory() {
        assertEquals(0, ChestPages.clampPage(-1, 81));
        assertEquals(1, ChestPages.clampPage(5, 81));
        assertEquals(0, ChestPages.clampPage(1, 54));
    }
}
