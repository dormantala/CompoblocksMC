package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import com.compoblocks.core.grid.Cell;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class MarkerBatches {
    private static final int MAGIC = 0x43424C31;
    private static final int LIMIT = 512;
    private final Plugin plugin;
    private final Map<World, WorldScene> scenes;

    MarkerBatches(Plugin plugin, Map<World, WorldScene> scenes) {
        this.plugin = plugin;
        this.scenes = scenes;
    }

    void execute(Player player, boolean restore, String radius) {
        World world = player.getWorld();
        UUID owner = player.getUniqueId();
        Path file = plugin.getDataFolder().toPath().resolve("paste").resolve(world.getUID() + "-" + owner + ".bin");
        try {
            if (restore) {
                if (!Files.exists(file)) throw new IllegalArgumentException("У вас нет сохранённых кафедр в этом мире.");
                List<SavedLectern> saved = load(file);
                recover(world, owner, saved, file);
                player.sendMessage("Возвращено кафедр — " + saved.size() + ".");
                return;
            }
            if (Files.exists(file)) throw new IllegalArgumentException("Сначала верните предыдущее выделение через /cb props restore.");
            var area = MarkerArea.of(player, radius);
            var saved = new ArrayList<SavedLectern>();
            Map<Cell, Marker> layout = new LinkedHashMap<>();
            var numbers = new TreeSet<Integer>();
            int previews = 0;
            for (var tile : area.lecterns(world)) {
                SavedLectern snapshot = SavedLectern.capture(tile).orElse(null);
                if (snapshot == null) continue;
                if (saved.size() >= LIMIT) throw new IllegalArgumentException("Выберите не более " + LIMIT + " маркеров.");
                saved.add(snapshot);
                layout.put(snapshot.cell(), snapshot.marker());
                numbers.add(snapshot.marker().group());
                if (!snapshot.marker().playable()) previews++;
            }
            if (saved.isEmpty()) throw new IllegalArgumentException("В области нет кафедр с [prop] на первой странице.");
            WorldScene scene = scenes.computeIfAbsent(world, WorldScene::new);
            scene.checkLayout(layout);
            save(file, saved);
            try {
                for (var source : saved) source.remove(world);
                scene.paste(owner, layout);
            } catch (RuntimeException ex) {
                recover(world, owner, saved, file);
                throw ex;
            }
            player.sendMessage("Вставлено объектов — " + saved.size() + ". Группы " + numbers + ". Вернуть кафедры — /cb props restore.");
            if (previews > 0) player.sendMessage("Без специальных эффектов — " + previews + ". Напольные объекты показаны визуально, Rotator работает как обычный блок.");
        } catch (IllegalArgumentException ex) {
            player.sendMessage(ex.getMessage());
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Ошибка работы с кафедрами " + file, ex);
            player.sendMessage("Операция с кафедрами не завершена. Проверьте журнал Compoblocks. Если есть копия, повторите /cb props restore.");
        }
    }

    private void recover(World world, UUID owner, List<SavedLectern> saved, Path file) throws IOException {
        WorldScene scene = scenes.get(world);
        for (SavedLectern source : saved) {
            source.checkRestore(world);
            if (scene != null && scene.foreignOccupant(owner, source.cell())) {
                throw new IllegalArgumentException("Чужой проп в исходной клетке " + source.cell() + ". Копия сохранена.");
            }
        }
        if (scene != null) {
            scene.endBatch(owner);
            if (scene.empty()) scenes.remove(world);
        }
        for (SavedLectern source : saved) source.restore(world);
        Files.delete(file);
    }

    private void save(Path file, List<SavedLectern> saved) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "markers-", ".tmp");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                out.writeInt(MAGIC);
                out.writeInt(saved.size());
                for (SavedLectern entry : saved) entry.write(out);
            }
            var verified = load(temp);
            for (int i = 0; i < saved.size(); i++) {
                if (!verified.get(i).book().equals(saved.get(i).book())) throw new IOException("Ошибка проверки копии книги");
            }
            Files.move(temp, file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private List<SavedLectern> load(Path file) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("Неизвестный формат копии");
            int count = in.readInt();
            if (count < 1 || count > LIMIT) throw new IOException("Некорректное число кафедр");
            var result = new ArrayList<SavedLectern>();
            for (int i = 0; i < count; i++) result.add(SavedLectern.read(in));
            return result;
        }
    }
}
