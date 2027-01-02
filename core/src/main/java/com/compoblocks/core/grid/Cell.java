package com.compoblocks.core.grid;

/** One world-space grid position. Y is the height of the prop, not its support. */
public record Cell(int x, int y, int z) {
    public Cell below() {
        return new Cell(x, y - 1, z);
    }

    public Cell next(Direction direction) {
        return switch (direction) {
            case NORTH -> new Cell(x, y, z - 1);
            case EAST -> new Cell(x + 1, y, z);
            case SOUTH -> new Cell(x, y, z + 1);
            case WEST -> new Cell(x - 1, y, z);
        };
    }
}
