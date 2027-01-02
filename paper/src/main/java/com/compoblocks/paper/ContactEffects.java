package com.compoblocks.paper;

import com.compoblocks.core.editor.Workshop;
import com.compoblocks.core.grid.Cell;
import com.compoblocks.core.grid.Connections.Joint;
import com.compoblocks.core.grid.Simulation;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.joml.Matrix4f;

/** Display-only seams and collision previews. None of these entities is a hitbox. */
final class ContactEffects {
    private final World world;
    private final Map<Joint, Seam> seams = new HashMap<>();
    private final Map<Cell, BlockDisplay> glass = new HashMap<>();

    ContactEffects(World world) { this.world = world; }

    private boolean loaded(Cell c) {
        return c.y() >= world.getMinHeight() && c.y() < world.getMaxHeight()
                && world.isChunkLoaded(c.x() >> 4, c.z() >> 4);
    }

    private BlockDisplay create(Location point, Material block) {
        return world.spawn(point, BlockDisplay.class, display -> {
            PropView.prepare(display);
            display.setBlock(block.createBlockData());
            display.setTeleportDuration(1);
        });
    }

    private final class Seam {
        final BlockDisplay line;
        Location previous;
        int age;

        Seam(Location position) {
            line = create(position, Material.MAGENTA_CONCRETE);
            previous = position;
        }

        void draw(Location position, boolean alongX) {
            if (!previous.equals(position)) {
                line.teleport(position);
                previous = position;
            }
            if (age > 6) return;
            float width = .055f + .11f * (6 - age++) / 6f;
            float x = alongX ? width : 1.012f;
            float z = alongX ? 1.012f : width;
            line.setTransformationMatrix(new Matrix4f().translation(-x/2, -.006f, -z/2).scale(x, 1.012f, z));
        }
    }

    void render(Workshop board, Map<Integer, PropView> views, boolean returning) {
        var visible = new HashSet<Joint>();
        for (var edge : board.joints()) {
            PropView first = views.get(edge.first()), second = views.get(edge.second());
            if (first == null || second == null) continue;
            Location a = first.position(), b = second.position();
            if (a == null || b == null || Math.abs(a.distanceSquared(b) - 1) > .0001) continue;
            boolean alongX = Math.abs(a.getX() - b.getX()) > .999;
            if (!alongX && Math.abs(a.getZ() - b.getZ()) < .999) continue;
            Location center = a.clone().add(b).multiply(.5).add(.5, 0, .5);
            Seam seam = seams.get(edge);
            if (seam == null || !seam.line.isValid()) {
                seam = new Seam(center);
                seams.put(edge, seam);
            }
            seam.draw(center, alongX);
            visible.add(edge);
        }
        seams.entrySet().removeIf(entry -> {
            if (visible.contains(entry.getKey())) return false;
            entry.getValue().line.remove();
            return true;
        });
        if (returning) {
            glass.values().forEach(BlockDisplay::remove);
            glass.clear();
        } else renderGlass(board);
    }

    private void renderGlass(Workshop board) {
        Map<Cell, Integer> fading = board.phantoms();
        Set<Cell> permanent = board.locks();
        glass.entrySet().removeIf(entry -> {
            Cell c = entry.getKey();
            if ((permanent.contains(c) || fading.containsKey(c)) && loaded(c) && entry.getValue().isValid()) return false;
            entry.getValue().remove();
            return true;
        });
        for (Cell c : permanent) if (loaded(c)) glass.computeIfAbsent(c, this::glassAt);
        fading.forEach((c, remaining) -> {
            if (permanent.contains(c) || !loaded(c)) return;
            BlockDisplay display = glass.computeIfAbsent(c, cell -> {
                world.playSound(new Location(world, cell.x()+.5, cell.y()+.5, cell.z()+.5),
                        "minecraft:block.glass.break", .45f, 1.5f);
                return glassAt(cell);
            });
            float size = (float) remaining / Simulation.PHANTOM_TICKS;
            float offset = (1 - size) / 2;
            display.setTransformationMatrix(new Matrix4f().translation(offset, offset, offset).scale(size));
        });
    }

    private BlockDisplay glassAt(Cell c) {
        return create(new Location(world, c.x(), c.y(), c.z()), Material.WHITE_STAINED_GLASS);
    }

    void close() {
        seams.values().forEach(s -> s.line.remove());
        seams.clear();
        glass.values().forEach(BlockDisplay::remove);
        glass.clear();
    }
}
