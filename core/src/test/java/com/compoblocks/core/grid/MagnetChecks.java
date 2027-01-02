package com.compoblocks.core.grid;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.editor.Workshop;
import java.util.*;

import static com.compoblocks.core.grid.Direction.*;
import static com.compoblocks.core.grid.MagneticField.Axis.*;

public final class MagnetChecks {
    private static Cell at(int x, int z) { return new Cell(x, 64, z); }
    private static Assembly prop(int x, int z) { return Assembly.of(at(x,z)); }

    private static final class Floor implements TerrainView {
        final Set<Cell> walls = new HashSet<>();
        final Set<Cell> holes = new HashSet<>();
        public boolean solid(Cell c) { return (c.y() < 64 && !holes.contains(c)) || walls.contains(c); }
        public boolean water(Cell c) { return false; }
    }

    private static void require(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private static void step(Simulation sim) {
        require(sim.isMoving(), "unexpected pause " + sim.bodies());
        sim.tick();
        require(sim.progress() == 0.5, "half step");
        sim.tick();
    }

    private static void pair(boolean reverse, int distance, boolean arriving) {
        int left = reverse ? 2 : 1;
        int right = 3 - left;
        Floor floor = new Floor();
        int z = arriving ? -1 : 0;
        var positions = new LinkedHashMap<Integer, Assembly>();
        positions.put(1, prop(reverse ? distance : 0, z));
        positions.put(2, prop(reverse ? 0 : distance, z));
        if (arriving) {
            floor.walls.add(at(1,-1));
            floor.walls.add(at(0,1));
            floor.walls.add(at(distance,1));
        }
        var sim = new Simulation(floor, positions, Map.of(1, X, 2, X));
        if (arriving) {
            sim.start(Map.of(1, SOUTH, 2, SOUTH));
            step(sim);
        }
        for (int i = 1; i <= (distance - 1) / 2; i++) {
            require(sim.beams().isEmpty(), "moving sources must not emit");
            step(sim);
            require(sim.bodies().equals(Map.of(left, prop(i,0), right, prop(distance-i,0))), "M01/M03");
        }
        require(!sim.isMoving() && sim.phantoms().isEmpty(), "pair did not settle");
        if (distance % 2 == 0) {
            Set<Cell> lock = Set.of(at(distance/2, 0));
            for (int t = 0; t < 25; t++) {
                sim.tick();
                require(sim.locks().equals(lock) && !sim.isMoving(), "M04 lock");
            }
            sim.start(Map.of(left, WEST));
            require(!sim.isMoving(), "M04 outward");
            sim.start(Map.of(left, EAST));
            require(!sim.isMoving(), "M04 inward");
            sim.start(Map.of(left, SOUTH));
            require(sim.locks().isEmpty() && sim.isMoving(), "M04 sideways");
        } else require(sim.locks().isEmpty(), "no gap");
    }

    static void mutual() {
        for (boolean reverse : List.of(true, false)) {
            for (int d = 2; d <= 21; d++) pair(reverse, d, false);
            pair(reverse, 7, true);
        }
    }

    static void capture() {
        for (int source : List.of(1, 2)) {
            int target = 3 - source;
            var sim = new Simulation(new Floor(), Map.of(source, prop(0,0), target, prop(5,-2)), Map.of(1,X,2,X));
            sim.start(Map.of(target, SOUTH));
            step(sim);
            sim.tick();
            require(sim.bodies().get(target).equals(prop(5,-1)) && sim.contacts().isEmpty(), "M02 premature turn");
            sim.tick();
            require(sim.destinations().equals(Map.of(at(5,0),at(4,0))), "M02 source moved");
            for (int x = 4; x >= 1; x--) {
                step(sim);
                require(sim.bodies().equals(Map.of(source,prop(0,0),target,prop(x,0))), "M02 wrong capture");
            }
            require(!sim.isMoving(), "M02 stop");
        }
    }

    static void rangeAndOcclusion() {
        Floor floor = new Floor();
        for (int d : List.of(21,22,-21,-22)) {
            var sim = new Simulation(floor, Map.of(1,prop(0,0),2,prop(d,0)), Map.of(1,X));
            require(sim.isMoving() == (Math.abs(d) == 21), "M05 range");
            require(sim.beams().stream().allMatch(beam -> beam.length() == 7), "M05 visible range");
        }
        floor.walls.add(at(3,0));
        var sim = new Simulation(floor, Map.of(1,prop(0,0),2,prop(4,0)), Map.of(1,X));
        require(!sim.isMoving(), "M05 wall");
        floor.walls.clear();
        sim.replaceTerrain(floor);
        step(sim);
        floor.walls.add(at(1,0));
        step(sim);
        require(!sim.isMoving() && sim.bodies().get(2).equals(prop(2,0)), "no inertia");
        floor.walls.clear();
        sim = new Simulation(floor, Map.of(1,prop(0,0),2,prop(4,0),3,prop(6,0),4,prop(-4,0)), Map.of(1,X));
        require(sim.destinations().equals(Map.of(at(4,0),at(3,0),at(-4,0),at(-3,0))), "nearest only");
        floor.holes.add(at(3,0).below());
        step(sim);
        require(sim.destinations().get(at(3,0)).equals(at(3,0).below()), "fall beats field");
    }

    static void crossing() {
        var convoy = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(7,0),3,prop(-5,0)), Map.of(1,X,2,X));
        step(convoy);
        require(!convoy.destinations().containsKey(at(-4,0)), "moving pair emitted behind itself");
        step(convoy);
        step(convoy);
        require(convoy.destinations().containsKey(at(-4,0)), "stopped pair did not resume field");
        var sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(6,0),3,prop(3,0)), Map.of(1,X,2,X));
        require(!sim.isMoving() && sim.allows(3, EAST), "opposite fields");
        sim.start(Map.of(3, SOUTH));
        step(sim);
        require(sim.destinations().size() == 3, "new line of sight");
        sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(4,-3),3,prop(4,0)), Map.of(1,X,2,Z));
        require(!sim.isMoving(), "simultaneous perpendicular fields");
        sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,prop(4,-3),3,prop(5,0)), Map.of(1,X,2,Z));
        step(sim);
        require(sim.destinations().equals(Map.of(at(4,0),at(4,-1))), "perpendicular takeover");
        sim = new Simulation(new Floor(), Map.of(1,prop(0,0),2,Assembly.of(at(3,0),at(3,1))), Map.of(1,X));
        step(sim);
        require(sim.bodies().get(2).equals(Assembly.of(at(2,0),at(2,1))), "rigid target");
    }

    static void editor() {
        var group = new Workshop(new Floor());
        group.fields(false);
        group.add(at(0,0), new Marker("orange",1,"horizontal"));
        group.add(at(4,0), new Marker("cyan",1,"horizontal"));
        require(!group.moving(), "setup");
        group.fields(true);
        group.tick();
        group.tick();
        require(group.locks().equals(Set.of(at(2,0))) && !group.moving(), "setup on");
        require(!group.canPush(1,WEST) && !group.canPush(2,NORTH), "lock and cyan");
        require(group.push(1, NORTH) && group.locks().isEmpty(), "break lock");
        group.tick();
        require(group.restore(true) && group.locks().equals(Set.of(at(2,0))), "restore lock");
        require(group.restore(false) && group.moving(), "restart");
    }

    public static void main(String[] args) {
        mutual();
        capture();
        rangeAndOcclusion();
        crossing();
        editor();
        System.out.println("Checked M01-M05, crossings, occlusion, fall and magnetic editor controls.");
    }
}
