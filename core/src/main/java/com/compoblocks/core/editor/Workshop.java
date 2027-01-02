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
        install(new Simulation(terrain, expanded));
        markers.put(id, marker);
        initial.put(id, body);
        history.clear();
    }

    public boolean canPush(int id, Direction direction) {
        if (moving() || !current.containsKey(id) || wet(id) || marker(id).type().equals("cyan")) return false;
        Cell cell = current.get(id).cells().getFirst();
        Cell next = cell.next(direction);
        return !terrain.water(cell) && !terrain.solid(cell) && !occupied(next) && !terrain.solid(next);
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
        install(new Simulation(terrain, undo ? history.peek() : initial));
        if (undo) history.pop();
        else history.clear();
        return true;
    }
}
