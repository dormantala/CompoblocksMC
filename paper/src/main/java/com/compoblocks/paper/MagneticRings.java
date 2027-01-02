package com.compoblocks.paper;

import com.compoblocks.core.editor.Workshop;
import com.compoblocks.core.grid.Cell;
import com.compoblocks.core.grid.Direction;
import com.compoblocks.core.grid.MagneticField;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.joml.Matrix4f;

/** One thin, hollow square per visible cell. The client interpolates each one-block pass. */
final class MagneticRings {
    private static final int PASS_TICKS = 13;
    private static final float HALF = .36f;
    private record Key(int source, Direction direction) {}
    private final Map<Key, Row> rows = new HashMap<>();
    private final World world;

    MagneticRings(World world) { this.world = world; }

    private record Strip(BlockDisplay entity, Matrix4f outer, Matrix4f inner) {
        void position(boolean travel) {
            entity.setInterpolationDuration(travel ? PASS_TICKS : 0);
            entity.setInterpolationDelay(0);
            entity.setTransformationMatrix(travel ? inner : outer);
        }
    }

    private final class Row {
        final Cell origin;
        final Direction direction;
        final String type;
        final List<Strip> strips = new ArrayList<>();
        int phase;
        int length;

        Row(MagneticField.Beam beam, String type) {
            origin = beam.origin();
            direction = beam.direction();
            this.type = type;
        }

        void strip(Location center, int dx, int dz, float x, float y, float z, float w, float h, float depth) {
            var outer = new Matrix4f().translation(x + .5f*dx, y, z + .5f*dz).scale(w,h,depth);
            var inner = new Matrix4f().translation(x - .5f*dx, y, z - .5f*dz).scale(w,h,depth);
            BlockDisplay line = world.spawn(center, BlockDisplay.class, d -> {
                PropView.prepare(d);
                d.setBlock(Templates.icon(type).createBlockData());
                d.setBrightness(new Display.Brightness(15,15));
                d.setViewRange(.6f);
                d.setTransformationMatrix(outer);
            });
            strips.add(new Strip(line, outer, inner));
        }

        void append(int index) {
            Cell next = origin.next(direction);
            int dx = next.x() - origin.x(), dz = next.z() - origin.z();
            var center = new Location(world, origin.x()+.5+index*dx, origin.y()+.5, origin.z()+.5+index*dz);
            float width = .032f - .0025f * (index - 1);
            float d = -width/2;
            for (float edge : new float[]{-HALF, HALF-width}) {
                if (dx != 0) {
                    strip(center, dx,dz, d,edge,-HALF, width,width,2*HALF);
                    strip(center, dx,dz, d,-HALF+width,edge, width,2*(HALF-width),width);
                } else {
                    strip(center, dx,dz, -HALF,edge,d, 2*HALF,width,width);
                    strip(center, dx,dz, edge,-HALF+width,d, width,2*(HALF-width),width);
                }
            }
        }

        void render(int cells) {
            if (strips.stream().anyMatch(s -> !s.entity().isValid())) clear();
            if (cells < length) {
                var removed = strips.subList(4*cells, strips.size());
                removed.forEach(s -> s.entity().remove());
                removed.clear();
                length = cells;
            }
            if (length < cells) {
                while (length < cells) append(++length);
                phase = 0;
            }
            // Snap the identical repeating pattern outwards, never interpolate backwards.
            if (phase == 0) strips.forEach(s -> s.position(false));
            if (phase == 1) strips.forEach(s -> s.position(true));
            phase = (phase + 1) % (PASS_TICKS + 1);
        }

        void clear() {
            strips.forEach(s -> s.entity().remove());
            strips.clear();
            length = 0;
        }
    }

    void render(Workshop board) {
        var beams = board.beams();
        if (beams.isEmpty()) {
            close();
            return;
        }
        var active = new HashSet<Key>();
        var players = world.getPlayers();
        for (var beam : beams) {
            Cell c = beam.origin();
            if (!world.isChunkLoaded(c.x() >> 4, c.z() >> 4)) continue;
            var center = new Location(world, c.x()+.5,c.y()+.5,c.z()+.5);
            if (players.stream().noneMatch(p -> p.getLocation().distanceSquared(center) <= 32*32)) continue;
            int cells = 0;
            Cell cursor = c;
            while (cells < beam.length()) {
                cursor = cursor.next(beam.direction());
                if (!world.isChunkLoaded(cursor.x() >> 4, cursor.z() >> 4)) break;
                cells++;
            }
            if (cells == 0) continue;
            Key key = new Key(beam.source(), beam.direction());
            active.add(key);
            Row row = rows.get(key);
            if (row == null || !row.origin.equals(c)) {
                if (row != null) row.clear();
                row = new Row(beam, board.marker(beam.source()).type());
                rows.put(key, row);
            }
            row.render(cells);
        }
        rows.entrySet().removeIf(entry -> {
            if (active.contains(entry.getKey())) return false;
            entry.getValue().clear();
            return true;
        });
    }

    void close() {
        rows.values().forEach(Row::clear);
        rows.clear();
    }
}
