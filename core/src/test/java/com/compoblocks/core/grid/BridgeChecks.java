package com.compoblocks.core.grid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Compare the tick simulation with a direct calculation over every eight-cell shoreline. */
public final class BridgeChecks {
    public static void main(String[] args) {
        int layouts = 0;
        for (int mask = 0; mask < 256; mask++) {
            for (int length = 1; length <= 4; length++) {
                for (int sign : new int[]{1, -1}) {
                    check(mask, length, sign);
                    layouts++;
                }
            }
        }
        System.out.println("Checked " + layouts + " bridge layouts.");
    }

    private static void check(int mask, int length, int sign) {
        var floor = new HashSet<Cell>();
        var footprint = new ArrayList<Cell>();
        for (int x = 1 - length; x <= 0; x++) {
            footprint.add(new Cell(sign * x, 0, 0));
            floor.add(new Cell(sign * x, -1, 0));
        }
        for (int x = 1; x <= 8; x++) {
            if ((mask & (1 << (x - 1))) != 0) floor.add(new Cell(sign * x, -1, 0));
        }
        // One dry landing surface below all gaps, plus a wall at the far end.
        for (int x = 1; x <= 8; x++) floor.add(new Cell(sign * x, -2, 0));
        floor.add(new Cell(sign * 9, 0, 0));

        // A rigid row falls precisely at the first run of length consecutive holes.
        int stop = 8;
        int y = 0;
        int holes = 0;
        for (int i = 0; i < 8; i++) {
            holes = ((mask >>> i) & 1) == 0 ? holes + 1 : 0;
            if (holes == length) {
                stop = i + 1;
                y = -1;
                break;
            }
        }
        var scene = new Simulation(new Terrain(floor, Set.of()), Map.of(1, new Assembly(footprint)), 2, 6);
        scene.start(Map.of(1, sign > 0 ? Direction.EAST : Direction.WEST));
        int ticks = 0;
        while (scene.isMoving() && ticks < 20) {
            scene.tick();
            ticks++;
        }
        if (scene.isMoving() || ticks != 2 * (stop - y)) {
            throw new AssertionError("Unexpected duration " + ticks + " for " + mask + "/" + length);
        }
        for (int i = 0; i < length; i++) {
            Cell expected = new Cell(sign * (stop + i + 1 - length), y, 0);
            if (!expected.equals(scene.bodies().get(1).cells().get(i))) {
                throw new AssertionError("Expected " + expected + " for " + mask + "/" + length);
            }
        }
    }
}
