package com.compoblocks.core.grid;

import static com.compoblocks.core.grid.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SimulationTest {
    private static Cell at(int x, int z) {
        return new Cell(x, 64, z);
    }

    private static Terrain dry(Cell... solids) {
        return new Terrain(Set.of(solids), Set.of());
    }

    private static Set<Cell> floor() {
        var floor = new HashSet<Cell>();
        for (int x = -4; x <= 5; x++) {
            for (int z = -2; z <= 2; z++) floor.add(at(x, z).below());
        }
        return floor;
    }

    private static void advance(Simulation scene, int ticks) {
        for (int i = 0; i < ticks; i++) scene.tick();
    }

    @Test
    void commitsOnlyOnBoundariesAndStopsWithoutAnExtraTick() {
        var solids = floor();
        solids.add(at(3, 0));
        var scene = new Simulation(new Terrain(solids, Set.of()), Map.of(1, Assembly.of(at(0, 0))), 2, 6);
        scene.start(Map.of(1, EAST));
        scene.tick();
        assertEquals(0.5, scene.progress());
        assertEquals(Assembly.of(at(0, 0)), scene.bodies().get(1));
        assertEquals(at(1, 0), scene.destinations().get(at(0, 0)));
        assertThrows(IllegalStateException.class, () -> scene.start(Map.of(1, WEST)));
        assertThrows(IllegalStateException.class, () -> scene.replaceTerrain(dry()));
        scene.tick();
        assertEquals(0.0, scene.progress());
        assertEquals(at(2, 0), scene.destinations().get(at(1, 0)));
        advance(scene, 2);
        assertFalse(scene.isMoving());
        assertEquals(Assembly.of(at(2, 0)), scene.bodies().get(1));
        scene.start(Map.of(1, EAST));
        assertFalse(scene.isMoving());
    }

    @Test
    void lShapeStopsBothFollowersWhenOneArmHitsWall() {
        var solids = floor();
        solids.add(at(3, 1));
        var scene = new Simulation(new Terrain(solids, Set.of()), Map.of(
                1, Assembly.of(at(0, 0), at(0, 1), at(1, 1)),
                2, Assembly.of(at(-1, 0)), 3, Assembly.of(at(-1, 1))), 2, 6);
        scene.start(Map.of(1, EAST, 2, EAST, 3, EAST));
        advance(scene, 2);
        assertFalse(scene.isMoving());
        assertEquals(Map.of(1, Assembly.of(at(1, 0), at(1, 1), at(2, 1)),
                2, Assembly.of(at(0, 0)), 3, Assembly.of(at(0, 1))), scene.bodies());
        assertTrue(scene.phantoms().isEmpty());
    }

    @Test
    void blockedArmDoesNotGenerateFalseConflictElsewhere() {
        var solids = floor();
        solids.add(at(1, 1));
        var scene = new Simulation(new Terrain(solids, Set.of()), Map.of(
                1, Assembly.of(at(0, 0), at(0, 1)), 2, Assembly.of(at(2, 0))), 2, 6);
        scene.start(Map.of(1, EAST, 2, WEST));
        assertEquals(Map.of(at(2, 0), at(1, 0)), scene.destinations());
        assertTrue(scene.phantoms().isEmpty());
    }

    @Test
    void conflictStopsEntireBodyAndPhantomDoesNotOccupyCell() {
        var scene = new Simulation(new Terrain(floor(), Set.of()), Map.of(
                1, Assembly.of(at(0, 0), at(0, 1)), 2, Assembly.of(at(2, 0))), 2, 6);
        scene.start(Map.of(1, EAST, 2, WEST));
        assertEquals(Map.of(at(1, 0), 10), scene.phantoms());
        assertFalse(scene.isMoving());
        scene.start(Map.of(1, EAST));
        advance(scene, 2);
        assertEquals(Assembly.of(at(1, 0), at(1, 1)), scene.bodies().get(1));
        assertFalse(scene.isMoving());
        advance(scene, 7);
        assertEquals(Map.of(at(1, 0), 1), scene.phantoms());
        scene.tick();
        assertTrue(scene.phantoms().isEmpty());
    }

    @Test
    void fallsAsOneBodyUntilFirstDrySupportThenCanSlideAgain() {
        var scene = new Simulation(dry(at(0, 0).below(), new Cell(2, 61, 0), new Cell(3, 61, 0),
                new Cell(4, 62, 0)), Map.of(1, Assembly.of(at(0, 0), at(1, 0))), 3, 6);
        scene.start(Map.of(1, EAST));
        advance(scene, 3);
        assertEquals(Map.of(at(1, 0), at(1, 0).below(), at(2, 0), at(2, 0).below()), scene.destinations());
        advance(scene, 6);
        assertFalse(scene.isMoving());
        assertEquals(Assembly.of(new Cell(1, 62, 0), new Cell(2, 62, 0)), scene.bodies().get(1));
        scene.start(Map.of(1, EAST));
        advance(scene, 3);
        assertFalse(scene.isMoving());
        assertEquals(Assembly.of(new Cell(2, 62, 0), new Cell(3, 62, 0)), scene.bodies().get(1));
    }

    @Test
    void waterDisablesInputButDoesNotStopDescent() {
        var first = new Cell(1, 63, 0);
        var bottom = first.below();
        var scene = new Simulation(new Terrain(Set.of(at(0, 0).below(), bottom.below()), Set.of(first, bottom)),
                Map.of(1, Assembly.of(at(0, 0))), 2, 6);
        scene.start(Map.of(1, EAST));
        advance(scene, 4);
        assertTrue(scene.isMoving());
        assertEquals(Set.of(1), scene.submerged());
        advance(scene, 2);
        assertFalse(scene.isMoving());
        scene.start(Map.of(1, WEST));
        assertFalse(scene.isMoving());
        assertEquals(Assembly.of(bottom), scene.bodies().get(1));
    }

    @Test
    void removedSupportStartsGravityAndLandingAtLimitWins() {
        var scene = new Simulation(dry(at(0, 0).below(), at(2, 0).below()),
                Map.of(1, Assembly.of(at(0, 0)), 2, Assembly.of(at(2, 0))), 2, 6);
        scene.replaceTerrain(dry(new Cell(0, 57, 0)));
        assertTrue(scene.isMoving());
        advance(scene, 11);
        assertEquals(2, scene.bodies().size());
        scene.tick();
        assertEquals(Map.of(1, Assembly.of(new Cell(0, 58, 0))), scene.bodies());
        assertFalse(scene.isMoving());
    }

    @Test
    void noGhostStateAfterLosingAWetAssembly() {
        var scene = new Simulation(new Terrain(Set.of(), Set.of(at(0, 0), at(1, 0))),
                Map.of(1, Assembly.of(at(0, 0), at(1, 0))), 1, 3);
        advance(scene, 3);
        assertFalse(scene.isMoving());
        assertTrue(scene.bodies().isEmpty());
        assertTrue(scene.submerged().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> scene.start(Map.of(1, NORTH)));
    }

    @Test
    void invalidInputCannotCorruptSnapshot() {
        var a = at(0, 0);
        assertThrows(IllegalArgumentException.class, () -> Assembly.of(a, a));
        assertThrows(IllegalArgumentException.class, () -> Assembly.of(a, a.below()));
        assertThrows(IllegalArgumentException.class, () -> Assembly.of());
        assertThrows(IllegalArgumentException.class, () -> new Terrain(Set.of(a), Set.of(a)));
        var input = new ArrayList<>(Set.of(a));
        var body = new Assembly(input);
        input.clear();
        assertThrows(IllegalArgumentException.class, () -> new Simulation(dry(), Map.of(1, body, 2, body), 1, 6));
        assertThrows(IllegalArgumentException.class, () -> new Simulation(dry(), Map.of(), 0, 6));
        assertThrows(IllegalArgumentException.class, () -> new Simulation(dry(), Map.of(), 1, 0));
        var scene = new Simulation(dry(a.below()), Map.of(1, body), 1, 6);
        assertThrows(IllegalArgumentException.class, () -> scene.replaceTerrain(dry(a)));
        assertThrows(UnsupportedOperationException.class, () -> scene.bodies().clear());
        assertEquals(Assembly.of(a), scene.bodies().get(1));
    }

    @Test
    void reversingAnchorAndRegistrationDoesNotChangeCollisionOutcome() {
        var terrain = new Terrain(floor(), Set.of());
        var bodies = new java.util.LinkedHashMap<Integer, Assembly>();
        bodies.put(1, Assembly.of(at(-2, 0), at(-2, 1)));
        bodies.put(17, Assembly.of(at(2, 0)));
        var left = new Simulation(terrain, bodies);
        bodies.put(1, Assembly.of(at(-2, 1), at(-2, 0)));
        var right = new Simulation(terrain, bodies.reversed());
        left.start(Map.of(1, EAST, 17, WEST));
        right.start(Map.of(17, WEST, 1, EAST));
        for (int i = 0; i < 4; i++) {
            assertEquals(left.destinations(), right.destinations());
            assertEquals(left.phantoms(), right.phantoms());
            left.tick();
            right.tick();
        }
        assertEquals(Map.of(at(0, 0), 8), left.phantoms());
        for (int id : bodies.keySet()) {
            assertEquals(Set.copyOf(left.bodies().get(id).cells()), Set.copyOf(right.bodies().get(id).cells()));
        }
    }

    @Test
    void aLowerPropCanLeaveAndReleaseAnUpperOne() {
        var terrain = dry(at(0, 0).below(), at(1, 0).below(), at(2, 0));
        var scene = new Simulation(terrain, Map.of(
                1, Assembly.of(at(0, 0)), 2, Assembly.of(new Cell(0, 65, 0))), 1, 6);
        scene.start(Map.of(1, EAST));
        scene.tick();
        assertEquals(Map.of(new Cell(0, 65, 0), at(0, 0)), scene.destinations());
        scene.tick();
        assertEquals(Map.of(1, Assembly.of(at(1, 0)), 2, Assembly.of(at(0, 0))), scene.bodies());
        assertFalse(scene.isMoving());
    }

    @Test
    void everyBridgeLayoutMatchesExpectedStoppingDistance() {
        BridgeChecks.main(new String[0]);
    }
}
