package com.compoblocks.paper;

import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

final class CompoblocksCommand implements TabExecutor {
    private final String version;

    CompoblocksCommand(String version) {
        this.version = version;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("version"))) {
            sender.sendMessage("Compoblocks " + version);
        } else {
            sender.sendMessage("Использование /" + label + " version");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && "version".startsWith(args[0].toLowerCase(Locale.ROOT))
                ? List.of("version") : List.of();
    }
}
