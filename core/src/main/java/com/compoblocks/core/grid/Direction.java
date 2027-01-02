package com.compoblocks.core.grid;

public enum Direction {
    NORTH, EAST, SOUTH, WEST;

    public Direction opposite() {
        return values()[(ordinal() + 2) % 4];
    }

    public boolean perpendicular(Direction other) {
        return this != other && this != other.opposite();
    }
}
