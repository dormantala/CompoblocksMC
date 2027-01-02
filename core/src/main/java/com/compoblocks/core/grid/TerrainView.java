package com.compoblocks.core.grid;

/** Read-only terrain queries at step boundaries. */
public interface TerrainView {
    boolean solid(Cell cell);
    boolean water(Cell cell);
}
