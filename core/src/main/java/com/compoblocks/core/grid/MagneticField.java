package com.compoblocks.core.grid;

import java.util.*;

/** One scan of the same, immutable-in-time position snapshot for all sources. */
public final class MagneticField {
    public static final int RANGE = 21;
    public static final int VISIBLE = 7;

    public enum Axis {
        X(Direction.WEST, Direction.EAST), Z(Direction.NORTH, Direction.SOUTH);
        final List<Direction> directions;
        Axis(Direction a, Direction b) { directions = List.of(a, b); }
    }

    public record Beam(int source, Cell origin, Direction direction, int length) {}
    public record Contact(int source, int target) {}
    record Pull(int source, Direction direction) {}
    record Scan(Map<Integer, Pull> pulls, Set<Contact> contacts, List<Beam> beams) {
        boolean mutual(int id) {
            Pull a = pulls.get(id);
            if (a == null) return false;
            Pull b = pulls.get(a.source());
            return b != null && b.source() == id;
        }
    }

    static final Scan EMPTY = new Scan(Map.of(), Set.of(), List.of());

    private MagneticField() {}

    static Scan scan(TerrainView terrain, Map<Integer, Assembly> bodies, Connections links,
                     Map<Integer, Axis> magnets,
                     Set<Integer> excluded, Set<Integer> inTransit, Map<Integer, Pull> previous) {
        if (magnets.isEmpty()) return EMPTY;
        Map<Cell, Integer> index = new HashMap<>();
        bodies.forEach((id, body) -> body.cells().forEach(c -> index.put(c, id)));
        Map<Integer, List<Pull>> candidates = new HashMap<>();
        var beams = new ArrayList<Beam>();
        var contacts = new HashSet<Contact>();
        magnets.forEach((part, axis) -> {
            int source = links.root(part);
            if (excluded.contains(source) || inTransit.contains(source) || !bodies.containsKey(part)) return;
            Pull prior = previous.get(source);
            Pull partner = prior == null ? null : previous.get(prior.source());
            boolean reciprocal = partner != null && partner.source() == source;
            Cell origin = bodies.get(part).anchor();
            for (Direction direction : axis.directions) {
                // In transit a pair may maintain only its mutual contact.
                if (reciprocal && direction != prior.direction()) continue;
                Cell cursor = origin;
                int length = 0;
                for (int i = 1; i <= RANGE; i++) {
                    cursor = cursor.next(direction);
                    if (terrain.solid(cursor)) break;
                    Integer hit = index.get(cursor);
                    if (hit != null) {
                        int target = links.root(hit);
                        if (target != source && !excluded.contains(target)
                                && (!reciprocal || prior.source() == target)) {
                            contacts.add(new Contact(part, hit));
                            candidates.computeIfAbsent(target, k -> new ArrayList<>())
                                    .add(new Pull(source, direction.opposite()));
                        }
                        break;
                    }
                    length++;
                }
                if (!reciprocal && length > 0) beams.add(new Beam(part, origin, direction, Math.min(VISIBLE, length)));
            }
        });
        Map<Integer, Pull> pulls = new HashMap<>();
        candidates.forEach((id, options) -> {
            var net = options.stream().filter(p -> options.stream()
                    .noneMatch(other -> other.direction() == p.direction().opposite())).toList();
            Pull old = previous.get(id);
            if (old != null && net.stream().map(Pull::direction).distinct().count() > 1) {
                // A perpendicular beam takes over only from an existing pull.
                net = net.stream().filter(p -> p.direction().perpendicular(old.direction())).toList();
            }
            // Several aligned beams on different parts produce one translation.
            if (net.stream().map(Pull::direction).distinct().count() == 1) {
                pulls.put(id, net.stream().min(Comparator.comparingInt(Pull::source)).orElseThrow());
            }
        });
        return new Scan(Map.copyOf(pulls), Set.copyOf(contacts), List.copyOf(beams));
    }
}
