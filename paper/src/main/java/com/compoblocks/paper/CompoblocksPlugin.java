package com.compoblocks.paper;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

public final class CompoblocksPlugin extends JavaPlugin {
    private Sandbox sandbox;

    @Override
    public void onEnable() {
        var command = Objects.requireNonNull(getCommand("compoblocks"), "Missing compoblocks in plugin.yml");
        sandbox = new Sandbox(this);
        var handler = new CompoblocksCommand(getPluginMeta().getVersion(), sandbox);
        command.setExecutor(handler);
        command.setTabCompleter(handler);
        var manager = getServer().getPluginManager();
        manager.registerEvents(sandbox, this);
        sandbox.registerPlacement(this);
        manager.registerEvents(sandbox.palette, this);
        getServer().getScheduler().runTaskTimer(this, sandbox, 1, 1);
    }

    @Override
    public void onDisable() {
        if (sandbox != null) sandbox.close();
    }
}
