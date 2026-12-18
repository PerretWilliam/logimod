package fr.perret.logimod.chest;

/** Splits a chest inventory into pages of up to 6 rows. Kept free of Minecraft types so it can be unit tested. */
public final class ChestPages {
    public static final int COLUMNS = 9;
    /** Two vanilla grids side by side: a double chest has no more pages than a single one. */
    public static final int WIDE_COLUMNS = 2 * COLUMNS;

    public static final int MAX_ROWS = 6;

    private ChestPages() {}

    /** Only double chests that do not fit in the vanilla grid are wide. */
    public static int columns(int size, boolean isDouble) {
        return isDouble && size > pageSize(COLUMNS) ? WIDE_COLUMNS : COLUMNS;
    }

    public static int pageSize(int columns) {
        return columns * MAX_ROWS;
    }

    /** Rows shown by the menu: the whole inventory up to 6 rows, then 6 rows per page. */
    public static int rows(int size, int columns) {
        return Math.clamp(Math.ceilDiv(size, columns), 1, MAX_ROWS);
    }

    public static int pageCount(int size, int columns) {
        return Math.max(1, Math.ceilDiv(size, pageSize(columns)));
    }

    /** Inventory slot shown at {@code visibleSlot} of {@code page}, or -1 past the end of the inventory. */
    public static int inventorySlot(int page, int visibleSlot, int size, int columns) {
        int slot = page * pageSize(columns) + visibleSlot;
        return slot < size ? slot : -1;
    }

    public static int clampPage(int page, int size, int columns) {
        return Math.clamp(page, 0, pageCount(size, columns) - 1);
    }
}
