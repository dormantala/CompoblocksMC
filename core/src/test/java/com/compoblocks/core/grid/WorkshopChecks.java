package com.compoblocks.core.grid;

import com.compoblocks.core.editor.*;
import java.util.*;

public final class WorkshopChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static Cell at(int x) { return new Cell(x, 64, 0); }

    public static void main(String[] args) {
        check(Marker.BLOCKS.equals(Set.of("orange_block", "cyan_block", "magenta_block", "purple_block")));
        for (String type : Marker.BLOCKS) {
            for (String option : List.of("default","horizontal","vertical","rotator")) {
                Marker marker = new Marker(type, 3, option);
                String legacy = type.substring(0, type.length() - "_block".length());
                check(marker.type().equals(type));
                check(marker.equals(new Marker(legacy, 3, option)));
                check(marker.page().lines().toList().get(1).equals("type: " + type));
                check(marker.equals(Marker.parse(marker.page().replace(type, legacy))));
                Marker fromItem = Marker.parse(marker.page());
                check(fromItem.equals(marker));
                check(fromItem.playable() == !option.equals("rotator"));
                if (fromItem.playable()) {
                    var scene = new Workshop(new Terrain(Set.of(at(0).below()), Set.of()));
                    check(scene.canAdd(at(0)));
                    scene.add(at(0), fromItem);
                    check(scene.occupied(at(0)) && !scene.canAdd(at(0)));
                    check(scene.marker(1).equals(marker) && !scene.moving());
                }
            }
        }
        for (String type : Marker.FLOOR) {
            Marker marker = new Marker(type, 42, "default");
            check(Marker.parse(marker.page()).equals(marker));
            check(!marker.playable());
        }
        for (String bad : List.of("hello", "[prop]\ntype: cyan\ngroup: -3",
                "[prop]\ntype: orange_block_block\ngroup: 1",
                "[prop]\ntype: orange_block\ngroup: 1\ngroup: 3",
                "[prop]\ntype: cyan_block\ngroup: 2\nmodification: magnet")) {
            try { Marker.parse(bad); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { }
        }
        for (int angle : new int[]{-134,-90,-46,270}) {
            var face = Contact.facing(at(0), -0.3, 64, 0.5, angle).orElseThrow();
            check(face.direction() == Direction.EAST && face.touching());
        }
        check(Contact.facing(at(0), -0.3, 64, 0.5, -45).isEmpty());
        check(Contact.facing(at(0), -0.3, 65, 0.5, -90).isEmpty());
        check(Contact.facing(at(0), -0.3, 64, 1.1, -90).isEmpty());

        // Both magnets and the intervening target must exist before a field acts.
        for (boolean reverse : List.of(true, false)) {
            var floor = new HashSet<Cell>();
            for (int x = 0; x <= 6; x++) floor.add(at(x).below());
            Workshop batch = new Workshop(new Terrain(floor, Set.of()));
            var pair = new LinkedHashMap<Cell, Marker>();
            pair.put(at(reverse ? 6 : 0), new Marker("orange", 7, "horizontal"));
            pair.put(at(reverse ? 0 : 6), new Marker("cyan", 7, "horizontal"));
            pair.put(at(3), new Marker("purple", 7, "default"));
            batch.addAll(pair);
            check(!batch.moving() && batch.bodies().size() == 3 && batch.occupied(at(3)));
            check(batch.restore(false) && !batch.moving());
            try {
                batch.addAll(Map.of(at(1), new Marker("purple", 7, "default"),
                        at(2), new Marker("cyan", 8, "default")));
                throw new AssertionError();
            } catch (IllegalArgumentException expected) { }
            check(batch.bodies().size() == 3 && !batch.occupied(at(1)));
        }
        Workshop rejected = new Workshop(new Terrain(Set.of(at(2)), Set.of()));
        try {
            rejected.addAll(Map.of(at(1), new Marker("orange", 1, "default"),
                    at(2), new Marker("cyan", 1, "default")));
            throw new AssertionError();
        } catch (IllegalArgumentException expected) { }
        check(rejected.empty() && rejected.bodies().isEmpty());

        Marker orange = new Marker("orange", 1, "default");
        Marker cyan = new Marker("cyan", 1, "default");
        Set<Cell> walls = new HashSet<>();
        TerrainView terrain = new TerrainView() {
            public boolean water(Cell c) { return false; }
            public boolean solid(Cell c) { return c.y() == 63 || walls.contains(c); }
        };
        for (boolean reverse : List.of(true, false)) {
            var board = new Workshop(terrain);
            board.add(at(reverse ? 5 : 0), reverse ? cyan : orange);
            board.add(at(reverse ? 0 : 5), reverse ? orange : cyan);
            int id = reverse ? 2 : 1;
            check(!board.push(3-id, Direction.EAST));
            check(board.push(id, Direction.EAST));
            check(!board.canAdd(at(7)));
            check(board.occupied(at(1)) && board.occupied(at(0)));
            check(!board.push(id, Direction.WEST));
            for (int tick = 0; tick < 8; tick++) {
                check(board.moving());
                board.tick();
            }
            check(!board.moving() && board.occupied(at(4)) && board.occupied(at(5)));
            check(!board.canAdd(at(0)) && board.canAdd(at(7)));
            check(!board.push(id, Direction.EAST));
            walls.add(at(0));
            try { board.restore(true); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { }
            check(board.occupied(at(4)));
            walls.clear();
            check(board.restore(true) && board.occupied(at(0)));
            check(board.push(id, Direction.EAST));
            board.tick();
            check(board.restore(false) && !board.moving() && !board.restore(true));
        }
        Workshop drop = new Workshop(new Terrain(Set.of(at(0).below()), Set.of()));
        drop.add(at(0), orange);
        check(drop.push(1, Direction.EAST));
        for (int i = 0; i < 14; i++) drop.tick();
        check(drop.bodies().isEmpty() && drop.restore(true) && drop.occupied(at(0)));
        System.out.println("Checked templates, contact, movement, undo, reset and recovery.");
    }
}
