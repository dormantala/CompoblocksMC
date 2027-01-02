package com.compoblocks.paper;

import com.compoblocks.core.editor.Workshop;
import com.compoblocks.core.grid.Cell;
import java.util.*;
import org.bukkit.*;

final class MagnetEffects {
    private record Pair(int low, int high) {}
    private Set<Pair> contacts = Set.of();
    private final World world;
    private final MagneticRings rings;

    MagnetEffects(World world) {
        this.world = world;
        rings = new MagneticRings(world);
    }

    void close() {
        rings.close();
        contacts = Set.of();
    }

    void render(Workshop board) {
        Set<Pair> now = new HashSet<>();
        for (var hit : board.contacts()) {
            int a = hit.source(), b = hit.target();
            Pair key = new Pair(Math.min(a,b), Math.max(a,b));
            if (now.add(key) && !contacts.contains(key)) {
                var cell = board.bodies().get(b).cells().getFirst();
                world.playSound(location(cell).add(.5,.5,.5), "minecraft:block.amethyst_block.chime", .65f, 1.2f);
            }
        }
        contacts = now;
        rings.render(board);
    }

    private Location location(Cell c) { return new Location(world, c.x(), c.y(), c.z()); }
}
