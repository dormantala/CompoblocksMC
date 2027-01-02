package com.compoblocks.paper;

import com.compoblocks.core.editor.Workshop;
import com.compoblocks.core.grid.Cell;
import com.compoblocks.core.grid.MagneticField;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;

final class MagnetEffects {
    private record Pair(int low, int high) {}
    private final Map<Cell, BlockDisplay> glass = new HashMap<>();
    private Set<Pair> contacts = Set.of();
    private final World world;
    private int phase;

    MagnetEffects(World world) { this.world = world; }

    void close() {
        glass.values().forEach(BlockDisplay::remove);
        glass.clear();
        contacts = Set.of();
    }

    void render(Workshop board) {
        glass.entrySet().removeIf(entry -> {
            if (board.locks().contains(entry.getKey()) && entry.getValue().isValid()) return false;
            entry.getValue().remove();
            return true;
        });
        for (Cell c : board.locks()) {
            if (world.isChunkLoaded(c.x() >> 4, c.z() >> 4)) {
                glass.computeIfAbsent(c, cell -> world.spawn(location(cell), BlockDisplay.class, d -> {
                    PropView.prepare(d);
                    d.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
                }));
            }
        }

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
        phase = (phase + 1) % 16;
        if (phase % 2 == 0) {
            for (var beam : board.beams()) ring(beam, Templates.color(board.marker(beam.source()).type()));
        }
    }

    private Location location(Cell c) { return new Location(world, c.x(), c.y(), c.z()); }

    private void ring(MagneticField.Beam beam, int color) {
        Cell origin = beam.origin();
        if (!world.isChunkLoaded(origin.x() >> 4, origin.z() >> 4)) return;
        Cell next = origin.next(beam.direction());
        int dx = next.x() - origin.x(), dz = next.z() - origin.z();
        for (double d = .65 + (14 - phase) * .18; d < beam.length() + .5; d += 2.88) {
            double x = origin.x() + .5 + d * dx, z = origin.z() + .5 + d * dz;
            var dust = new Particle.DustOptions(Color.fromRGB(color), (float) (1.05 - .09 * d));
            for (int i = 0; i < 3; i++) {
                double offset = -.33 + .22 * i;
                point(x, origin.y()+.5, z, dx, dz, offset, -.33, dust);
                point(x, origin.y()+.5, z, dx, dz, .33, offset, dust);
                point(x, origin.y()+.5, z, dx, dz, -offset, .33, dust);
                point(x, origin.y()+.5, z, dx, dz, -.33, -offset, dust);
            }
        }
    }

    private void point(double x, double y, double z, int dx, int dz, double u, double v, Particle.DustOptions dust) {
        world.spawnParticle(Particle.DUST, x + dz*u, y + v, z + dx*u, 1, 0, 0, 0, 0, dust);
    }
}
