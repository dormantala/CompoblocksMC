package com.compoblocks.core.grid;

import java.util.*;

/** Rigid components at one grid boundary. Prop IDs stay stable for input, history and rendering. */
public final class Connections {
    public record Joint(int first, int second, Direction direction) {}

    private final Map<Integer, Integer> roots = new HashMap<>();
    private final Map<Integer, Assembly> shapes;
    private final Set<Joint> joints;

    Connections(Map<Integer, Assembly> parts, Set<Integer> magenta) {
        if (magenta.isEmpty()) {
            shapes = parts;
            joints = Set.of();
            return;
        }
        var index = new HashMap<Cell, Integer>();
        parts.forEach((id, part) -> part.cells().forEach(c -> index.put(c, id)));
        var edges = new HashSet<Joint>();
        var graph = new HashMap<Integer, Set<Integer>>();
        for (int id : magenta) {
            if (!parts.containsKey(id)) continue;
            Cell from = parts.get(id).anchor();
            for (Direction direction : Direction.values()) {
                Integer other = index.get(from.next(direction));
                if (other == null || other == id || (magenta.contains(other) && other < id)) continue;
                edges.add(new Joint(id, other, direction));
                graph.computeIfAbsent(id, k -> new HashSet<>()).add(other);
                graph.computeIfAbsent(other, k -> new HashSet<>()).add(id);
            }
        }
        joints = Set.copyOf(edges);
        shapes = new HashMap<>();
        var pending = new ArrayDeque<Integer>();
        for (int id : new TreeSet<>(parts.keySet())) {
            if (roots.containsKey(id)) continue;
            var cells = new ArrayList<Cell>();
            pending.add(id);
            while (!pending.isEmpty()) {
                int next = pending.remove();
                if (roots.putIfAbsent(next, id) != null) continue;
                cells.addAll(parts.get(next).cells());
                pending.addAll(graph.getOrDefault(next, Set.of()));
            }
            shapes.put(id, new Assembly(cells));
        }
    }

    int root(int id) { return roots.getOrDefault(id, id); }
    Map<Integer, Assembly> shapes() { return shapes; }
    Set<Joint> joints() { return joints; }

    /** At new contacts only the velocity pointing into the other shape is cancelled. */
    Map<Integer, Direction> combine(Connections before, Map<Integer, Direction> incoming) {
        var stopped = new HashSet<Integer>();
        for (Joint edge : joints) {
            int a = before.root(edge.first()), b = before.root(edge.second());
            if (a == b) continue;
            Direction da = incoming.get(a), db = incoming.get(b);
            if (da == db) continue;
            if (da == edge.direction()) stopped.add(a);
            if (db == edge.direction().opposite()) stopped.add(b);
        }
        var directions = new HashMap<Integer, Direction>();
        var conflicting = new HashSet<Integer>();
        incoming.forEach((id, direction) -> {
            if (stopped.contains(id)) return;
            int group = root(id);
            Direction other = directions.putIfAbsent(group, direction);
            if (other != null && other != direction) conflicting.add(group);
        });
        conflicting.forEach(directions::remove);
        return directions;
    }
}
