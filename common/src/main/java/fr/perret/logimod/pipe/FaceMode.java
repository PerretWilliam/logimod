package fr.perret.logimod.pipe;

/** What the player chose for a face of a pipe. Kept when the neighbor is removed, so a replaced chest keeps its role. */
public enum FaceMode {
    /** Items leave the network into the inventory. */
    OUTPUT,
    /** Items enter the network from the inventory. */
    INPUT,
    /** No connection, neither to an inventory nor to a pipe. */
    DISABLED;

    private static final FaceMode[] VALUES = values();

    public FaceMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    static FaceMode byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : OUTPUT;
    }
}
