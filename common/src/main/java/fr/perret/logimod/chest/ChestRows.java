package fr.perret.logimod.chest;

/** The rows of a chest inventory that its screen shows. Kept free of Minecraft types so it can be unit tested. */
public final class ChestRows {
    public static final int COLUMNS = 9;
    public static final int MAX_VISIBLE = 6;

    private ChestRows() {}

    /** The whole inventory up to 6 rows, then 6 rows with a scroll bar. */
    public static int visible(int size) {
        return Math.clamp(Math.ceilDiv(size, COLUMNS), 1, MAX_VISIBLE);
    }

    /** Highest first visible row; 0 if everything is visible. */
    public static int maxScroll(int size) {
        return Math.max(0, Math.ceilDiv(size, COLUMNS) - MAX_VISIBLE);
    }

    /** Inventory slot shown at {@code visibleSlot} when {@code scroll} is the first visible row, or -1 if none. */
    public static int inventorySlot(int scroll, int visibleSlot, int size) {
        int slot = scroll * COLUMNS + visibleSlot;
        return slot < size ? slot : -1;
    }
}
