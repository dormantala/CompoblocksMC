package com.compoblocks.core.grid;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Resolves a single horizontal step of independent, one-cell blocks in one world. */
public final class StepResolver {
    private StepResolver() {}

    /**
     * @param stationary solid cells and props without a movement intent
     * @param intents one direction per moving prop, keyed by starting cell
     * @throws IllegalArgumentException when a source is also marked stationary
     */
    public static StepResult resolve(Set<Cell> stationary, Map<Cell, Direction> intents) {
        Map<Cell, Cell> moves = new HashMap<>();
        Map<Cell, Cell> firstClaim = new HashMap<>();
        Map<Cell, Cell> follower = new HashMap<>();
        Set<Cell> phantoms = new HashSet<>();
        ArrayDeque<Cell> blocked = new ArrayDeque<>();

        for (var entry : intents.entrySet()) {
            Cell from = Objects.requireNonNull(entry.getKey());
            if (stationary.contains(from)) {
                throw new IllegalArgumentException("Stationary source " + from);
            }
            Direction direction = Objects.requireNonNull(entry.getValue());
            Cell to = from.next(direction);
            Direction leading = intents.get(to);
            if (stationary.contains(to) || (leading != null && leading != direction)) {
                blocked.add(from);
                continue;
            }

            moves.put(from, to);
            if (leading != null) {
                // Only a block directly behind the leader can enter its cell.
                follower.put(to, from);
            } else {
                Cell first = firstClaim.putIfAbsent(to, from);
                if (first != null) {
                    if (phantoms.add(to)) {
                        blocked.add(first);
                    }
                    blocked.add(from);
                }
            }
        }

        // A stopped leader blocks the whole train, regardless of iteration order.
        while (!blocked.isEmpty()) {
            Cell from = blocked.remove();
            moves.remove(from);
            Cell behind = follower.get(from);
            if (behind != null) {
                blocked.add(behind);
            }
        }
        return new StepResult(moves, phantoms);
    }
}
