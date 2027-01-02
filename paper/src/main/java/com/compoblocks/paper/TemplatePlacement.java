package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCanBuildEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Read the actual lectern only after Paper has committed the placement. */
final class TemplatePlacement implements Listener {
    private final Plugin plugin;
    private final Palette palette;
    private final Map<World, WorldScene> scenes;
    private final Map<Block, BlockPlaceEvent> pending = new HashMap<>();

    private record Before(Block block, BlockData data, int tick) {}
    private final Map<UUID, Before> before = new HashMap<>();

    TemplatePlacement(Plugin plugin, Palette palette, Map<World, WorldScene> scenes) {
        this.plugin = plugin;
        this.palette = palette;
        this.scenes = scenes;
    }

    private static Cell cell(Block block) {
        return new Cell(block.getX(), block.getY(), block.getZ());
    }

    // Some server integrations report the newly placed LECTERN as the old
    // state. Record the actual target first, without changing build permissions.
    @EventHandler(priority = EventPriority.MONITOR)
    public void click(PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null || event.getItem() == null
                || palette.templates.page(event.getItem()) == null) return;
        remember(event.getPlayer(), clicked.isReplaceable() ? clicked : clicked.getRelative(event.getBlockFace()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void preflight(BlockCanBuildEvent event) {
        if (event.getPlayer() != null && event.getBlockData().getMaterial() == Material.LECTERN
                && event.getBlock().getType() != Material.LECTERN) remember(event.getPlayer(), event.getBlock());
    }

    private void remember(Player player, Block block) {
        UUID id = player.getUniqueId();
        Before value = new Before(block, block.getBlockData().clone(), Bukkit.getCurrentTick());
        before.put(id, value);
        plugin.getServer().getScheduler().runTask(plugin, () -> before.remove(id, value));
    }

    private BlockData original(BlockPlaceEvent event) {
        BlockData reported = event.getBlockReplacedState().getBlockData();
        if (reported.getMaterial() != Material.LECTERN) return reported.clone();
        Before value = before.get(event.getPlayer().getUniqueId());
        if (value != null && value.tick() == Bukkit.getCurrentTick() && value.block().equals(event.getBlockPlaced())) {
            return value.data().clone();
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void validate(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        Block block = event.getBlockPlaced();
        WorldScene scene = scenes.get(block.getWorld());
        Player player = event.getPlayer();
        if (scene != null && scene.occupied(cell(block))) {
            event.setCancelled(true);
            player.sendMessage("Клетка занята блоком Compoblocks или его перемещением.");
            return;
        }
        String page = palette.templates.page(event.getItemInHand());
        if (page == null) return;
        try {
            if (!player.hasPermission(Palette.PERMISSION)) throw new IllegalArgumentException("Нет права на редактор.");
            Marker marker = Marker.parse(page);
            if (!palette.of(player).instant) return;
            if (!marker.playable()) {
                throw new IllegalArgumentException(Templates.title(marker.type()) + " · " + marker.option()
                        + " доступен только в Marker. Для Instant выберите цветной блок во втором ряду палитры.");
            }
            BlockData original = original(event);
            if (original == null) return; // No reliable prior state. Keep the marker.
            Material type = original.getMaterial();
            if ((event.getBlockReplacedState() instanceof TileState && event.getBlockReplacedState().getType() != Material.LECTERN)
                    || type.isSolid() || type == Material.WATER || type == Material.LAVA) {
                throw new IllegalArgumentException("Instant не может заменить " + type + ". Поставьте кафедру в воздух над полом.");
            }
            String problem = scene == null ? null : scene.placementProblem(cell(block), marker.group());
            if (problem != null) throw new IllegalArgumentException(problem);
        } catch (IllegalArgumentException ex) {
            event.setCancelled(true);
            player.sendMessage(ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        pending.remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        Block block = event.getBlockPlaced();
        pending.remove(block);
        String page = palette.templates.page(event.getItemInHand());
        Player player = event.getPlayer();
        if (page == null || !player.hasPermission(Palette.PERMISSION)) return;
        Marker marker = Marker.parse(page);
        boolean instant = palette.of(player).instant && marker.playable();
        BlockData previous = original(event);
        pending.put(block, event);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!pending.remove(block, event) || event.isCancelled() || !event.canBuild()) return;
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                    || !(block.getState() instanceof Lectern tile)) {
                player.sendMessage("Кафедра недоступна на следующем тике. Проверьте место установки.");
                return;
            }
            try {
                finish(player, block, tile, marker, instant, previous);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Ошибка установки " + marker + " в " + block.getLocation(), ex);
                player.sendMessage("Ошибка установки " + marker.type() + ". Подробности в журнале Compoblocks.");
            }
        });
    }

    private void finish(Player player, Block block, Lectern tile, Marker marker, boolean instant, BlockData previous) {
        ItemStack book = tile.getInventory().getItem(0);
        if (book != null && !book.getType().isAir() && !palette.templates.matches(book, marker)) {
            player.sendMessage("В кафедре другая книга. Книга сохранена, установка пропа отменена.");
            return;
        }
        if (instant && previous == null) {
            fill(block, marker);
            player.sendMessage("Нет снимка клетки до установки. Кафедра сохранена для /cb props paste.");
            return;
        }
        if (instant && player.isOnline() && player.hasPermission(Palette.PERMISSION)) {
            WorldScene scene = scenes.computeIfAbsent(block.getWorld(), WorldScene::new);
            Cell at = cell(block);
            String problem = scene.placementProblem(at, marker.group());
            if (problem == null) {
                // Clear the slot before removing the lectern to avoid a book drop.
                BlockData lecternData = block.getBlockData().clone();
                if (book != null) tile.getInventory().clear(0);
                block.setBlockData(previous, false);
                try {
                    scene.add(at, marker);
                } catch (IllegalArgumentException ex) {
                    block.setBlockData(lecternData, false);
                    fill(block, marker);
                    player.sendMessage("Оставлена кафедра Marker. " + ex.getMessage());
                    return;
                }
                if (marker.group() != palette.of(player).group) player.sendMessage("Для Undo и Reset выберите /cb group " + marker.group());
                return;
            }
            player.sendMessage(problem + " Оставлена кафедра Marker.");
        }
        fill(block, marker);
    }

    private void fill(Block block, Marker marker) {
        if (!(block.getState() instanceof Lectern tile)) throw new IllegalStateException("Нет кафедры");
        var inventory = tile.getInventory();
        ItemStack book = inventory.getItem(0);
        if (book == null || book.getType().isAir()) inventory.setItem(0, palette.templates.book(marker));
        var data = (org.bukkit.block.data.type.Lectern) block.getBlockData();
        if (!data.hasBook()) {
            data.setHasBook(true);
            block.setBlockData(data, false);
        }
        if (!(block.getState() instanceof Lectern live)
                || !palette.templates.matches(live.getInventory().getItem(0), marker)
                || !((org.bukkit.block.data.type.Lectern) live.getBlockData()).hasBook()) {
            throw new IllegalStateException("Кафедра не сохранила книгу [prop]");
        }
    }
}
