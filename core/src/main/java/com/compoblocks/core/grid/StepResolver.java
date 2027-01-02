package com.compoblocks.core.grid;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Plans simultaneous translations without changing the source snapshot. */
public final class StepResolver {
    private StepResolver() {}

    /** Single-cell API. Stationary includes both walls and idle blocks. */
    public static StepResult resolve(Set<Cell> stationary, Map<Cell, Direction> intents) {
        Map<Cell, Cell> targets = new LinkedHashMap<>();
        Map<Cell, Cell> owners = new HashMap<>();
        intents.forEach((from, direction) -> {
            if (stationary.contains(from)) {
                throw new IllegalArgumentException("Stationary source " + from);
            }
            targets.put(from, from.next(direction));
            owners.put(from, from);
        });
        return resolve(stationary::contains, targets, owners);
    }

    /** Each moving assembly is represented by one anchor in the dependency graph. */
    static StepResult resolve(Predicate<Cell> stationary, Map<Cell, Cell> targets,
                              Map<Cell, Cell> owners) {
        Map<Cell, Set<Cell>> followers = new HashMap<>();
        Set<Cell> blocked = new HashSet<>();
        for (var entry : targets.entrySet()) {
            Cell from = entry.getKey();
            Cell to = entry.getValue();
            Cell owner = owners.get(from);
            Cell ahead = targets.get(to);
            if (ahead == null) {
                if (stationary.test(to)) blocked.add(owner);
            } else if (!owner.equals(owners.get(to))) {
                if (sameDirection(from, to, ahead)) {
                    followers.computeIfAbsent(owners.get(to), ignored -> new HashSet<>()).add(owner);
                } else {
                    // A right-angle departure would clip the incoming model.
                    blocked.add(owner);
                }
            }
        }
        propagate(blocked, followers);

        // A rigid body pinned against a wall cannot compete for an empty cell.
        Map<Cell, Cell> firstClaim = new HashMap<>();
        Set<Cell> conflicts = new HashSet<>();
        Set<Cell> phantoms = new HashSet<>();
        targets.forEach((from, to) -> {
            Cell owner = owners.get(from);
            if (blocked.contains(owner) || targets.containsKey(to)) return;
            Cell first = firstClaim.putIfAbsent(to, owner);
            if (first != null) {
                conflicts.add(first);
                conflicts.add(owner);
                phantoms.add(to);
            }
        });
        propagate(conflicts, followers);
        blocked.addAll(conflicts);
        Map<Cell, Cell> moves = new HashMap<>();
        targets.forEach((from, to) -> {
            if (!blocked.contains(owners.get(from))) moves.put(from, to);
        });
        return new StepResult(moves, phantoms);
    }

    private static boolean sameDirection(Cell from, Cell to, Cell ahead) {
        return to.x() - from.x() == ahead.x() - to.x()
                && to.y() - from.y() == ahead.y() - to.y()
                && to.z() - from.z() == ahead.z() - to.z();
    }

    private static void propagate(Set<Cell> stopped, Map<Cell, Set<Cell>> followers) {
        var queue = new ArrayDeque<>(stopped);
        while (!queue.isEmpty()) {
            for (Cell follower : followers.getOrDefault(queue.remove(), Set.of())) {
                if (stopped.add(follower)) queue.add(follower);
            }
        }
    }
}
