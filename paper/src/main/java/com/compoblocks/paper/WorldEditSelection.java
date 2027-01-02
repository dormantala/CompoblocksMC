package com.compoblocks.paper;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import org.bukkit.entity.Player;

/** Optional dependency. Load only when WorldEdit or FAWE is present. */
final class WorldEditSelection {
    static MarkerArea read(Player player) {
        var session = WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player));
        try {
            var region = session.getSelection(BukkitAdapter.adapt(player.getWorld()));
            var min = region.getMinimumPoint();
            var max = region.getMaximumPoint();
            return new MarkerArea(min.x(), min.z(), max.x(), max.z(),
                    b -> region.contains(BlockVector3.at(b.getX(), b.getY(), b.getZ())));
        } catch (IncompleteRegionException ex) {
            throw new IllegalArgumentException("Выделите область WorldEdit в этом мире или укажите радиус /cb props paste 8.");
        }
    }
}
