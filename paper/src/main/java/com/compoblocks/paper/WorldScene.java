package com.compoblocks.paper;

import com.compoblocks.core.editor.*;
import com.compoblocks.core.grid.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

final class WorldScene {
    private static final int RETURN_TICKS = 6;
    private final World world;
    private Map<Cell, Integer> staging = Map.of();
    private final Map<Integer, Group> groups = new TreeMap<>();

    WorldScene(World world) { this.world = world; }

    private boolean loaded(Cell c) { return world.isChunkLoaded(c.x() >> 4, c.z() >> 4); }

    private final class Group implements TerrainView {
        final Workshop board = new Workshop(this);
        UUID batch;
        final Map<Cell, FloorPreview> previews = new HashMap<>();
        final MagnetEffects effects = new MagnetEffects(world);
        final ContactEffects contacts = new ContactEffects(world);
        final Map<Integer, PropView> views = new HashMap<>();
        final Map<Integer, Double> highlights = new HashMap<>();

        final Map<Integer, Location> starts = new HashMap<>();
        final Map<Integer, Location> lost = new HashMap<>();
        int elapsed = RETURN_TICKS;

        boolean returning() { return elapsed < RETURN_TICKS; }

        void rewind() {
            effects.close();
            highlights.clear();
            starts.clear();
            board.bodies().forEach((id, body) -> {
                PropView view = views.get(id);
                if (view != null) view.resetHighlight();
                Location last = view != null ? view.position() : lost.get(id);
                Cell cell = body.cells().getFirst();
                if (last == null || !world.isChunkLoaded(last.getBlockX() >> 4, last.getBlockZ() >> 4)) return;
                if (last.getX() != cell.x() || last.getY() != cell.y() || last.getZ() != cell.z()) {
                    starts.put(id, last.clone());
                }
            });
            elapsed = starts.isEmpty() ? RETURN_TICKS : 0;
        }

        public boolean solid(Cell c) {
            if (!loaded(c) || c.y() >= world.getMaxHeight()) return true;
            if (c.y() < world.getMinHeight()) return false;
            Integer pending = staging.get(c);
            if (pending != null && groups.get(pending) != this) return true;
            for (Group other : groups.values()) {
                if (other != this && other.board.occupied(c)) return true;
            }
            return world.getBlockAt(c.x(), c.y(), c.z()).getType().isSolid();
        }

        public boolean water(Cell c) {
            return loaded(c) && c.y() >= world.getMinHeight() && c.y() < world.getMaxHeight()
                    && world.getBlockAt(c.x(), c.y(), c.z()).getType() == Material.WATER;
        }

        void close() {
            views.values().forEach(PropView::remove);
            views.clear();
            previews.values().forEach(FloorPreview::remove);
            effects.close();
            contacts.close();
        }

        void tick(boolean refresh) {
            highlights.clear();
            if (returning()) {
                elapsed++;
                if (!returning()) starts.clear();
                return;
            }
            if (!board.moving()) {
                board.tick();
                if (refresh) board.refresh();
                return;
            }
            var before = board.bodies();
            board.tick();
            var heard = new HashSet<Boolean>();
            board.bodies().forEach((id, body) -> {
                Cell cell = body.cells().getFirst();
                if (!body.equals(before.get(id)) && cell.equals(board.target(cell)) && heard.add(board.wet(id))) {
                    sound(body.cells().getFirst(), board.wet(id) ? "entity.generic.splash" : "block.stone.step", 0.85f);
                }
            });
        }

        void render() {
            previews.values().forEach(FloorPreview::render);
            double fraction = (double) elapsed / RETURN_TICKS;
            double eased = fraction * fraction * (3 - 2 * fraction);
            if (!returning()) effects.render(board);
            views.entrySet().removeIf(entry -> {
                if (board.bodies().containsKey(entry.getKey())) return false;
                Location last = entry.getValue().position();
                if (last != null) lost.put(entry.getKey(), last.clone());
                entry.getValue().remove();
                return true;
            });
            board.bodies().forEach((id, body) -> {
                Cell c = body.cells().getFirst();
                if (!loaded(c) || c.y() < world.getMinHeight() || !loaded(board.target(c))) {
                    PropView old = views.remove(id);
                    if (old != null) old.remove();
                    return;
                }
                lost.remove(id);
                views.computeIfAbsent(id, k -> new PropView(world, board.marker(k)))
                        .render(c, board.target(c), board.progress(), board.wet(id),
                                highlights.getOrDefault(id, 0.0), starts.get(id), eased);
            });
            contacts.render(board, views, returning());
        }
    }

    private void sound(Cell c, String key, float pitch) {
        if (loaded(c)) world.playSound(new Location(world, c.x()+0.5, c.y()+0.5, c.z()+0.5),
                "minecraft:" + key, 0.75f, pitch);
    }

    int freeGroup() {
        int n = 1;
        while (groups.containsKey(n)) n++;
        return n;
    }

    boolean occupied(Cell c) { return groups.values().stream().anyMatch(g -> g.board.occupied(c)); }

    String placementProblem(Cell c, int number) {
        if (occupied(c)) return "Клетка занята блоком или его перемещением.";
        Group g = groups.get(number);
        if (g == null) return null;
        if (g.batch != null) return "Группа создана через paste. Используйте другую группу или /cb props restore.";
        if (g.returning() || g.board.moving()) return "Группа " + number + " ещё движется. Дождитесь остановки.";
        if (!g.board.canAdd(c)) return "Эта клетка группы " + number + " зарезервирована для Reset.";
        return null;
    }

