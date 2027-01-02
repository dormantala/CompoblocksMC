package com.compoblocks.paper;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.joml.Matrix4f;

/** Four flat strips on the top face, with the short black strip along the field. */
final class MagnetBadge {
    private final boolean horizontal;
    private final List<BlockDisplay> strips = new ArrayList<>();
    private Location previous;
    private float scale;

    MagnetBadge(boolean horizontal) {
        this.horizontal = horizontal;
    }

    private BlockDisplay strip(Location point, Material material) {
        return point.getWorld().spawn(point, BlockDisplay.class, display -> {
            PropView.prepare(display);
            display.setBlock(material.createBlockData());
            display.setTeleportDuration(1);
        });
    }

    void render(Location point, float size) {
        if (strips.isEmpty() || strips.stream().anyMatch(d -> !d.isValid())) {
            remove();
            strips.add(strip(point, Material.BLUE_CONCRETE));
            strips.add(strip(point, Material.RED_CONCRETE));
            strips.add(strip(point, Material.WHITE_CONCRETE));
            strips.add(strip(point, Material.BLACK_CONCRETE));
        } else if (!point.equals(previous)) {
            strips.forEach(d -> d.teleport(point));
        }
        previous = point;
        if (scale == size) return;
        scale = size;
        shape(0, .14f, .14f, .32f, .72f, .002f);
        shape(1, .54f, .14f, .32f, .72f, .002f);
        shape(2, .46f, .14f, .08f, .72f, .002f);
        shape(3, .24f, .45f, .52f, .10f, .016f);
    }

    private void shape(int i, float a, float b, float w, float h, float y) {
        float offset = (1 - scale) / 2;
        strips.get(i).setTransformationMatrix(new Matrix4f().translation(offset, offset, offset)
                .scale(scale).translate(horizontal ? a : b, 1+y, horizontal ? b : a)
                .scale(horizontal ? w : h, .012f, horizontal ? h : w));
    }

    void remove() {
        strips.forEach(BlockDisplay::remove);
        strips.clear();
        scale = 0;
    }
}
