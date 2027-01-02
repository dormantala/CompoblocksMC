package com.compoblocks.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;

record MarkerArea(int minX, int minZ, int maxX, int maxZ, Predicate<Block> inside) {
    static MarkerArea of(Player player, String radius) {
        if (radius == null) {
            var plugins = player.getServer().getPluginManager();
            if (!plugins.isPluginEnabled("WorldEdit") && !plugins.isPluginEnabled("FastAsyncWorldEdit")) {
                throw new IllegalArgumentException("WorldEdit не найден. Укажите радиус, например /cb props paste 8.");
            }
            try {
                return WorldEditSelection.read(player);
            } catch (LinkageError incompatible) {
                throw new IllegalArgumentException("Несовместимый API WorldEdit. Доступно /cb props paste 8.");
            }
        }
        if (!radius.matches("[0-9]{1,2}") || Integer.parseInt(radius) < 1 || Integer.parseInt(radius) > 32) {
            throw new IllegalArgumentException("Укажите радиус от 1 до 32.");
        }
        int r = Integer.parseInt(radius);
        var center = player.getLocation();
        int x = center.getBlockX(), z = center.getBlockZ();
        return new MarkerArea(x-r,z-r,x+r,z+r, b -> b.getY() == center.getBlockY()
                && Math.abs(b.getX()-x) <= r && Math.abs(b.getZ()-z) <= r);
    }

    List<Lectern> lecterns(World world) {
        int left = minX >> 4, right = maxX >> 4, top = minZ >> 4, bottom = maxZ >> 4;
        if ((long)(right-left+1)*(bottom-top+1) > 256) {
            throw new IllegalArgumentException("Выделение больше 256 чанков. Уменьшите область.");
        }
        var result = new ArrayList<Lectern>();
        for (int x = left; x <= right; x++) {
            for (int z = top; z <= bottom; z++) {
                if (!world.isChunkLoaded(x,z)) throw new IllegalArgumentException("Чанк " + x + ", " + z + " не загружен.");
                var tiles = world.getChunkAt(x,z).getTileEntities(b -> b.getType() == Material.LECTERN && inside.test(b), true);
                for (var tile : tiles) if (tile instanceof Lectern lectern) result.add(lectern);
            }
        }
        return result;
    }
}
