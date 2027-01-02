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
    private Terrain terrain;
    private StepResult step;
    private int elapsed;

    public Simulation(Terrain terrain, Map<Integer, Assembly> initial) {
        this(terrain, initial, DEFAULT_TICKS_PER_CELL, DEFAULT_FALL_LIMIT);
    }

    public Simulation(Terrain terrain, Map<Integer, Assembly> initial, int ticksPerCell, int fallLimit) {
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
    public void replaceTerrain(Terrain replacement) {
        requireRest();
        applyTerrain(replacement);
    }

    private void applyTerrain(Terrain replacement) {
        Objects.requireNonNull(replacement);
        for (Assembly body : bodies.values()) {
            for (Cell cell : body.cells()) {
                if (replacement.solids().contains(cell)) {
                    throw new IllegalArgumentException("Solid intersects a body at " + cell);
                }
            }
        }
        terrain = replacement;
        plan(Map.of());
    }

    /** A batch is one action. Unknown IDs are errors, submerged targets ignore impulses. */
    public void start(Map<Integer, Direction> impulses) {
        requireRest();
        var requested = Map.copyOf(impulses);
        if (!bodies.keySet().containsAll(requested.keySet())) {
            throw new IllegalArgumentException("Unknown assembly");
        }
        plan(requested);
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
        plan(continuing);
    }

    private void plan(Map<Integer, Direction> impulses) {
        horizontal = impulses;
        Set<Cell> occupied = new HashSet<>();
        bodies.values().forEach(body -> occupied.addAll(body.cells()));
        removeLostBodies(occupied);

        Map<Cell, Cell> targets = new LinkedHashMap<>();
        Map<Cell, Cell> owners = new HashMap<>();
        bodies.forEach((id, body) -> {
            if (body.cells().stream().anyMatch(terrain.water()::contains)) submerged.add(id);
            boolean falling = !supported(body, occupied);
            if (falling) {
                fallDepth.putIfAbsent(id, 0);
            } else {
                fallDepth.remove(id);
                if (submerged.contains(id) || !impulses.containsKey(id)) return;
            }
            for (Cell cell : body.cells()) {
                targets.put(cell, falling ? cell.below() : cell.next(impulses.get(id)));
                owners.put(cell, body.anchor());
            }
        });
        step = StepResolver.resolve(cell -> terrain.solids().contains(cell) || occupied.contains(cell),
                targets, owners);
        step.phantoms().forEach(cell -> phantoms.put(cell, PHANTOM_TICKS));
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
            if (terrain.solids().contains(below) || occupied.contains(below)) return true;
        }
        return false;
    }
}
