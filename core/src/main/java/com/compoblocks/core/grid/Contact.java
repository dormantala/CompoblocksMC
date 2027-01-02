package com.compoblocks.core.grid;

import java.util.Optional;

/** Horizontal face contact in Minecraft coordinates, including the player's half-width. */
public record Contact(Direction direction, double gap) {
    public static Optional<Contact> facing(Cell cell, double x, double feet, double z, double yaw) {
        if (feet >= cell.y() + 0.96 || feet < cell.y() - 0.45) return Optional.empty();
        int quarter = (int) Math.round(yaw / 90.0);
        if (Math.abs(yaw - 90.0 * quarter) > 44.0) return Optional.empty();
        Direction direction = switch (Math.floorMod(quarter, 4)) {
            case 0 -> Direction.SOUTH;
            case 1 -> Direction.WEST;
            case 2 -> Direction.NORTH;
            default -> Direction.EAST;
        };
        Cell next = cell.next(direction);
        int dx = next.x() - cell.x();
        int dz = next.z() - cell.z();
        double offsetX = cell.x() + 0.5 - x;
        double offsetZ = cell.z() + 0.5 - z;
        double forward = offsetX * dx + offsetZ * dz;
        double side = Math.abs(offsetX * dz - offsetZ * dx);
        if (forward < 0.55 || forward > 2.3 || side > 0.49) return Optional.empty();
        return Optional.of(new Contact(direction, Math.max(0, forward - 0.8)));
    }

    public boolean touching() {
        return gap <= 0.055;
    }
}
