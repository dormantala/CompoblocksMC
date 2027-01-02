package com.compoblocks.core.grid;

import java.util.Collections;
import java.util.Set;

/** Collision data only. Air and cosmetic blocks are absent from both sets. */
public record Terrain(Set<Cell> solids, Set<Cell> water) implements TerrainView {
    public Terrain {
        solids = Set.copyOf(solids);
        water = Set.copyOf(water);
        if (!Collections.disjoint(solids, water)) {
            throw new IllegalArgumentException("A terrain cell cannot be both solid and water");
        }
    }

    @Override public boolean solid(Cell cell) { return solids.contains(cell); }
    @Override public boolean water(Cell cell) { return water.contains(cell); }
}
