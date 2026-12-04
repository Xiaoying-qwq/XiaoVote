package com.xiaoying.xiaovote.listener;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.compat.AuthMeHook;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.util.FoliaScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class PlayerJoinListener implements Listener {

    private final XiaoVotePlugin plugin;
    private final Set<UUID> waitingAuth = ConcurrentHashMap.newKeySet();
    private ScheduledTask authPollTask;

    public PlayerJoinListener(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getSettings().autoPopup) {
            return;
        }
        Player player = event.getPlayer();
        AuthMeHook authMe = plugin.getAuthMeHook();
        if (authMe != null && authMe.isAvailable() && !authMe.isAuthenticated(player)) {
            waitingAuth.add(player.getUniqueId());
            startAuthPolling();
            return;
        }
        scheduleJoinPopup(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        waitingAuth.remove(event.getPlayer().getUniqueId());
    }

    private void scheduleJoinPopup(Player player) {
        long delay = plugin.getSettings().joinDelayTicks;
        player.getScheduler().runDelayed(plugin, task -> handleJoin(player), () -> {
        }, delay);
    }

    private void schedulePostLoginPopup(Player player) {
        player.getScheduler().runDelayed(plugin, task -> handleJoin(player), () -> {
        }, 2L);
    }

    private void startAuthPolling() {
        if (authPollTask != null) {
            return;
        }
        authPollTask = FoliaScheduler.runGlobalRepeating(plugin, this::pollAuth, 2L, 2L);
    }

    private void pollAuth() {
        if (waitingAuth.isEmpty()) {
            return;
        }
        AuthMeHook authMe = plugin.getAuthMeHook();
        if (authMe == null || !authMe.isAvailable()) {
            for (UUID uuid : List.copyOf(waitingAuth)) {
                waitingAuth.remove(uuid);
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    schedulePostLoginPopup(player);
                }
            }
            return;
        }
        for (UUID uuid : List.copyOf(waitingAuth)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) {
                waitingAuth.remove(uuid);
                continue;
            }
            if (authMe.isAuthenticated(player)) {
                waitingAuth.remove(uuid);
                schedulePostLoginPopup(player);
            }
        }
    }

    public void shutdown() {
        if (authPollTask != null) {
            authPollTask.cancel();
            authPollTask = null;
        }
        waitingAuth.clear();
    }

    private void handleJoin(Player player) {
        if (!plugin.getSettings().autoPopup || !player.isOnline() || !player.hasPermission("xiaovote.use")) {
            return;
        }
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();

        FoliaScheduler.runAsync(plugin, () -> {
            try {
                plugin.getVoteService().touchPlayer(uuid, playerName);
                List<Vote> pending = plugin.getVoteService().pendingActive(uuid);
                if (pending.isEmpty()) {
                    return;
                }
                Vote latest = pending.getFirst();
                int others = pending.size() - 1;
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (others > 0) {
                        plugin.getDialogManager().sendChatReminder(player);
                    }
                    plugin.getDialogManager().showJoinVote(player, latest);
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "读取进服投票失败", e);
            }
        });
    }
}
