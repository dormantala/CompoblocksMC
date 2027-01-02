package com.compoblocks.core.grid;

import java.util.Map;
import java.util.Set;

/** Only accepted moves, keyed by their starting cells. Apply all moves simultaneously. */
public record StepResult(Map<Cell, Cell> moves, Set<Cell> phantoms) {
    public StepResult {
        moves = Map.copyOf(moves);
        phantoms = Set.copyOf(phantoms);
    }
}
