package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import java.io.*;
import java.util.*;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.WritableBookMeta;

record SavedLectern(Cell cell, String data, int page, ItemStack book, byte[] tags, Marker marker) {
    static Optional<SavedLectern> capture(Lectern tile) throws IOException {
        ItemStack book = tile.getInventory().getItem(0);
        if (book == null || !(book.getItemMeta() instanceof WritableBookMeta meta) || meta.getPageCount() == 0) {
            return Optional.empty();
        }
        String text = book.getType() == Material.WRITTEN_BOOK && meta instanceof BookMeta signed
                ? PlainTextComponentSerializer.plainText().serialize(signed.page(1)) : meta.getPage(1);
        String first = text.replace("\\n", "\n").strip().lines().findFirst().orElse("");
        if (!first.equalsIgnoreCase("[prop]")) return Optional.empty();
        Cell cell = new Cell(tile.getX(), tile.getY(), tile.getZ());
        try {
            return Optional.of(new SavedLectern(cell, tile.getBlockData().getAsString(), tile.getPage(),
                    book.clone(), tile.getPersistentDataContainer().serializeToBytes(), Marker.parse(text)));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Ошибка книги в " + cell + ". " + ex.getMessage());
        }
    }

    private Block block(World world) {
        if (!world.isChunkLoaded(cell.x() >> 4, cell.z() >> 4)) {
            throw new IllegalArgumentException("Подойдите к исходной клетке " + cell + ". Чанк не загружен.");
        }
        return world.getBlockAt(cell.x(), cell.y(), cell.z());
    }

    void remove(World world) {
        Block block = block(world);
        if (!(block.getState() instanceof Lectern tile) || !book.equals(tile.getInventory().getItem(0))) {
            throw new IllegalArgumentException("Кафедра изменилась в " + cell);
        }
        tile.getInventory().clear(0);
        block.setType(Material.AIR, false);
    }

    void checkRestore(World world) {
        Block block = block(world);
        if (block.getType().isAir()) return;
        if (block.getState() instanceof Lectern tile && book.equals(tile.getInventory().getItem(0))) return;
        throw new IllegalArgumentException("Место занято " + cell + ". Освободите его и повторите /cb props restore.");
    }

    void restore(World world) throws IOException {
        checkRestore(world);
        Block block = block(world);
        if (!block.getType().isAir()) return;
        var state = (org.bukkit.block.data.type.Lectern) Bukkit.createBlockData(data);
        state.setHasBook(false);
        block.setBlockData(state, false);
        var tile = (Lectern) block.getState();
        tile.getInventory().setItem(0, book.clone());
        var filled = (Lectern) block.getState();
        filled.getPersistentDataContainer().readFromBytes(tags, true);
        filled.setPage(page);
        if (!filled.update(false, false)) throw new IOException("Не удалось вернуть кафедру " + cell);
        var visible = (org.bukkit.block.data.type.Lectern) block.getBlockData();
        visible.setHasBook(true);
        block.setBlockData(visible, false);
        if (!book.equals(((Lectern) block.getState()).getInventory().getItem(0))) {
            throw new IOException("Не удалось вернуть книгу " + cell);
        }
    }

    void write(DataOutputStream out) throws IOException {
        out.writeInt(cell.x());
        out.writeInt(cell.y());
        out.writeInt(cell.z());
        out.writeUTF(data);
        out.writeInt(page);
        byte[] bytes = book.serializeAsBytes();
        out.writeInt(bytes.length);
        out.write(bytes);
        out.writeInt(tags.length);
        out.write(tags);
        out.writeUTF(marker.page());
    }

    static SavedLectern read(DataInputStream in) throws IOException {
        Cell cell = new Cell(in.readInt(), in.readInt(), in.readInt());
        String data = in.readUTF();
        int page = in.readInt();
        ItemStack book = ItemStack.deserializeBytes(bytes(in));
        return new SavedLectern(cell, data, page, book, bytes(in), Marker.parse(in.readUTF()));
    }

    private static byte[] bytes(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > 16_777_216) throw new IOException("Недопустимый размер записи");
        byte[] value = new byte[length];
        in.readFully(value);
        return value;
    }
}
