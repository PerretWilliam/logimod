package fr.perret.logimod.pipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import fr.perret.logimod.pipe.PipeGraph.Pipe;
import fr.perret.logimod.pipe.PipeGraph.Route;
import java.util.List;
import org.junit.jupiter.api.Test;

class PipeGraphTest {
    private static final int UP = 1;
    private static final int NORTH = 2;
    private static final int SOUTH = 3;
    private static final int WEST = 4;
    private static final int EAST = 5;
    private static final int ALL = 0b111111;
    private static final int OUT = 1 << UP;
    private static final PipeSpeed FAST = new PipeSpeed(4, 0.1F, 64);
    private static final PipeSpeed SLOW = new PipeSpeed(20, 0.5F, 4);

    private final PipeGraph graph = new PipeGraph();

    /** Same layout as BlockPos.asLong. */
    private static long at(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    private void pipe(int x, int z, int outputs) {
        graph.put(at(x, 0, z), new Pipe(ALL, outputs, false, FAST));
    }

    private void bridge(int x, int z) {
        graph.put(at(x, 0, z), new Pipe(ALL, 0, true, FAST));
    }

    private List<Integer> distances(int x, int z) {
        return graph.routes(at(x, 0, z)).stream().map(Route::distance).toList();
    }

    @Test
    void offsetsMatchCoordinates() {
        assertEquals(at(0, -65, 0), PipeGraph.offset(at(0, -64, 0), 0));
        assertEquals(at(-1, 0, -1), PipeGraph.offset(at(-1, -1, -1), UP));
        assertEquals(at(3, 5, -1), PipeGraph.offset(at(3, 5, 0), NORTH));
        assertEquals(at(3, 5, 0), PipeGraph.offset(at(3, 5, -1), SOUTH));
        assertEquals(at(-1, 5, 2), PipeGraph.offset(at(0, 5, 2), WEST));
        assertEquals(at(0, 5, 2), PipeGraph.offset(at(-1, 5, 2), EAST));
    }

    @Test
    void nearestOutputComesFirst() {
        pipe(-3, 0, OUT);
        for (int x = -2; x <= 1; x++) {
            pipe(x, 0, 0);
        }
        pipe(2, 0, OUT);

        assertEquals(List.of(3, 4), distances(0, 0));
    }

    @Test
    void breakingAPipeSplitsTheNetworkAndPlacingItMergesItAgain() {
        for (int x = 0; x < 5; x++) {
            pipe(x, 0, x == 4 ? OUT : 0);
        }
        Pipe middle = new Pipe(ALL, 0, false, FAST);
        graph.put(at(2, 0, 0), middle);
        assertEquals(List.of(5), distances(0, 0));

        graph.remove(at(2, 0, 0), middle);
        assertEquals(List.of(), distances(0, 0));
        assertEquals(List.of(2), distances(3, 0));

        pipe(2, 0, 0);
        assertEquals(List.of(5), distances(0, 0));
    }

    @Test
    void bridgeKeepsCrossingNetworksApartAndCountsAsTwoBlocks() {
        bridge(0, 0);
        pipe(-1, 0, 0);
        pipe(1, 0, OUT);
        pipe(0, -1, 0);
        pipe(0, 1, OUT);

        assertEquals(List.of(new Route(at(1, 0, 0), UP, 4, FAST)), graph.routes(at(-1, 0, 0)));
        assertEquals(List.of(new Route(at(0, 0, 1), UP, 4, FAST)), graph.routes(at(0, 0, -1)));
    }

    @Test
    void changesBehindBridgesAreSeen() {
        pipe(0, 0, 0);
        Pipe first = new Pipe(ALL, 0, true, FAST);
        graph.put(at(1, 0, 0), first);
        bridge(2, 0);
        assertEquals(List.of(), distances(0, 0));

        pipe(3, 0, OUT);
        assertEquals(List.of(6), distances(0, 0));

        graph.remove(at(1, 0, 0), first);
        assertEquals(List.of(), distances(0, 0));
    }

    @Test
    void longerPathOfPipesBeatsShorterPathOfBridges() {
        // Straight: 2 pipes and 3 bridges (8). Around: 7 pipes (7).
        pipe(0, 0, 0);
        bridge(1, 0);
        bridge(2, 0);
        bridge(3, 0);
        pipe(4, 0, OUT);
        for (int x = 0; x <= 4; x++) {
            pipe(x, 1, 0);
        }

        assertEquals(List.of(7), distances(0, 0));
    }

    @Test
    void disabledFaceBlocksThePath() {
        graph.put(at(0, 0, 0), new Pipe(ALL & ~(1 << EAST), 0, false, FAST));
        pipe(1, 0, OUT);

        assertEquals(List.of(), distances(0, 0));
    }

    @Test
    void pathIsAsSlowAsItsSlowestPipe() {
        pipe(0, 0, 0);
        graph.put(at(1, 0, 0), new Pipe(ALL, 0, false, SLOW));
        pipe(2, 0, OUT);

        Route route = graph.routes(at(0, 0, 0)).getFirst();

        assertEquals(SLOW, route.speed());
        assertEquals(22, route.interval()); // 20 + 3 * 0.5, rounded up
    }

    @Test
    void routesAreCachedUntilTheirOwnNetworkChanges() {
        pipe(0, 0, 0);
        pipe(1, 0, OUT);
        pipe(10, 0, 0);
        List<Route> routes = graph.routes(at(0, 0, 0));

        pipe(11, 0, OUT);
        pipe(1, 0, OUT); // unchanged
        assertSame(routes, graph.routes(at(0, 0, 0)));

        pipe(2, 0, 0);
        assertNotSame(routes, graph.routes(at(0, 0, 0)));
    }

    @Test
    void removingAReplacedPipeKeepsTheNewOne() {
        Pipe old = new Pipe(ALL, OUT, false, SLOW);
        graph.put(at(0, 0, 0), old);
        pipe(0, 0, OUT);

        graph.remove(at(0, 0, 0), old);

        assertEquals(List.of(1), distances(0, 0));
    }

    @Test
    void largeNetworkIsExplored() {
        int size = 200;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                pipe(x, z, x == size - 1 && z == size - 1 ? OUT : 0);
            }
        }

        assertEquals(List.of(2 * size - 1), distances(0, 0));
    }

    @Test
    void markedPipesAreListedPerNetwork() {
        graph.put(at(0, 0, 0), new Pipe(ALL, 0, 0, false, FAST, true));
        pipe(1, 0, 0);
        graph.put(at(2, 0, 0), new Pipe(ALL, 0, 0, false, FAST, true));
        graph.put(at(9, 0, 0), new Pipe(ALL, 0, 0, false, FAST, true));
        assertEquals(2, graph.marked(at(1, 0, 0)).size());

        pipe(2, 0, 0);
        assertEquals(List.of(at(0, 0, 0)), graph.marked(at(1, 0, 0)));
    }

    @Test
    void storagesAlsoListInputs() {
        PipeGraph graph = new PipeGraph();
        graph.put(at(0, 0, 0), new Pipe(ALL, 0, false, FAST));
        graph.put(at(1, 0, 0), new Pipe(ALL, 1, 2, false, FAST, false));

        assertEquals(1, graph.routes(at(0, 0, 0)).size());
        assertEquals(2, graph.storages(at(0, 0, 0)).size());

        graph.put(at(1, 0, 0), new Pipe(ALL, 0, 2, false, FAST, false));
        assertEquals(1, graph.storages(at(0, 0, 0)).size());
    }
}
