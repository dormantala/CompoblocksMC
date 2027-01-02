package com.compoblocks.core.editor;

import com.compoblocks.core.grid.*;
import java.util.*;

/** One live editor group. Other groups participate through TerrainView only. */
public final class Workshop {
    private final TerrainView terrain;
    private final Map<Integer, Marker> markers = new LinkedHashMap<>();
    private final Map<Integer, Assembly> initial = new LinkedHashMap<>();
    private final Deque<Map<Integer, Assembly>> history = new ArrayDeque<>();
    private Simulation simulation;
    private boolean fieldsEnabled = true;
    private Map<Integer, Assembly> current = Map.of();
    private Set<Cell> occupied = Set.of();

    public Workshop(TerrainView terrain) {
        this.terrain = terrain;
        install(new Simulation(terrain, Map.of()));
    }

    private void install(Simulation next) {
        simulation = next;
        current = next.bodies();
        var cells = new HashSet<>(next.destinations().values());
        current.values().forEach(body -> cells.addAll(body.cells()));
        occupied = Set.copyOf(cells);
    }

    private Simulation build(Map<Integer, Assembly> positions) {
        var axes = new HashMap<Integer, MagneticField.Axis>();
        if (fieldsEnabled) positions.keySet().forEach(id -> {
            switch (markers.get(id).option()) {
                case "horizontal" -> axes.put(id, MagneticField.Axis.X);
                case "vertical" -> axes.put(id, MagneticField.Axis.Z);
            }
        });
        return new Simulation(terrain, positions, axes);
    }

    public void fields(boolean enabled) {
        if (fieldsEnabled == enabled) return;
        if (moving()) throw new IllegalArgumentException("Дождитесь остановки группы.");
        fieldsEnabled = enabled;
        try {
            install(build(current));
        } catch (IllegalArgumentException ex) {
            fieldsEnabled = !enabled;
            throw ex;
        }
        history.clear();
    }

    public Set<Cell> locks() { return simulation.locks(); }
    public Set<MagneticField.Contact> contacts() { return simulation.contacts(); }
    public List<MagneticField.Beam> beams() { return simulation.beams(); }

    public boolean occupied(Cell cell) { return occupied.contains(cell); }
    public boolean moving() { return simulation.isMoving(); }
    public Map<Integer, Assembly> bodies() { return current; }
    public Marker marker(int id) { return markers.get(id); }
    public double progress() { return simulation.progress(); }
    public Cell target(Cell cell) { return simulation.destinations().getOrDefault(cell, cell); }
    public boolean wet(int id) { return simulation.submerged().contains(id); }

    public boolean canAdd(Cell cell) {
        return !moving() && !occupied(cell) && !initial.containsValue(Assembly.of(cell));
    }

    public void add(Cell cell, Marker marker) {
        if (!marker.playable() || !canAdd(cell) || (!markers.isEmpty()
                && marker.group() != markers.get(1).group())) {
            throw new IllegalArgumentException("Проверьте группу, исходную клетку и тип блока.");
        }
        int id = markers.size() + 1;
        var body = Assembly.of(cell);
        var expanded = new HashMap<>(current);
        expanded.put(id, body);
        markers.put(id, marker);
        try {
            install(build(expanded));
        } catch (IllegalArgumentException ex) {
            markers.remove(id);
            throw ex;
        }
        initial.put(id, body);
        history.clear();
    }

    public boolean canPush(int id, Direction direction) {
        if (moving() || !current.containsKey(id) || wet(id) || marker(id).type().equals("cyan")) return false;
        Cell cell = current.get(id).cells().getFirst();
        Cell next = cell.next(direction);
        return simulation.allows(id, direction) && !terrain.water(cell) && !terrain.solid(cell) && !occupied(next) && !terrain.solid(next);
    }

    public boolean push(int id, Direction direction) {
        if (!canPush(id, direction)) return false;
        simulation.start(Map.of(id, direction));
        if (!moving()) return false;
        history.push(current);
        if (history.size() > 128) history.removeLast();
        install(simulation);
        return true;
    }

    public void tick() {
        if (!moving()) return;
        simulation.tick();
        if (simulation.progress() == 0) install(simulation);
    }

    public void refresh() {
        if (!moving() && current.values().stream().flatMap(a -> a.cells().stream()).noneMatch(terrain::solid)) {
            simulation.replaceTerrain(terrain);
            install(simulation);
        }
    }

    public boolean restore(boolean undo) {
        if (undo && history.isEmpty()) return false;
        // Validate the entire snapshot before changing the scene or its history.
        install(build(undo ? history.peek() : initial));
        if (undo) history.pop();
        else history.clear();
        return true;
    }
}