    void add(Cell c, Marker marker) {
        groups.computeIfAbsent(marker.group(), n -> new Group()).board.add(c, marker);
    }

    void fields(int number, boolean enabled) {
        Group group = groups.computeIfAbsent(number, n -> new Group());
        if (group.returning()) throw new IllegalArgumentException("Дождитесь возврата блоков.");
        group.board.fields(enabled);
    }

    void checkLayout(Map<Cell, Marker> layout) {
        for (var entry : layout.entrySet()) {
            int number = entry.getValue().group();
            Group group = groups.get(number);
            if (group != null && (group.batch != null || !group.board.empty())) {
                throw new IllegalArgumentException("Группа " + number + " уже используется. Восстановите её или выберите другой номер в книгах.");
            }
            if (occupied(entry.getKey())) throw new IllegalArgumentException("Клетка занята " + entry.getKey());
        }
    }

    void paste(UUID owner, Map<Cell, Marker> layout) {
        checkLayout(layout);
        Map<Integer, Map<Cell, Marker>> parts = new TreeMap<>();
        Map<Cell, Integer> reserved = new HashMap<>();
        try {
            layout.forEach((cell, marker) -> {
                Group group = groups.computeIfAbsent(marker.group(), n -> new Group());
                group.batch = owner;
                if (Marker.BLOCKS.contains(marker.type())) {
                    // Rotator keeps the normal colour physics until rotation is implemented.
                    Marker physical = marker.playable() ? marker : new Marker(marker.type(), marker.group(), "default");
                    parts.computeIfAbsent(marker.group(), n -> new LinkedHashMap<>()).put(cell, physical);
                    reserved.put(cell, marker.group());
                } else {
                    group.previews.put(cell, new FloorPreview(world, cell, marker));
                }
            });
            staging = reserved;
            parts.forEach((number, cells) -> groups.get(number).board.addAll(cells));
        } catch (RuntimeException ex) {
            endBatch(owner);
            throw ex;
        } finally {
            staging = Map.of();
        }
    }

    boolean foreignOccupant(UUID owner, Cell cell) {
        return groups.values().stream().anyMatch(g -> !owner.equals(g.batch)
                && (g.board.occupied(cell) || g.previews.containsKey(cell)));
    }

    void endBatch(UUID owner) {
        groups.values().removeIf(g -> {
            if (!owner.equals(g.batch)) return false;
            g.close();
            return true;
        });
    }

    boolean remove(int number) {
        if (groups.containsKey(number) && groups.get(number).batch != null) {
            throw new IllegalArgumentException("Это группа paste. Автор может вернуть кафедры через /cb props restore.");
        }
        Group g = groups.remove(number);
        if (g == null) return false;
        g.close();
        return true;
    }

    String restore(int number, boolean undo) {
        Group g = groups.get(number);
        if (g == null) return "В этой группе нет тестовых блоков.";
        try {
            if (!g.board.restore(undo)) return "Нет ходов для отмены.";
            g.rewind();
            return (undo ? "Ход отменён. " : "Исходные позиции восстановлены. ") + "Группа " + number;
        } catch (IllegalArgumentException ex) {
            return "Позиция занята или не загружена. История сохранена. " + ex.getMessage();
        }
    }

    void tick(boolean refresh) { groups.values().forEach(g -> g.tick(refresh)); }
    void render() { groups.values().forEach(Group::render); }
    void close() { groups.values().forEach(Group::close); }
    boolean empty() { return groups.isEmpty(); }

    boolean hasGroup(int number) {
        Group g = groups.get(number);
        return g != null && !g.board.empty();
    }

    private record Candidate(Group group, int id, Contact face) {}

    boolean approach(Player player, int focus, boolean push) {
        Location pos = player.getLocation();
        Candidate candidate = null;
        for (var entry : groups.entrySet()) {
            Group group = entry.getValue();
            for (var body : group.board.bodies().entrySet()) {
                Cell c = body.getValue().cells().getFirst();
                if (Math.abs(c.x() + .5 - pos.getX()) > 2.31 || Math.abs(c.z() + .5 - pos.getZ()) > 2.31) continue;
                Contact face = Contact.facing(c, pos.getX(), pos.getY(), pos.getZ(), pos.getYaw()).orElse(null);
                if (face != null && (candidate == null || face.gap() < candidate.face().gap())) {
                    candidate = new Candidate(group, body.getKey(), face);
                }
            }
        }
        if (candidate == null) return false;
        Group g = candidate.group();
        int id = candidate.id();
        Contact closest = candidate.face();
        if ((focus != 0 && groups.get(focus) != g) || g.returning() || !g.board.canPush(id, closest.direction())) return false;
        Cell cell = g.board.bodies().get(id).cells().getFirst();
        Cell behind = cell.next(closest.direction().opposite());
        if (g.solid(behind) || g.board.occupied(behind)) return false;
        if (!push || !closest.touching() || !g.board.push(id, closest.direction())) {
            g.highlights.merge(id, Math.clamp((1.5 - closest.gap()) / 1.28, 0, 1), Math::max);
            return false;
        }
        g.highlights.clear();
        g.views.computeIfAbsent(id, k -> new PropView(world, g.board.marker(k))).launch();
        Material voice = switch (g.board.marker(id).type()) {
            case "purple_block" -> Material.SHROOMLIGHT;
            case "magenta_block" -> Material.CRIMSON_FUNGUS;
            default -> Material.STONE;
        };
        world.playSound(new Location(world, cell.x()+.5, cell.y()+.5, cell.z()+.5),
                voice.createBlockData().getSoundGroup().getHitSound(), .75f, voice == Material.STONE ? 1.25f : 1f);
        return true;
    }
}
