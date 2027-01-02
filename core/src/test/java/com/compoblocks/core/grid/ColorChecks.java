package com.compoblocks.core.grid;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.editor.Workshop;
import java.util.*;

import static com.compoblocks.core.grid.Direction.*;
import static com.compoblocks.core.grid.MagneticField.Axis.*;

public final class ColorChecks {
    private static final class Floor implements TerrainView {
        final Set<Cell> walls = new HashSet<>();
        final Set<Cell> holes = new HashSet<>();
        public boolean solid(Cell c) { return c.y() == 63 && !holes.contains(c) || walls.contains(c); }
        public boolean water(Cell c) { return false; }
    }

    private static Cell at(int x, int z) { return new Cell(x, 64, z); }
    private static Assembly prop(int x, int z) { return Assembly.of(at(x,z)); }
    private static Marker color(String type) { return new Marker(type, 1, "default"); }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void step(Workshop group) {
        check(group.moving(), "expected motion");
        group.tick();
        group.tick();
    }

    static void joints() {
        var floor = new Floor();
        var group = new Workshop(floor);
        group.add(at(0,0), color("orange"));
        group.add(at(1,0), color("magenta"));
        group.add(at(2,0), color("purple"));
        group.add(at(3,0), color("orange"));
        group.add(at(5,0), color("purple"));
        check(group.joints().size() == 2, "only magenta edges");
        check(group.push(1, SOUTH), "orange");
        step(group);
        check(group.occupied(at(2,1)) && group.occupied(at(3,0)) && group.occupied(at(5,0)), "no relay");
        check(group.restore(true) && group.push(3, SOUTH), "purple inside");
        step(group);
        check(group.occupied(at(0,1)) && group.occupied(at(5,1)) && group.occupied(at(3,0)), "parallel");
        check(group.restore(false), "reset");
        floor.walls.add(at(0,1));
        check(!group.canPush(3, SOUTH) && !group.push(3, SOUTH) && !group.moving(), "blocked arm");
        check(!group.restore(true), "refusal must not write history");

        group = new Workshop(new Floor());
        group.add(at(0,0), color("magenta"));
        group.add(at(1,0), color("orange"));
        group.add(at(2,0), color("magenta"));
        group.add(at(3,1), color("cyan"));
        check(group.joints().size() == 2 && group.push(1, NORTH), "chain and diagonal");
        step(group);
        check(group.occupied(at(2,-1)) && group.occupied(at(3,1)), "transitive movement");
    }

    static void pickup() {
        for (boolean reverse : List.of(false,true)) {
            for (boolean mobileMagenta : List.of(true,false)) {
                var floor = new Floor();
                var group = new Workshop(floor);
                int moving = reverse ? 2 : 1;
                for (int id = 1; id <= 2; id++) {
                    group.add(id == moving ? at(0,0) : at(2,1),
                            color((id == moving) == mobileMagenta ? "magenta" : "orange"));
                }
                check(group.joints().isEmpty() && group.push(moving,EAST), "approach");
                step(group);
                check(group.joints().isEmpty(), "diagonal");
                step(group);
                check(group.joints().size() == 1 && group.target(at(2,1)).equals(at(3,1)), "side pickup");
                step(group);
                check(group.occupied(at(3,1)) && group.restore(true) && group.joints().isEmpty(), "undo pickup");
                floor.walls.add(at(3,1));
                check(group.push(moving,EAST), "second approach");
                step(group);
                step(group);
                check(!group.moving() && group.occupied(at(2,0)), "wall after pickup");
                check(group.restore(false) && group.joints().isEmpty(), "reset pickup");
            }
        }
        var group = new Workshop(new Floor());
        group.add(at(0,0), color("orange"));
        group.add(at(3,0), color("magenta"));
        check(group.push(1,EAST), "straight approach");
        step(group);
        step(group);
        check(group.joints().size() == 1 && !group.moving() && group.occupied(at(2,0)), "head on");
    }

