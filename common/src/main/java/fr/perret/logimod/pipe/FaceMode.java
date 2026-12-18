package fr.perret.logimod.pipe;

/** What the player chose for a face of a pipe. Kept when the neighbor is removed, so a replaced chest keeps its role. */
public enum FaceMode {
    /** From the network into the inventory or the tank. */
    OUTPUT,
    /** From the inventory or the tank into the network. */
    INPUT,
    /** No connection, not even to a pipe. */
    DISABLED,
    /** Open to the world: pours blocks of fluid. Same as {@link #OUTPUT} in front of a tank. */
    SPILL;

    private static final FaceMode[] VALUES = values();

    /** Next mode in front of an inventory or a tank. */
    public FaceMode next() {
        return switch (this) {
            case OUTPUT, SPILL -> INPUT;
            case INPUT -> DISABLED;
            case DISABLED -> OUTPUT;
        };
    }

    static FaceMode byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : OUTPUT;
    }
}
