package com.xiaoying.xiaovote.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class FoliaScheduler {

    private FoliaScheduler() {
    }

    public static void runEntity(Plugin plugin, Player player, Runnable runnable) {
        player.getScheduler().run(plugin, task -> runnable.run(), () -> {
        });
    }

    public static void runEntityDelayed(Plugin plugin, Player player, Runnable runnable, long delayTicks) {
        player.getScheduler().runDelayed(plugin, task -> runnable.run(), () -> {
        }, Math.max(0, delayTicks));
    }

    public static void runAsync(Plugin plugin, Runnable runnable) {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> runnable.run());
    }

    public static void runGlobal(Plugin plugin, Runnable runnable) {
        plugin.getServer().getGlobalRegionScheduler().execute(plugin, runnable);
    }

    public static ScheduledTask runGlobalRepeating(Plugin plugin, Runnable runnable,
                                                   long initialDelayTicks, long periodTicks) {
        return plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin,
                task -> runnable.run(), Math.max(1, initialDelayTicks), Math.max(1, periodTicks));
    }
}
