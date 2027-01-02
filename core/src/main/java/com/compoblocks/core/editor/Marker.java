package com.compoblocks.core.editor;

import java.util.HashMap;
import java.util.Locale;
import java.util.Set;

public record Marker(String type, int group, String option) {
    public static final Set<String> BLOCKS = Set.of("orange", "cyan", "purple", "magenta");
    public static final Set<String> FLOOR = Set.of("orange_goal", "cyan_goal", "magenta_goal",
            "purple_goal", "arrow", "pulse_arrow", "magnet_tile", "catcher", "gem");

    public Marker {
        if (group < 1) throw new IllegalArgumentException("Группа должна быть положительной.");
        if (!BLOCKS.contains(type) && !FLOOR.contains(type)) {
            throw new IllegalArgumentException("Неизвестный тип объекта.");
        }
        if (!option.equals("default") && !(BLOCKS.contains(type)
                && Set.of("rotator", "horizontal", "vertical").contains(option))) {
            throw new IllegalArgumentException("Недоступный модификатор.");
        }
    }

    public boolean playable() {
        return BLOCKS.contains(type) && !option.equals("rotator");
    }

    public String page() {
        String id = BLOCKS.contains(type) ? type + "_block" : type;
        String suffix = switch (option) {
            case "rotator" -> "\nmodification: rotator";
            case "horizontal", "vertical" -> "\nmodification: magnet\norientation: " + option;
            default -> "";
        };
        return "[prop]\ntype: " + id + "\ngroup: " + group + suffix;
    }

    public static Marker parse(String page) {
        String[] lines = page.replace("\\n", "\n").strip().toLowerCase(Locale.ROOT).split("\\R");
        if (!lines[0].equals("[prop]")) throw new IllegalArgumentException("Нет метки [prop].");
        var fields = new HashMap<String, String>();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) continue;
            String[] pair = lines[i].split(":", 2);
            if (pair.length != 2 || !Set.of("type", "group", "modification", "orientation").contains(pair[0].strip())
                    || fields.put(pair[0].strip(), pair[1].strip()) != null) {
                throw new IllegalArgumentException("Некорректная строка книги " + (i + 1));
            }
        }
        String type = fields.getOrDefault("type", "").replaceFirst("_block$", "");
        String modifier = fields.getOrDefault("modification", "default");
        if (modifier.equals("magnet")) {
            modifier = fields.getOrDefault("orientation", "");
            if (!Set.of("horizontal", "vertical").contains(modifier)) {
                throw new IllegalArgumentException("Нужна ось магнита.");
            }
        } else if (fields.containsKey("orientation") || !Set.of("default", "rotator").contains(modifier)) {
            throw new IllegalArgumentException("Неверные параметры модификатора.");
        }
        return new Marker(type, Integer.parseInt(fields.getOrDefault("group", "0")), modifier);
    }
}
