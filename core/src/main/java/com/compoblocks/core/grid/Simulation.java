package com.compoblocks.core.grid;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * One synchronous physical scene. The caller supplies already formed rigid bodies
 * and validated horizontal impulses. No timers or server entities live here.
 */
public final class Simulation {
    public static final int DEFAULT_TICKS_PER_CELL = 2;
    public static final int DEFAULT_FALL_LIMIT = 6;
    public static final int PHANTOM_TICKS = 10;

    private final int ticksPerCell;
    private final int fallLimit;
    private final Map<Integer, Assembly> bodies;
    private final Set<Integer> submerged = new HashSet<>();
    private final Map<Integer, Integer> fallDepth = new HashMap<>();
    private final Map<Cell, Integer> phantoms = new HashMap<>();
    private Map<Integer, Direction> horizontal = Map.of();
    private final Map<Integer, MagneticField.Axis> magnets;
    private MagneticField.Scan field = MagneticField.EMPTY;
    private Set<Cell> locks = Set.of();
    private Map<Integer, MagneticField.Pull> pulled = Map.of();
    private TerrainView terrain;
    private StepResult step;
    private int elapsed;

    public Simulation(TerrainView terrain, Map<Integer, Assembly> initial) {
        this(terrain, initial, DEFAULT_TICKS_PER_CELL, DEFAULT_FALL_LIMIT);
    }

    public Simulation(TerrainView terrain, Map<Integer, Assembly> initial, int ticksPerCell, int fallLimit) {
        this(terrain, initial, ticksPerCell, fallLimit, Map.of());
    }

    public Simulation(TerrainView terrain, Map<Integer, Assembly> initial, Map<Integer, MagneticField.Axis> magnets) {
        this(terrain, initial, DEFAULT_TICKS_PER_CELL, DEFAULT_FALL_LIMIT, magnets);
    }

    private Simulation(TerrainView terrain, Map<Integer, Assembly> initial, int ticksPerCell,
                       int fallLimit, Map<Integer, MagneticField.Axis> magnets) {
        this.magnets = Map.copyOf(magnets);
        if (ticksPerCell < 1 || fallLimit < 1) {
            throw new IllegalArgumentException("Expected positive ticks per cell and fall limit");
        }
        this.ticksPerCell = ticksPerCell;
        this.fallLimit = fallLimit;
        this.bodies = new LinkedHashMap<>(initial);
        bodies.forEach((id, body) -> {
            Objects.requireNonNull(id);
            Objects.requireNonNull(body);
        });
        Set<Cell> occupied = new HashSet<>();
        for (Assembly body : bodies.values()) {
            for (Cell cell : body.cells()) {
                if (!occupied.add(cell)) throw new IllegalArgumentException("Overlapping bodies at " + cell);
            }
        }
        applyTerrain(terrain);
    }

    /** Recheck even idle props when an editor removes their support. */
    public void replaceTerrain(TerrainView replacement) {
        requireRest();
        applyTerrain(replacement);
    }

    private void applyTerrain(TerrainView replacement) {
        Objects.requireNonNull(replacement);
        for (Assembly body : bodies.values()) {
            for (Cell cell : body.cells()) {
                if (replacement.solid(cell)) {
                    throw new IllegalArgumentException("Solid intersects a body at " + cell);
                }
            }
        }
        terrain = replacement;
        plan(Map.of(), Map.of(), false);
    }

    /** A batch is one action. Unknown IDs are errors, submerged targets ignore impulses. */
    public void start(Map<Integer, Direction> impulses) {
        requireRest();
        var requested = Map.copyOf(impulses);
        if (!bodies.keySet().containsAll(requested.keySet())) {
            throw new IllegalArgumentException("Unknown assembly");
        }
        if (requested.entrySet().stream().anyMatch(e -> !allows(e.getKey(), e.getValue()))) return;
        plan(requested, Map.of(), true);
    }

    public boolean allows(int id, Direction direction) {
        var force = field.pulls().get(id);
        if (force == null || direction.perpendicular(force.direction())) return true;
        if (direction != force.direction()) return false;
        return !locks.contains(bodies.get(id).anchor().next(direction));
    }

    public Set<Cell> locks() { return locks; }
    public Set<MagneticField.Contact> contacts() { return field.contacts(); }
    public java.util.List<MagneticField.Beam> beams() {
        return field.beams().stream().filter(b -> !step.moves().containsKey(b.origin())).toList();
    }

    private void requireRest() {
        if (isMoving()) throw new IllegalStateException("Motion in progress");
    }

    /** Positions remain at their source cells until the entire step commits. */
    public Map<Integer, Assembly> bodies() {
        return Map.copyOf(bodies);
    }

    public Set<Integer> submerged() {
        return Set.copyOf(submerged);
    }

    public boolean isMoving() {
        return !step.moves().isEmpty() || !fallDepth.isEmpty();
    }

    public Map<Cell, Cell> destinations() {
        return step.moves();
    }

    public double progress() {
        return (double) elapsed / ticksPerCell;
    }

    /** Cosmetic lifetime in ticks, independent of physical occupancy and input. */
    public Map<Cell, Integer> phantoms() {
        return Map.copyOf(phantoms);
    }

