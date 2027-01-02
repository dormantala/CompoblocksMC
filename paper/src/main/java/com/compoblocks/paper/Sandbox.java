package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class Sandbox implements Listener, Runnable {
    private final Map<World, WorldScene> scenes = new HashMap<>();
    private final Set<UUID> held = new HashSet<>();
    private final Plugin plugin;
    private final NamespacedKey pending;
    final Palette palette;
    private int ticks;

    Sandbox(Plugin plugin) {
        this.plugin = plugin;
        this.pending = new NamespacedKey(plugin, "pending");
        this.palette = new Palette(plugin, this);
    }

    int freeGroup(World world) {
        return scenes.containsKey(world) ? scenes.get(world).freeGroup() : 1;
    }

    void fields(Player p, boolean enabled) {
        int group = palette.of(p).group;
        scenes.computeIfAbsent(p.getWorld(), WorldScene::new).fields(group, enabled);
        p.sendMessage("Группа " + group + (enabled ? " · магниты включены" : " · магниты отключены для расстановки"));
    }

    void control(Player p, String action) {
        WorldScene scene = scenes.get(p.getWorld());
        int group = palette.of(p).group;
        if (scene == null) {
            p.sendMessage("В этом мире нет тестовых блоков.");
        } else if (action.equals("clear")) {
            p.sendMessage(scene.remove(group) ? "Убраны тестовые блоки группы " + group : "Группа пуста.");
            if (scene.empty()) scenes.remove(p.getWorld());
        } else {
            p.sendMessage(scene.restore(group, action.equals("undo")));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void validate(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        Block block = event.getBlockPlaced();
        WorldScene scene = scenes.get(block.getWorld());
        if (scene != null && scene.occupied(cell(block))) {
            event.setCancelled(true);
            return;
        }
        String page = palette.templates.page(event.getItemInHand());
        if (page == null) return;
        Player p = event.getPlayer();
        try {
            if (!p.hasPermission(Palette.PERMISSION)) throw new IllegalArgumentException("Нет права на редактор.");
            Marker marker = Marker.parse(page);
            if (palette.of(p).instant && (!event.getBlockReplacedState().getType().isAir()
                    || !marker.playable() || scene != null && !scene.available(cell(block), marker.group()))) {
                throw new IllegalArgumentException("Instant требует обычный блок или магнит, свободную клетку и группу в покое.");
            }
        } catch (IllegalArgumentException ex) {
            event.setCancelled(true);
            p.sendMessage(ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        String page = palette.templates.page(event.getItemInHand());
        if (page == null || !(event.getBlockPlaced().getState() instanceof Lectern tile)) return;
        Player p = event.getPlayer();
        if (!p.hasPermission(Palette.PERMISSION)) return;
        Marker marker = Marker.parse(page);
        boolean instant = palette.of(p).instant && marker.playable();
        String token = UUID.randomUUID().toString();
        tile.getPersistentDataContainer().set(pending, PersistentDataType.STRING, token);
        if (!tile.update(false, false)) return;
        Block block = tile.getBlock();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (event.isCancelled() || !event.canBuild() || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                    || !(block.getState() instanceof Lectern current)
                    || !token.equals(current.getPersistentDataContainer().get(pending, PersistentDataType.STRING))
                    || !current.getInventory().isEmpty()) return;
            if (instant && p.isOnline() && p.hasPermission(Palette.PERMISSION)) {
                WorldScene scene = scenes.computeIfAbsent(block.getWorld(), WorldScene::new);
                Cell c = cell(block);
                if (scene.available(c, marker.group())) {
                    block.setType(Material.AIR, false);
                    try {
                        scene.add(c, marker);
                        if (marker.group() != palette.of(p).group) p.sendMessage("Для управления /cb group " + marker.group());
                        return;
                    } catch (IllegalArgumentException ex) {
                        current.update(true, false);
                        p.sendMessage("Не удалось добавить блок. " + ex.getMessage());
                    }
                }
                p.sendMessage("Клетка или группа занята. Оставлена кафедра.");
            }
            current.getPersistentDataContainer().remove(pending);
            var data = (org.bukkit.block.data.type.Lectern) current.getBlockData();
            data.setHasBook(true);
            current.setBlockData(data);
            current.getSnapshotInventory().setItem(0, Templates.book(marker));
            current.update(false, false);
        });
    }

    private Cell cell(Block block) { return new Cell(block.getX(), block.getY(), block.getZ()); }

    void inspect(Player p) {
        Block block = p.getTargetBlockExact(6);
        if (block != null && block.getState() instanceof Lectern tile) {
            var book = tile.getInventory().getItem(0);
            if (book != null && book.getItemMeta() instanceof WritableBookMeta meta && meta.getPageCount() > 0) {
                p.sendMessage(Marker.parse(meta.getPage(1)).page());
                return;
            }
        }
        p.sendMessage("Наведитесь на кафедру с книгой [prop].");
    }

    @EventHandler(ignoreCancelled = true)
    public void teleport(EntityTeleportEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Shulker
                && event.getEntity().getScoreboardTags().contains(PropView.TAG)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (event.getEntity().getScoreboardTags().contains(PropView.TAG)) event.setCancelled(true);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { held.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(WorldUnloadEvent event) {
        WorldScene scene = scenes.remove(event.getWorld());
        if (scene != null) scene.close();
    }

    public void run() {
        boolean refresh = ++ticks % 5 == 0;
        scenes.forEach((world, scene) -> {
            scene.tick(refresh);
            for (Player p : world.getPlayers()) {
                if (!p.hasPermission(Palette.PERMISSION) || p.getGameMode() == GameMode.SPECTATOR || p.isDead()) continue;
                var input = p.getCurrentInput();
                UUID id = p.getUniqueId();
                if (!input.isForward()) held.remove(id);
                boolean push = input.isForward() && !input.isBackward() && !input.isLeft()
                        && !input.isRight() && !held.contains(id);
                if (scene.approach(p, palette.of(p).group, push)) held.add(id);
            }
            scene.render();
        });
    }

    void close() {
        palette.close();
        scenes.values().forEach(WorldScene::close);
        scenes.clear();
    }
}
