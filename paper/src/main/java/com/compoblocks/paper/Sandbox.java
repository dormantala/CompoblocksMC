package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.bukkit.plugin.Plugin;

final class Sandbox implements Listener, Runnable {
    private final Map<World, WorldScene> scenes = new HashMap<>();
    private record Focus(UUID world, int number) {}
    private final Map<UUID, Focus> focus = new HashMap<>();
    private final Set<UUID> held = new HashSet<>();
    final Palette palette;
    final MarkerBatches batches;
    private int ticks;

    Sandbox(Plugin plugin) {
        this.palette = new Palette(plugin, this);
        this.batches = new MarkerBatches(plugin, scenes);
    }

    int freeGroup(World world) {
        return scenes.containsKey(world) ? scenes.get(world).freeGroup() : 1;
    }

    void play(Player p, String[] args) {
        UUID id = p.getUniqueId();
        if (args.length == 1) {
            focus.remove(id);
            p.sendMessage("Управление всеми группами. Подойдите к блоку и нажмите W.");
            return;
        }
        if (args.length != 2 || !args[1].matches("[1-9][0-9]{0,9}") || Long.parseLong(args[1]) > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Для выбора группы /cb play <номер>. Для всех групп /cb play.");
        }
        int number = Integer.parseInt(args[1]);
        WorldScene scene = scenes.get(p.getWorld());
        if (scene == null || !scene.hasGroup(number)) throw new IllegalArgumentException("Такой игровой группы в мире нет.");
        focus.put(id, new Focus(p.getWorld().getUID(), number));
        p.sendMessage("Управление группой " + number + ". Вернуться ко всем группам — /cb play.");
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

    void registerPlacement(Plugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new TemplatePlacement(plugin, palette, scenes), plugin);
    }

    void inspect(Player p) {
        Block block = p.getTargetBlockExact(6);
        if (block != null && block.getState() instanceof Lectern tile) {
            var book = tile.getInventory().getItem(0);
            if (book != null && book.getItemMeta() instanceof WritableBookMeta meta && meta.getPageCount() > 0) {
                p.sendMessage(Marker.parse(meta.getPage(1)).page());
                return;
            }
            p.sendMessage("В этой кафедре нет заполненной книги. Возьмите новый шаблон в /cb props.");
            return;
        }
        String page = palette.templates.page(p.getInventory().getItemInMainHand());
        if (page != null) {
            Marker marker = Marker.parse(page);
            p.sendMessage("В руке · " + (palette.of(p).instant ? "Instant" : "Marker")
                    + (marker.playable() ? "" : " · доступен только Marker") + "\n" + marker.page());
            return;
        }
        p.sendMessage("Наведитесь на кафедру с книгой [prop] или возьмите шаблон в основную руку.");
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
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        held.remove(id);
        focus.remove(id);
    }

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
                if (!p.hasPermission("compoblocks.play") || p.getGameMode() == GameMode.SPECTATOR || p.isDead()) continue;
                var input = p.getCurrentInput();
                UUID id = p.getUniqueId();
                if (!input.isForward()) held.remove(id);
                boolean push = input.isForward() && !input.isBackward() && !input.isLeft()
                        && !input.isRight() && !held.contains(id);
                Focus choice = focus.get(id);
                if (choice != null && (!choice.world().equals(world.getUID()) || !scene.hasGroup(choice.number()))) {
                    focus.remove(id);
                    choice = null;
                }
                if (scene.approach(p, choice == null ? 0 : choice.number(), push)) held.add(id);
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
