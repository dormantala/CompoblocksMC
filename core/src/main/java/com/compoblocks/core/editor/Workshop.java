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
        var magenta = new HashSet<Integer>();
        for (int id : positions.keySet()) {
            if (marker(id).type().equals("magenta_block")) magenta.add(id);
        }
        return new Simulation(terrain, positions, axes, magenta);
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

    public Set<Connections.Joint> joints() { return simulation.joints(); }
    public Map<Cell, Integer> phantoms() { return simulation.phantoms(); }
    public Set<Cell> locks() { return simulation.locks(); }
    public Set<MagneticField.Contact> contacts() { return simulation.contacts(); }
    public List<MagneticField.Beam> beams() { return simulation.beams(); }

    public boolean empty() { return markers.isEmpty(); }
    public boolean occupied(Cell cell) { return occupied.contains(cell); }
    public boolean moving() { return simulation.isMoving(); }
    public Map<Integer, Assembly> bodies() { return current; }
    public Marker marker(int id) { return markers.get(id); }
    public double progress() { return simulation.progress(); }
    public Cell target(Cell cell) { return simulation.destinations().getOrDefault(cell, cell); }
    public boolean wet(int id) { return simulation.submerged(id); }

    public boolean canAdd(Cell cell) {
        return !moving() && !occupied(cell) && !initial.containsValue(Assembly.of(cell));
    }

    public void add(Cell cell, Marker marker) {
        addAll(Map.of(cell, marker));
    }

    /** Validate and install a whole layout before the first field scan or gravity step. */
    public void addAll(Map<Cell, Marker> additions) {
        if (additions.isEmpty()) return;
        int group = markers.isEmpty() ? additions.values().iterator().next().group() : marker(1).group();
        var expanded = new HashMap<>(current);
        var added = new LinkedHashMap<Integer, Marker>();
        int id = markers.size();
        for (var entry : additions.entrySet()) {
            Marker marker = entry.getValue();
            if (!marker.playable() || marker.group() != group || !canAdd(entry.getKey())) {
                throw new IllegalArgumentException("Проверьте группу, исходную клетку и тип блока " + entry.getKey());
            }
            added.put(++id, marker);
            expanded.put(id, Assembly.of(entry.getKey()));
        }
        markers.putAll(added);
        try {
            install(build(expanded));
        } catch (RuntimeException ex) {
            added.keySet().forEach(markers::remove);
            throw ex;
        }
        added.keySet().forEach(key -> initial.put(key, expanded.get(key)));
        history.clear();
    }

    private Map<Integer, Direction> launch(int id, Direction direction) {
        if (moving() || !current.containsKey(id) || wet(id) || marker(id).type().equals("cyan_block")
                || !simulation.allows(id, direction)) return Map.of();
        Cell cell = current.get(id).cells().getFirst();
        if (terrain.solid(cell) || terrain.water(cell)) return Map.of();
        Map<Integer, Direction> impulses = new HashMap<>();
        impulses.put(id, direction);
        if (marker(id).type().equals("purple_block")) {
            for (int other : current.keySet()) {
                if (marker(other).type().equals("purple_block") && !wet(other) && simulation.allows(other, direction)) {
                    impulses.put(other, direction);
                }
            }
        }
        return impulses;
    }

    public boolean canPush(int id, Direction direction) {
        return simulation.canLaunch(id, launch(id, direction));
    }

    public boolean push(int id, Direction direction) {
        var impulses = launch(id, direction);
        if (!simulation.canLaunch(id, impulses)) return false;
        simulation.start(impulses);
        if (!moving()) return false;
        history.push(current);
        if (history.size() > 128) history.removeLast();
        install(simulation);
        return true;
    }

    public void tick() {
        boolean active = moving();
        simulation.tick();
        if (!active) return;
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
