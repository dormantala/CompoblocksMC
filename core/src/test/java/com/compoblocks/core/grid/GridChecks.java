package com.compoblocks.core.grid;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

/** Standalone exhaustive check, also called from the JUnit suite. */
public final class GridChecks {
    public static void main(String[] args) {
        Direction[] directions = Direction.values();
        int states = 2 + directions.length;
        int layouts = states * states * states * states;
        for (int layout = 0; layout < layouts; layout++) {
            var stationary = new HashSet<Cell>();
            var intents = new LinkedHashMap<Cell, Direction>();
            int remaining = layout;
            for (int i = 0; i < 4; i++) {
                Cell cell = new Cell(i % 2, 64, i / 2);
                int state = remaining % states;
                remaining /= states;
                if (state == 1) stationary.add(cell);
                if (state >= 2) intents.put(cell, directions[state - 2]);
            }
            StepResult step = StepResolver.resolve(stationary, intents);
            if (!step.equals(StepResolver.resolve(stationary, intents.reversed()))) {
                throw new AssertionError("Order-dependent result for " + intents);
            }

            Set<Cell> occupied = new HashSet<>(stationary);
            for (var entry : intents.entrySet()) {
                Cell from = entry.getKey();
                Cell to = step.moves().getOrDefault(from, from);
                if (!occupied.add(to) || step.phantoms().contains(to)) {
                    throw new AssertionError("Overlapping occupants in " + step);
                }
                if (!to.equals(from) && (!to.equals(from.next(entry.getValue()))
                        || (intents.containsKey(to) && intents.get(to) != entry.getValue()))) {
                    throw new AssertionError("Invalid trajectory in " + step);
                }
            }
        }
        System.out.println("Checked " + layouts + " layouts in both orders.");
    }
}