    static void parallel() {
        var floor = new Floor();
        var group = new Workshop(floor);
        group.add(at(0,0), color("purple"));
        group.add(at(1,0), color("purple"));
        group.add(at(0,3), color("purple"));
        floor.walls.add(at(2,0));
        check(!group.push(1, EAST) && !group.moving() && group.occupied(at(0,3)), "blocked source");
        floor.walls.clear();
        floor.walls.add(at(3,0));
        floor.walls.add(at(4,3));
        check(group.push(1, EAST), "neighbouring purple");
        step(group);
        check(group.occupied(at(1,0)) && group.occupied(at(2,0)) && group.occupied(at(1,3)), "follow");
        step(group);
        step(group);
        check(!group.moving() && group.occupied(at(3,3)) && group.occupied(at(1,0)), "independent stop");
        check(group.restore(true) && group.occupied(at(0,0)) && group.occupied(at(0,3)), "batch undo");

        var other = new Workshop(floor);
        other.add(at(1,1), new Marker("purple", 2, "default"));
        check(group.push(1, EAST) && !other.moving(), "separate group does not receive pulse");
        step(group);
        check(other.occupied(at(1,1)), "other group unaffected");

        group = new Workshop(new Floor());
        group.add(at(0,0), color("purple"));
        group.add(at(0,1), color("magenta"));
        group.add(at(0,2), color("purple"));
        group.add(at(0,5), color("purple"));
        check(group.push(1, EAST), "double receiver");
        step(group);
        check(group.occupied(at(1,0)) && group.occupied(at(1,2)) && group.occupied(at(1,5)), "one step only");
    }

    static void collision() {
        for (int magenta : List.of(1,2)) {
            var sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(2,-1)), Map.of(), Set.of(magenta));
            sim.start(Map.of(1,EAST,2,SOUTH));
            sim.tick();
            sim.tick();
            check(sim.destinations().equals(Map.of(at(1,0),at(1,1),at(2,0),at(2,1))), "perpendicular");
            sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(3,0)), Map.of(), Set.of(magenta));
            sim.start(Map.of(1,EAST,2,WEST));
            sim.tick();
            sim.tick();
            check(!sim.isMoving() && sim.joints().size() == 1, "opposite");
            sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(2,0)), Map.of(), Set.of(magenta));
            sim.start(Map.of(1,EAST,2,WEST));
            check(sim.joints().isEmpty() && sim.phantoms().containsKey(at(1,0)), "no merge over gap");
        }
    }

    static void supportAndFields() {
        var floor = new Floor();
        var group = new Workshop(floor);
        group.add(at(0,0), color("magenta"));
        group.add(at(1,0), color("cyan"));
        floor.holes.add(at(1,0).below());
        group.refresh();
        check(!group.moving() && !group.canPush(2,EAST), "one support and cyan");
        check(!group.push(2, EAST) && group.push(1, EAST), "push through internal neighbour");
        step(group);
        check(group.occupied(at(2,0)) && group.occupied(at(1,0)), "cyan carried");
        check(group.restore(true), "undo rigid move");
        floor.holes.add(at(0,0).below());
        group.refresh();
        for (int i = 0; i < 6; i++) step(group);
        check(group.bodies().isEmpty() && group.joints().isEmpty(), "whole assembly removed");

        group = new Workshop(new Floor());
        group.fields(false);
        group.add(at(0,0), color("magenta"));
        group.add(at(0,1), new Marker("cyan", 1, "horizontal"));
        group.add(at(4,1), color("purple"));
        group.add(at(4,2), color("magenta"));
        group.add(at(4,5), color("purple"));
        group.fields(true);
        step(group);
        check(group.occupied(at(3,1)) && group.occupied(at(3,2)) && group.occupied(at(4,5)), "pull without pulse");
        step(group);
        step(group);
        check(!group.moving() && group.occupied(at(1,2)), "magnet stop");

        var sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(1,0),3,prop(4,0),
                4,prop(0,1),5,prop(4,1)), Map.of(1,X,4,X), Set.of(1,3));
        check(sim.destinations().equals(Map.of(at(4,1),at(3,1),at(4,0),at(3,0))), "self shielding");
        sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(0,1),3,prop(4,0),4,prop(4,1)),
                Map.of(1,X,2,X), Set.of(1,3));
        check(sim.destinations().size() == 2, "aligned magnets do not cancel");
    }

    public static void main(String[] args) {
        joints();
        pickup();
        parallel();
        collision();
        supportAndFields();
        System.out.println("Checked Merge, Parallel Pulse, direction changes, support, history and fields.");
    }
}
