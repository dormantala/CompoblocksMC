package com.compoblocks.paper;

import com.compoblocks.core.editor.Marker;
import java.util.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

record CompoblocksCommand(String version, Sandbox sandbox) implements TabExecutor {
    private static final String HELP = "/cb props [give <тип>|mode marker|mode instant|field on|field off|paste [радиус]|restore|inspect|clear], /cb group <номер>, /cb undo, /cb reset";

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("version")) {
            if (sender.hasPermission("compoblocks.version")) sender.sendMessage("Compoblocks " + version);
            if (args.length == 0 && sender.hasPermission("compoblocks.play")) sender.sendMessage("/cb play [номер группы]");
            if (args.length == 0 && sender.hasPermission(Palette.PERMISSION)) sender.sendMessage(HELP);
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Команда доступна в игре.");
            return true;
        }
        try {
            if (args[0].equalsIgnoreCase("play") && p.hasPermission("compoblocks.play")) {
                sandbox.play(p, args);
            } else if (p.hasPermission(Palette.PERMISSION) && !args[0].equalsIgnoreCase("play")) {
                execute(p, Arrays.stream(args).map(s -> s.toLowerCase(Locale.ROOT)).toArray(String[]::new));
            } else {
                p.sendMessage("Нет права на эту команду.");
            }
        } catch (IllegalArgumentException ex) {
            p.sendMessage(ex.getMessage());
        }
        return true;
    }

    private void execute(Player p, String[] a) {
        var settings = sandbox.palette.of(p);
        if (a[0].equals("group") && a.length == 2) {
            int group = Integer.parseInt(a[1]);
            if (group < 1) throw new IllegalArgumentException("Номер группы от 1.");
            settings.group = group;
            p.sendMessage("Текущая группа " + group);
        } else if (a.length == 1 && List.of("undo", "reset").contains(a[0])) {
            sandbox.control(p, a[0]);
        } else if (!a[0].equals("props")) {
            p.sendMessage(HELP);
        } else if (a.length == 1) {
            sandbox.palette.open(p);
        } else if (a[1].equals("paste") && a.length <= 3) {
            sandbox.batches.execute(p, false, a.length == 3 ? a[2] : null);
        } else if (a[1].equals("restore") && a.length == 2) {
            sandbox.batches.execute(p, true, null);
        } else if (a.length == 2 && a[1].equals("clear")) {
            sandbox.control(p, "clear");
        } else if (a.length == 2 && a[1].equals("inspect")) {
            sandbox.inspect(p);
        } else if (a.length == 3 && a[1].equals("field") && List.of("on","off").contains(a[2])) {
            sandbox.fields(p, a[2].equals("on"));
        } else if (a[1].equals("mode") && a.length == 3 && List.of("marker","instant").contains(a[2])) {
            settings.instant = a[2].equals("instant");
            p.sendMessage("Режим установки " + a[2] + " · группа " + settings.group);
        } else if (a[1].equals("give") && a.length >= 3) {
            String option = "default";
            if (a.length == 4 && a[3].equals("rotator")) option = "rotator";
            else if (a.length == 5 && a[3].equals("magnet") && List.of("horizontal","vertical").contains(a[4])) option = a[4];
            else if (a.length != 3) throw new IllegalArgumentException("Модификатор rotator или magnet horizontal|vertical");
            sandbox.palette.templates.give(p, new Marker(a[2], settings.group, option), 1);
        } else p.sendMessage(HELP);
    }

    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) return List.of();
        String[] a = Arrays.stream(args).map(s -> s.toLowerCase(Locale.ROOT)).toArray(String[]::new);
        List<String> options = List.of();
        if (a.length == 1) {
            options = new ArrayList<>();
            if (sender.hasPermission("compoblocks.play")) options.add("play");
            if (sender.hasPermission("compoblocks.version")) options.add("version");
            if (sender.hasPermission(Palette.PERMISSION)) options.addAll(List.of("props","group","undo","reset"));
        } else if (sender.hasPermission(Palette.PERMISSION)) {
            if (a[0].equals("props")) {
                if (a.length == 2) options = List.of("mode","give","field","paste","restore","inspect","clear");
                else if (a.length == 3 && a[1].equals("field")) options = List.of("on","off");
                else if (a.length == 3 && a[1].equals("mode")) options = List.of("instant","marker");
                else if (a[1].equals("give")) {
                    if (a.length == 3) options = Palette.TYPES;
                    else if (Marker.BLOCKS.contains(Marker.canonical(a[2]))) {
                        if (a.length == 4) options = List.of("rotator","magnet");
                        if (a.length == 5 && a[3].equals("magnet")) options = List.of("horizontal","vertical");
                    }
                }
            }
        }
        return options.stream().filter(s -> s.startsWith(a[a.length - 1])).toList();
    }
}
