package fr.perret.logimod.chest;

/** Splits a chest inventory into pages of 54 slots. Kept free of Minecraft types so it can be unit tested. */
public final class ChestPages {
    public static final int COLUMNS = 9;
    public static final int MAX_ROWS = 6;
    public static final int PAGE_SIZE = COLUMNS * MAX_ROWS;

    private ChestPages() {}

    /** Rows shown by the menu: the whole inventory up to 6 rows, then 6 rows per page. */
    public static int rows(int size) {
        return Math.clamp(Math.ceilDiv(size, COLUMNS), 1, MAX_ROWS);
    }

    public static int pageCount(int size) {
        return Math.max(1, Math.ceilDiv(size, PAGE_SIZE));
    }

    /** Inventory slot shown at {@code visibleSlot} of {@code page}, or -1 past the end of the inventory. */
    public static int inventorySlot(int page, int visibleSlot, int size) {
        int slot = page * PAGE_SIZE + visibleSlot;
        return slot < size ? slot : -1;
    }

    public static int clampPage(int page, int size) {
        return Math.clamp(page, 0, pageCount(size) - 1);
    }
}
