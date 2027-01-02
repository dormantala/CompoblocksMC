package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import java.util.*;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class Templates {
    private final NamespacedKey key;
    private final Plugin plugin;
    private boolean warned;

    Templates(Plugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "template");
    }

    static int color(String type) {
        return switch (type.split("_")[0]) {
            case "orange" -> 0xff932d;
            case "magenta", "arrow" -> 0xf061df;
            case "purple", "pulse" -> 0xa579ff;
            case "cyan", "magnet" -> 0x43efed;
            case "gem" -> 0x53ff90;
            default -> 0xffde62;
        };
    }

    static String title(String type) {
        if (Marker.BLOCKS.contains(type)) return type;
        return Arrays.stream(type.split("_")).map(s -> Character.toUpperCase(s.charAt(0)) + s.substring(1))
                .collect(Collectors.joining(" "));
    }

    static Material icon(String type) {
        return switch (type) {
            case "arrow" -> Material.MAGENTA_GLAZED_TERRACOTTA;
            case "pulse_arrow" -> Material.PURPLE_GLAZED_TERRACOTTA;
            case "magnet_tile" -> Material.LODESTONE;
            case "gem" -> Material.EMERALD;
            case "catcher" -> Material.IRON_TRAPDOOR;
            default -> Material.valueOf(type.toUpperCase(Locale.ROOT).replace("_GOAL", "_STAINED_GLASS")
                    .replace("_BLOCK", "_CONCRETE_POWDER"));
        };
    }

    static ItemStack item(Material material, String name, int rgb, String... hints) {
        var item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.displayName(Component.text(name, TextColor.color(rgb)).decoration(TextDecoration.ITALIC, false));
        meta.lore(Arrays.stream(hints).map(s -> (Component) Component.text(s, TextColor.color(0xdddddd))
                .decoration(TextDecoration.ITALIC, false)).toList());
        meta.setEnchantmentGlintOverride(!name.isEmpty());
        item.setItemMeta(meta);
        return item;
    }

    void give(Player player, Marker marker, int count) {
        var inventory = player.getInventory();
        var stack = item(Material.LECTERN, title(marker.type()), color(marker.type()),
                "Группа " + marker.group() + " · " + marker.option(),
                marker.playable() ? "Установите кафедру в режиме Marker или Instant." : "Только Marker в этой сборке.");
        var meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, marker.page());
        stack.setItemMeta(meta);
        // Embed the book before handing out the item. The original template also
        // survives servers that strip block entity data during placement.
        try {
            if (stack.getItemMeta() instanceof BlockStateMeta state && state.getBlockState() instanceof Lectern tile) {
                tile.getSnapshotInventory().setItem(0, book(marker));
                state.setBlockState(tile);
                stack.setItemMeta(state);
            }
        } catch (RuntimeException ex) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Не удалось вложить книгу в предмет. Заполню кафедру после установки.", ex);
            }
        }
        if (!marker.page().equals(page(stack))) {
            player.sendMessage("Не удалось сохранить данные шаблона. Кафедра не выдана.");
            return;
        }
        // Inventory clicks can be rolled back by the client. Only write once
        // the transaction is complete, and never leave a partial stack behind.
        int capacity = 0;
        int maximum = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize());
        for (ItemStack existing : inventory.getStorageContents()) {
            if (existing == null || existing.getType().isAir()) capacity += maximum;
            else if (existing.isSimilar(stack)) capacity += Math.max(0, maximum - existing.getAmount());
        }
        if (capacity < count) {
            player.sendMessage("Недостаточно места для " + count + " кафедр. Освободите слот.");
            return;
        }
        stack.setAmount(count);
        inventory.addItem(stack);
        player.updateInventory();
        player.sendActionBar(Component.text(marker.type() + " · " + marker.option()
                + " · группа " + marker.group() + " ×" + count, TextColor.color(color(marker.type()))));
    }

    String page(ItemStack item) {
        if (item.getType() != Material.LECTERN || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    boolean matches(ItemStack book, Marker marker) {
        if (book == null || book.getType() != Material.WRITABLE_BOOK
                || !(book.getItemMeta() instanceof WritableBookMeta meta)) return false;
        return meta.getPageCount() == 1 && marker.page().equals(meta.getPage(1))
                && marker.page().equals(meta.getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    ItemStack book(Marker marker) {
        var item = new ItemStack(Material.WRITABLE_BOOK);
        var meta = (WritableBookMeta) item.getItemMeta();
        meta.addPage(marker.page());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, marker.page());
        item.setItemMeta(meta);
        return item;
    }
}
