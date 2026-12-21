package fr.perret.logimod.pipe;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.ToIntFunction;

/**
 * The loaded pipes of a level and the cached routes between them. A change only drops the cache of the networks it
 * touches; they are explored again at their next transfer.
 *
 * <p>Free of Minecraft types so it can be unit tested. Positions use the layout of {@code BlockPos#asLong} and faces the
 * ordinals of {@code Direction} (down, up, north, south, west, east): the opposite of a face is {@code face ^ 1}.
 */
public final class PipeGraph {
    public static final int FACES = 6;
    public static final int PIPE_DISTANCE = 1;
    public static final int BRIDGE_DISTANCE = 2;

    private static final long Y_MASK = 0xFFFL;
    private static final long Z_MASK = 0x3FFFFFFL << 12;
    private static final long X_MASK = 0x3FFFFFFL << 38;

    private final Long2ObjectMap<Pipe> pipes = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<Network> networks = new Long2ObjectOpenHashMap<>();

    /**
     * @param connections bit set of the faces connected to another pipe
     * @param inputs bit set of the faces that take from an inventory or a tank
     * @param outputs bit set of the faces that lead to an inventory or a tank
     * @param bridge whether items only go straight through, without mixing between axes
     * @param marked whether {@link #marked} lists it
     */
    public record Pipe(int connections, int inputs, int outputs, boolean bridge, PipeSpeed speed, boolean marked) {
        public Pipe(int connections, int outputs, boolean bridge, PipeSpeed speed) {
            this(connections, 0, outputs, bridge, speed, false);
        }
    }

    /** The shortest path to a face that leads to an inventory or a tank. The distance counts every pipe of the path, both ends included. */
    public record Route(long pipe, int face, int distance, PipeSpeed speed) {
        public int interval() {
            return speed.interval(distance);
        }
    }

    private static final class Network {
        private boolean stale;
        private final List<Long> members = new ArrayList<>();
        private final List<Long> marked = new ArrayList<>();
        private final Long2ObjectMap<List<Route>> routes = new Long2ObjectOpenHashMap<>();
        private final Long2ObjectMap<List<Route>> storages = new Long2ObjectOpenHashMap<>();
    }

    private record Step(long pos, int distance, PipeSpeed speed) {}

    public static long offset(long pos, int face) {
        int sign = (face & 1) == 0 ? -1 : 1;
        return switch (face >> 1) {
            case 0 -> add(pos, Y_MASK, sign);
            case 1 -> add(pos, Z_MASK, (long) sign << 12);
            default -> add(pos, X_MASK, (long) sign << 38);
        };
    }

    private static long add(long pos, long mask, long delta) {
        return pos & ~mask | pos + delta & mask;
    }

    public void put(long pos, Pipe pipe) {
        if (!pipe.equals(pipes.put(pos, pipe))) {
            invalidate(pos);
        }
    }

    /** Does nothing if the pipe was replaced by another since: the old one may be removed after the new one is added. */
    public void remove(long pos, Pipe pipe) {
        if (pipes.get(pos) == pipe) {
            pipes.remove(pos);
            invalidate(pos);
            networks.remove(pos);
        }
    }

    /** Outputs reachable from a pipe, nearest first. */
    public List<Route> routes(long from) {
        return isPipe(from)
                ? network(from).routes.computeIfAbsent(from, key -> findRoutes(from, Pipe::outputs))
                : List.of();
    }

    /** Inputs and outputs reachable from a pipe, nearest first. */
    public List<Route> storages(long from) {
        return isPipe(from)
                ? network(from)
                        .storages
                        .computeIfAbsent(from, key -> findRoutes(from, pipe -> pipe.inputs() | pipe.outputs()))
                : List.of();
    }

    private boolean isPipe(long pos) {
        Pipe pipe = pipes.get(pos);
        return pipe != null && !pipe.bridge();
    }

    /** The marked pipes of the network of a pipe, itself included. */
    public List<Long> marked(long from) {
        return pipes.containsKey(from) ? network(from).marked : List.of();
    }

    /** Every pipe of the network of a pipe, bridges excepted. The same list until the network changes. */
    public List<Long> members(long from) {
        return pipes.containsKey(from) ? network(from).members : List.of();
    }

    private Network network(long from) {
        Network network = networks.get(from);
        return network == null || network.stale ? explore(from) : network;
    }

    /** Marks the networks of a position and of its neighbors as changed, looking through bridges. */
    private void invalidate(long pos) {
        markStale(pos);
        for (int face = 0; face < FACES; face++) {
            long next = offset(pos, face);
            for (Pipe pipe = pipes.get(next); pipe != null && pipe.bridge(); pipe = pipes.get(next)) {
                next = offset(next, face);
            }
            markStale(next);
        }
    }

    private void markStale(long pos) {
        Network network = networks.get(pos);
        if (network != null) {
            network.stale = true;
        }
    }

    private Network explore(long from) {
        Network network = new Network();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        LongSet seen = new LongOpenHashSet();
        queue.enqueue(from);
        seen.add(from);
        while (!queue.isEmpty()) {
            long pos = queue.dequeueLong();
            networks.put(pos, network);
            network.members.add(pos);
            if (pipes.get(pos).marked()) {
                network.marked.add(pos);
            }
            for (int face = 0; face < FACES; face++) {
                Step next = step(new Step(pos, 0, PipeSpeed.DEFAULT), face);
                if (next != null && seen.add(next.pos())) {
                    queue.enqueue(next.pos());
                }
            }
        }
        return network;
    }

    /** Dijkstra rather than a plain breadth-first search, because bridges are longer than pipes. */
    private List<Route> findRoutes(long from, ToIntFunction<Pipe> targets) {
        List<Route> routes = new ArrayList<>();
        PriorityQueue<Step> queue = new PriorityQueue<>(Comparator.comparingInt(Step::distance));
        LongSet done = new LongOpenHashSet();
        queue.add(new Step(from, PIPE_DISTANCE, pipes.get(from).speed()));
        while (!queue.isEmpty()) {
            Step step = queue.remove();
            if (!done.add(step.pos())) {
                continue;
            }
            int faces = targets.applyAsInt(pipes.get(step.pos()));
            for (int face = 0; face < FACES; face++) {
                if (has(faces, face)) {
                    routes.add(new Route(step.pos(), face, step.distance(), step.speed()));
                }
                Step next = step(step, face);
                if (next != null && !done.contains(next.pos())) {
                    queue.add(next);
                }
            }
        }
        return List.copyOf(routes);
    }

    /** The next pipe through a face, crossing any bridge on the way, or null. */
    private Step step(Step from, int face) {
        if (!has(pipes.get(from.pos()).connections(), face)) {
            return null;
        }
        long pos = from.pos();
        int distance = from.distance();
        PipeSpeed speed = from.speed();
        while (true) {
            pos = offset(pos, face);
            Pipe pipe = pipes.get(pos);
            if (pipe == null || !has(pipe.connections(), face ^ 1)) {
                return null;
            }
            speed = speed.slowest(pipe.speed());
            if (!pipe.bridge()) {
                return new Step(pos, distance + PIPE_DISTANCE, speed);
            }
            distance += BRIDGE_DISTANCE;
        }
    }

    private static boolean has(int faces, int face) {
        return (faces & 1 << face) != 0;
    }
}
