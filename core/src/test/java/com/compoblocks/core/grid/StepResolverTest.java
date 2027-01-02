package com.compoblocks.core.grid;

import static com.compoblocks.core.grid.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StepResolverTest {
    private final Cell a = new Cell(-1, 64, 0);
    private final Cell b = new Cell(0, 64, 0);
    private final Cell c = new Cell(1, 64, 0);
    private final Cell d = new Cell(2, 64, 0);

    @Test
    void consecutiveBlocksAdvanceTogether() {
        var step = StepResolver.resolve(Set.of(), Map.of(a, EAST, b, EAST));
        assertEquals(Map.of(a, b, b, c), step.moves());
        assertTrue(step.phantoms().isEmpty());
    }

    @Test
    void sidewaysDepartureDoesNotAllowCuttingTheCorner() {
        var step = StepResolver.resolve(Set.of(), Map.of(a, EAST, b, SOUTH));
        assertEquals(Map.of(b, new Cell(0, 64, 1)), step.moves());
        assertTrue(step.phantoms().isEmpty());
    }

    @Test
    void wallStopsEntireTrainWithoutPhantom() {
        var step = StepResolver.resolve(Set.of(d), Map.of(a, EAST, b, EAST, c, EAST));
        assertEquals(new StepResult(Map.of(), Set.of()), step);
    }

    @Test
    void contendersAndTheirFollowersStopAtOnePhantom() {
        var step = StepResolver.resolve(Set.of(), Map.of(a, EAST, c, WEST, d, WEST, b.next(SOUTH), NORTH));
        assertEquals(new StepResult(Map.of(), Set.of(b)), step);
    }

    @Test
    void facingBlocksCannotSwap() {
        var step = StepResolver.resolve(Set.of(), Map.of(a, EAST, b, WEST));
        assertEquals(new StepResult(Map.of(), Set.of()), step);
    }

    @Test
    void differentHeightsDoNotCollide() {
        var step = StepResolver.resolve(Set.of(new Cell(0, 63, 0)), Map.of(a, EAST));
        assertEquals(Map.of(a, b), step.moves());
    }

    @Test
    void rejectsContradictorySnapshot() {
        assertThrows(IllegalArgumentException.class, () -> StepResolver.resolve(Set.of(b), Map.of(b, EAST)));
    }

    @Test
    void allTwoByTwoLayoutsAreOrderIndependent() {
        GridChecks.main(new String[0]);
    }
}