    public void tick() {
        if (!phantoms.isEmpty()) {
            phantoms.replaceAll((cell, remaining) -> remaining - 1);
            phantoms.values().removeIf(remaining -> remaining == 0);
        }
        if (!isMoving() || ++elapsed < ticksPerCell) return;
        elapsed = 0;
        Map<Integer, Direction> continuing = new HashMap<>();
        bodies.replaceAll((id, body) -> {
            Cell from = body.anchor();
            if (!step.moves().containsKey(from)) return body;
            if (fallDepth.containsKey(id)) {
                fallDepth.merge(id, 1, Integer::sum);
            } else {
                continuing.put(id, horizontal.get(id));
            }
            return body.translated(step.moves());
        });
        plan(continuing, pulled, false);
    }

    private void plan(Map<Integer, Direction> impulses, Map<Integer, MagneticField.Pull> previous,
                      boolean manual) {
        Set<Cell> occupied = new HashSet<>();
        bodies.values().forEach(body -> occupied.addAll(body.cells()));
        removeLostBodies(occupied);
        bodies.forEach((id, body) -> {
            if (body.cells().stream().anyMatch(terrain::water)) submerged.add(id);
            if (supported(body, occupied)) fallDepth.remove(id);
            else fallDepth.putIfAbsent(id, 0);
        });
        var excluded = new HashSet<>(submerged);
        excluded.addAll(fallDepth.keySet());
        var transit = new HashSet<>(impulses.keySet());
        // A reciprocal pair rechecks both sides together. All other travelling
        // magnets remain receivers, even on the tick when they turn a corner.
        previous.keySet().stream().filter(field::mutual).forEach(transit::remove);
        var sliding = new HashMap<>(impulses);
        previous.keySet().forEach(sliding::remove);
        var scan = MagneticField.scan(terrain, bodies, magnets, excluded, transit, previous);
        if (!locks.isEmpty() && impulses.isEmpty() && !isMoving() && fallDepth.isEmpty()
                && scan.equals(field) && field.pulls().keySet().stream().allMatch(field::mutual)) return;
        var directions = combine(sliding, scan, manual);
        step = resolve(occupied, directions);

        // A blocked arrival can switch on at this very boundary. Re-evaluate
        // all newly stopped emitters at once, never in registration order.
        var stopped = new HashSet<Integer>();
        for (int id : impulses.keySet()) {
            if (magnets.containsKey(id) && bodies.containsKey(id) && !excluded.contains(id)
                    && !step.moves().containsKey(bodies.get(id).anchor())) stopped.add(id);
        }
        if (!stopped.isEmpty()) {
            transit.removeAll(stopped);
            stopped.forEach(sliding::remove);
            var stillPulled = new HashMap<>(previous);
            stopped.forEach(stillPulled::remove);
            scan = MagneticField.scan(terrain, bodies, magnets, excluded, transit, stillPulled);
            directions = combine(sliding, scan, manual);
            step = resolve(occupied, directions);
        }

        field = scan;
        horizontal = directions;
        var active = new HashMap<Integer, MagneticField.Pull>();
        var permanent = new HashSet<Cell>();
        for (var entry : field.pulls().entrySet()) {
            int id = entry.getKey();
            var pull = entry.getValue();
            if (directions.get(id) != pull.direction()) continue;
            Cell from = bodies.get(id).anchor();
            if (step.moves().containsKey(from)) active.put(id, pull);
            Cell to = from.next(pull.direction());
            if (field.mutual(id) && step.phantoms().contains(to)) permanent.add(to);
        }
        pulled = Map.copyOf(active);
        locks = Set.copyOf(permanent);
        for (Cell cell : step.phantoms()) {
            if (!locks.contains(cell)) phantoms.put(cell, PHANTOM_TICKS);
        }
    }

    private Map<Integer, Direction> combine(Map<Integer, Direction> sliding, MagneticField.Scan scan, boolean manual) {
        var directions = new HashMap<>(sliding);
        scan.pulls().forEach((id, pull) -> {
            if (!manual || !sliding.containsKey(id)) directions.put(id, pull.direction());
        });
        return directions;
    }

    private StepResult resolve(Set<Cell> occupied, Map<Integer, Direction> directions) {
        Map<Cell, Cell> targets = new LinkedHashMap<>();
        Map<Cell, Cell> owners = new HashMap<>();
        bodies.forEach((id, body) -> {
            boolean falling = fallDepth.containsKey(id);
            if (!falling && (submerged.contains(id) || !directions.containsKey(id))) return;
            for (Cell cell : body.cells()) {
                targets.put(cell, falling ? cell.below() : cell.next(directions.get(id)));
                owners.put(cell, body.anchor());
            }
        });
        return StepResolver.resolve(cell -> terrain.solid(cell) || occupied.contains(cell), targets, owners);
    }

    // Evaluate the whole boundary before removing anything from the snapshot.
    private void removeLostBodies(Set<Cell> occupied) {
        Set<Integer> lost = new HashSet<>();
        fallDepth.forEach((id, depth) -> {
            if (depth >= fallLimit && !supported(bodies.get(id), occupied)) lost.add(id);
        });
        for (int id : lost) {
            occupied.removeAll(bodies.remove(id).cells());
            fallDepth.remove(id);
            submerged.remove(id);
        }
    }

    private boolean supported(Assembly body, Set<Cell> occupied) {
        for (Cell cell : body.cells()) {
            Cell below = cell.below();
            if (terrain.solid(below) || occupied.contains(below)) return true;
        }
        return false;
    }
}
