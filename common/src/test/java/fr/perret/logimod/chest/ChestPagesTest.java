package fr.perret.logimod.chest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChestPagesTest {
    @Test
    void smallChestsShowOneRowPerNineSlots() {
        assertEquals(3, ChestPages.rows(27, 9));
        assertEquals(6, ChestPages.rows(54, 9));
        assertEquals(1, ChestPages.pageCount(54, 9));
    }

    @Test
    void largeChestsShowSixRowsPerPage() {
        assertEquals(6, ChestPages.rows(81, 9));
        assertEquals(2, ChestPages.pageCount(55, 9));
        assertEquals(3, ChestPages.pageCount(162, 9));
    }

    @Test
    void visibleSlotsMapToTheCurrentPage() {
        assertEquals(0, ChestPages.inventorySlot(0, 0, 81, 9));
        assertEquals(54, ChestPages.inventorySlot(1, 0, 81, 9));
        assertEquals(80, ChestPages.inventorySlot(1, 26, 81, 9));
        assertEquals(-1, ChestPages.inventorySlot(1, 27, 81, 9));
    }

    @Test
    void pageIsClampedToTheInventory() {
        assertEquals(0, ChestPages.clampPage(-1, 81, 9));
        assertEquals(1, ChestPages.clampPage(5, 81, 9));
        assertEquals(0, ChestPages.clampPage(1, 54, 9));
    }

    @Test
    void doubleChestsUseAWideGrid() {
        assertEquals(9, ChestPages.columns(54, true));
        assertEquals(9, ChestPages.columns(162, false));
        assertEquals(18, ChestPages.columns(90, true));
        assertEquals(5, ChestPages.rows(90, 18));
        assertEquals(1, ChestPages.pageCount(108, 18));
        assertEquals(3, ChestPages.pageCount(324, 18));
        assertEquals(108, ChestPages.inventorySlot(1, 0, 324, 18));
    }
}
