package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;

final class PropView {
    static final String TAG = "compoblocks.preview";
    private final World world;
    private final Marker marker;
    private final MagnetBadge badge;
    private BlockDisplay display;
    private Interaction interaction;
    private Shulker support;
    private Location previous;
    private int flash;
    private int retry;
    private double scale = 1;
    private int glow = -1;

    PropView(World world, Marker marker) {
        this.world = world;
        this.marker = marker;
        badge = switch (marker.option()) {
            case "horizontal", "vertical" -> new MagnetBadge(marker.option().equals("horizontal"));
            default -> null;
        };
    }

    static void prepare(Entity entity) {
        entity.addScoreboardTag(TAG);
        entity.setPersistent(false);
        entity.setGravity(false);
        entity.setSilent(true);
        entity.setInvulnerable(true);
    }

    void launch() {
        flash = 5;
        detach();
    }

    private void detach() {
        if (support != null) support.remove();
        if (interaction != null) interaction.remove();
        support = null;
        interaction = null;
    }

    void remove() {
        detach();
        if (badge != null) badge.remove();
        if (display != null) display.remove();
        display = null;
        previous = null;
    }

    Location position() { return previous; }

    void resetHighlight() { flash = 0; }

    void render(Cell cell, Cell target, double progress, boolean wet, double proximity, Location from, double rewind) {
        Location point = new Location(world, cell.x() + (target.x() - cell.x()) * progress,
                cell.y() + (target.y() - cell.y()) * progress, cell.z() + (target.z() - cell.z()) * progress);
        boolean returning = from != null && rewind < 1;
        if (returning) {
            point.setX(from.getX() + (cell.x() - from.getX()) * rewind);
            point.setY(from.getY() + (cell.y() - from.getY()) * rewind);
            point.setZ(from.getZ() + (cell.z() - from.getZ()) * rewind);
        }
        if (display == null || !display.isValid()) {
            display = world.spawn(point, BlockDisplay.class, d -> {
                prepare(d);
                d.setBlock(Templates.icon(marker.type()).createBlockData());
                d.setTeleportDuration(1);
            });
            scale = 1;
            glow = -1;
        } else if (!point.equals(previous)) {
            display.teleport(point);
        }
        boolean moving = returning || !cell.equals(target);
        double size = flash > 0 || moving ? 1 : 1 + Math.min(1, proximity) * 0.10;
        if (scale != size) {
            float offset = (float) ((1 - size) / 2);
            display.setTransformationMatrix(new Matrix4f().translation(offset, offset, offset).scale((float) size));
            scale = size;
        }
        if (badge != null) badge.render(point, (float) size);
        int rgb = flash > 0 ? Templates.color(marker.type()) : proximity > 0 ? 0xffffff : -1;
        if (rgb != glow) {
            display.setGlowing(rgb >= 0);
            if (rgb >= 0) display.setGlowColorOverride(Color.fromRGB(rgb));
            glow = rgb;
        }
        if (flash > 0) flash--;
        if (moving || wet || !point.equals(previous)) detach();
        previous = point;
        if (moving || wet) return;
        Location center = point.clone().add(0.5, 0, 0.5);
        if (interaction == null || !interaction.isValid()) {
            interaction = world.spawn(center, Interaction.class, i -> {
                prepare(i);
                i.setInteractionWidth(1);
                i.setInteractionHeight(1);
                i.setResponsive(true);
            });
        }
        if (support != null && support.isValid()) return;
        if (retry > 0) { retry--; return; }
        var box = BoundingBox.of(point, point.clone().add(1, 1, 1));
        for (Player p : world.getPlayers()) {
            if (box.overlaps(p.getBoundingBox())) return;
        }
        support = world.spawn(center, Shulker.class, s -> {
            prepare(s);
            s.setAI(false);
            s.setInvisible(true);
            s.setRemoveWhenFarAway(false);
        });
        if (!support.isValid()) retry = 40;
    }
}
