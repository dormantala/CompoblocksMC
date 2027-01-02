package com.compoblocks.paper;

import com.compoblocks.core.editor.*;
import com.compoblocks.core.grid.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

final class WorldScene {
    private final World world;
    private final Map<Integer, Group> groups = new TreeMap<>();

    WorldScene(World world) { this.world = world; }

    private boolean loaded(Cell c) { return world.isChunkLoaded(c.x() >> 4, c.z() >> 4); }

    private final class Group implements TerrainView {
        final Workshop board = new Workshop(this);
        final MagnetEffects effects = new MagnetEffects(world);
        final ContactEffects contacts = new ContactEffects(world);
        final Map<Integer, PropView> views = new HashMap<>();
        final Map<Integer, Double> highlights = new HashMap<>();

        public boolean solid(Cell c) {
            if (!loaded(c) || c.y() >= world.getMaxHeight()) return true;
            if (c.y() < world.getMinHeight()) return false;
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
            effects.close();
            contacts.close();
        }

        void tick(boolean refresh) {
            highlights.clear();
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
            effects.render(board);
            contacts.render(board);
            views.entrySet().removeIf(entry -> {
                if (board.bodies().containsKey(entry.getKey())) return false;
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
                views.computeIfAbsent(id, k -> new PropView(world, board.marker(k)))
                        .render(c, board.target(c), board.progress(), board.wet(id), highlights.getOrDefault(id, 0.0));
            });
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
        if (g.board.moving()) return "Группа " + number + " ещё движется. Дождитесь остановки.";
        if (!g.board.canAdd(c)) return "Эта клетка группы " + number + " зарезервирована для Reset.";
        return null;
    }

    void add(Cell c, Marker marker) {
        groups.computeIfAbsent(marker.group(), n -> new Group()).board.add(c, marker);
    }

    void fields(int number, boolean enabled) {
        groups.computeIfAbsent(number, n -> new Group()).board.fields(enabled);
    }

    boolean remove(int number) {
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
            g.close();
            return (undo ? "Ход отменён. " : "Исходные позиции восстановлены. ") + "Группа " + number;
        } catch (IllegalArgumentException ex) {
            return "Позиция занята или не загружена. История сохранена. " + ex.getMessage();
        }
    }

    void tick(boolean refresh) { groups.values().forEach(g -> g.tick(refresh)); }
    void render() { groups.values().forEach(Group::render); }
    void close() { groups.values().forEach(Group::close); }
    boolean empty() { return groups.isEmpty(); }

    boolean approach(Player player, int number, boolean push) {
        Group g = groups.get(number);
        if (g == null || g.board.moving()) return false;
        Location pos = player.getLocation();
        int id = -1;
        Contact closest = null;
        for (var entry : g.board.bodies().entrySet()) {
            Cell c = entry.getValue().cells().getFirst();
            var face = Contact.facing(c, pos.getX(), pos.getY(), pos.getZ(), pos.getYaw()).orElse(null);
            if (face != null && (closest == null || face.gap() < closest.gap())) {
                closest = face;
                id = entry.getKey();
            }
        }
        if (closest == null || !g.board.canPush(id, closest.direction())) return false;
        Cell cell = g.board.bodies().get(id).cells().getFirst();
        Cell behind = cell.next(closest.direction().opposite());
        if (g.solid(behind) || g.board.occupied(behind)) return false;
        if (!push || !closest.touching() || !g.board.push(id, closest.direction())) {
            g.highlights.merge(id, Math.max(0, 1 - closest.gap() / 1.5), Math::max);
            return false;
        }
        g.highlights.clear();
        g.views.computeIfAbsent(id, k -> new PropView(world, g.board.marker(k))).launch();
        sound(cell, switch (g.board.marker(id).type()) {
            case "purple" -> "block.amethyst_block.hit";
            case "magenta" -> "block.slime_block.hit";
            default -> "block.stone.hit";
        }, 1.25f);
        return true;
    }
}
