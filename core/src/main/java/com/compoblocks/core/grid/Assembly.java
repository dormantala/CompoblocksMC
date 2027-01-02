package com.compoblocks.core.grid;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** A rigid footprint. The list preserves member identity by index across translations. */
public record Assembly(List<Cell> cells) {
    public Assembly {
        cells = List.copyOf(cells);
        if (cells.isEmpty() || new HashSet<>(cells).size() != cells.size()) {
            throw new IllegalArgumentException("Expected a non-empty footprint with distinct cells");
        }
        int y = cells.getFirst().y();
        if (cells.stream().anyMatch(cell -> cell.y() != y)) {
            throw new IllegalArgumentException("All members must share a height");
        }
    }

    public static Assembly of(Cell... cells) {
        return new Assembly(List.of(cells));
    }

    Cell anchor() {
        return cells.getFirst();
    }

    Assembly translated(Map<Cell, Cell> moves) {
        if (!moves.containsKey(anchor())) return this;
        return new Assembly(cells.stream().map(moves::get).toList());
    }
}
