package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;

final class Palette implements Listener {
    static final String PERMISSION = "compoblocks.editor";
    static final List<String> TYPES = List.of("cyan_block", "orange_block", "magenta_block", "purple_block",
            "cyan_goal", "orange_goal", "magenta_goal", "purple_goal",
            "arrow", "pulse_arrow", "magnet_tile", "catcher", "gem");
    private static final List<Integer> SLOTS = List.of(10,12,14,16,19,21,23,25,28,30,32,34,40);
    private static final List<String> OPTIONS = List.of("default","horizontal","vertical","rotator");
    private static final List<String> LABELS = List.of("Default","Magnet Horizontal","Magnet Vertical","Rotator");
    static final class Settings {
        int group = 1;
        boolean instant;
        String last = "default";
    }

    private static final class Menu implements InventoryHolder {
        final Inventory inventory = Bukkit.createInventory(this, 54, Component.text("Compoblocks · Object Palette"));
        String selected;
        public Inventory getInventory() { return inventory; }
    }

    final Templates templates;
    private final Plugin plugin;
    private final Sandbox sandbox;
    private final Map<UUID, Settings> settings = new HashMap<>();

    Palette(Plugin plugin, Sandbox sandbox) {
        this.plugin = plugin;
        this.sandbox = sandbox;
        templates = new Templates(plugin);
    }

    Settings of(Player player) {
        return settings.computeIfAbsent(player.getUniqueId(), ignored -> new Settings());
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { settings.remove(event.getPlayer().getUniqueId()); }

    void open(Player player) {
        Menu menu = new Menu();
        draw(menu, of(player));
        player.openInventory(menu.inventory);
    }

    private void draw(Menu menu, Settings settings) {
        Inventory inv = menu.inventory;
        var filler = Templates.item(Material.BLACK_STAINED_GLASS_PANE, "", 0);
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);
        String mode = settings.instant ? "Instant" : "Marker";
        inv.setItem(4, Templates.item(Material.BOOK, "Группа " + settings.group + " · " + mode, 0xffdd66,
                "ЛКМ — 1 кафедра, Shift + ЛКМ — 64", "Instant · обычные блоки и магниты."));
        inv.setItem(53, Templates.item(Material.BARRIER, "Закрыть", 0xff6666));
        if (menu.selected != null) {
            String type = menu.selected;
            for (int i = 0; i < 4; i++) {
                inv.setItem(SLOTS.get(i), Templates.item(i == 0 ? Templates.icon(type)
                        : i == 3 ? Material.COMPASS : Material.LODESTONE,
                        Templates.title(type) + " · " + LABELS.get(i), Templates.color(type),
                        i < 3 ? "Marker / Instant" : "Пока только Marker", "ЛКМ или ПКМ — выдать, Shift — 64"));
            }
            inv.setItem(31, Templates.item(Material.GRAY_STAINED_GLASS_PANE, "Mirror · недоступно", 0xaaaaaa));
            inv.setItem(45, Templates.item(Material.RED_BED, "Назад", 0xffffff));
            return;
        }
        for (int i = 0; i < TYPES.size(); i++) {
            String type = TYPES.get(i);
            inv.setItem(SLOTS.get(i), Templates.item(Templates.icon(type), Templates.title(type),
                    Templates.color(type), i < 4 ? "ПКМ — модификатор, Shift + ПКМ — повторить" : "Пока только Marker"));
        }
        inv.setItem(45, Templates.item(settings.instant ? Material.BLAZE_POWDER : Material.LECTERN,
                mode + " · переключить режим", 0xffdd66));
        inv.setItem(47, Templates.item(Material.RED_DYE, "−1 · Shift −10", 0xff8888));
        inv.setItem(48, Templates.item(Material.PAPER, "Группа " + settings.group, 0xffffff, "/cb group <номер>"));
        inv.setItem(49, Templates.item(Material.LIME_DYE, "+1 · Shift +10", 0x88ff88));
        inv.setItem(51, Templates.item(Material.SPYGLASS, "Первая свободная группа Instant", 0x77ffff));
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    private void issue(Player p, Marker marker, int count) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && p.hasPermission(PERMISSION)) templates.give(p, marker, count);
        });
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission(PERMISSION)
                || !Set.of(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT,
                           ClickType.SHIFT_RIGHT).contains(e.getClick())) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        Settings s = of(p);
        int index = SLOTS.indexOf(slot);
        int count = e.isShiftClick() ? 64 : 1;
        if (slot == 53) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.getOpenInventory().getTopInventory() == menu.inventory) p.closeInventory();
            });
            return;
        }
        if (menu.selected != null) {
            if (slot == 31) {
                p.sendMessage("Mirror пока в разработке.");
                return;
            }
            if (slot == 45) menu.selected = null;
            else if (index >= 0 && index < 4) {
                s.last = OPTIONS.get(index);
                issue(p, new Marker(menu.selected, s.group, s.last), count);
                menu.selected = null;
            }
        } else if (index >= 0) {
            String type = TYPES.get(index);
            if (e.isLeftClick()) issue(p, new Marker(type, s.group, "default"), count);
            else if (index < 4 && e.isShiftClick()) issue(p, new Marker(type, s.group, s.last), 1);
            else if (index < 4) menu.selected = type;
        } else switch (slot) {
            case 45 -> s.instant = !s.instant;
            case 47 -> s.group = Math.max(1, s.group - (e.isShiftClick() ? 10 : 1));
            case 49 -> s.group = (int) Math.min(Integer.MAX_VALUE, s.group + (e.isShiftClick() ? 10L : 1L));
            case 51 -> s.group = sandbox.freeGroup(p.getWorld());
        }
        draw(menu, s);
    }

    void close() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        }
    }
}
