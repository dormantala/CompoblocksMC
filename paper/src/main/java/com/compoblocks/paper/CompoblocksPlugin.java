package com.compoblocks.paper;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

public final class CompoblocksPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        var command = Objects.requireNonNull(getCommand("compoblocks"), "Missing compoblocks in plugin.yml");
        var handler = new CompoblocksCommand(getPluginMeta().getVersion());
        command.setExecutor(handler);
        command.setTabCompleter(handler);
    }
}
