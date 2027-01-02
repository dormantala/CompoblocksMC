package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.joml.Matrix4f;

/** Visual placement aid only. No collision or floor effect. */
final class FloorPreview {
    private final World world;
    private final Cell cell;
    private final Marker marker;
    private BlockDisplay display;

    FloorPreview(World world, Cell cell, Marker marker) {
        this.world = world;
        this.cell = cell;
        this.marker = marker;
    }

    void render() {
        if (!world.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) return;
        if (display != null && display.isValid()) return;
        Location point = new Location(world, cell.x(), cell.y(), cell.z());
        display = world.spawn(point, BlockDisplay.class, d -> {
            PropView.prepare(d);
            boolean gem = marker.type().equals("gem");
            boolean goal = marker.type().endsWith("_goal");
            d.setBlock((gem ? org.bukkit.Material.EMERALD_BLOCK : Templates.icon(marker.type())).createBlockData());
            float width = gem ? .34f : .98f;
            float offset = (1 - width) / 2;
            d.setTransformationMatrix(new Matrix4f().translation(offset, gem ? .32f : .005f, offset)
                    .scale(width, gem || goal ? width : .065f, width));
        });
    }

    void remove() {
        if (display != null) display.remove();
        display = null;
    }
}
