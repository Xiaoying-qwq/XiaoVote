package com.xiaoying.xiaovote.command;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.util.FoliaScheduler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

public final class VoteCommand implements CommandExecutor, TabCompleter {

    private final XiaoVotePlugin plugin;

    public VoteCommand(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("只有玩家可以使用该命令。", NamedTextColor.RED));
            return true;
        }
        if (!player.hasPermission("xiaovote.use")) {
            player.sendMessage(Component.text("你没有使用投票中心的权限。", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            plugin.getDialogManager().openVoteCenter(player, 0);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!player.hasPermission("xiaovote.admin")) {
            player.sendMessage(Component.text("你没有管理投票的权限。", NamedTextColor.RED));
            return true;
        }
        switch (sub) {
            case "reload" -> FoliaScheduler.runGlobal(plugin, () -> {
                plugin.reloadPluginConfig();
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("XiaoVote 配置已重载。", NamedTextColor.GREEN));
                    }
                });
            });
            case "url" -> sendUrl(player);
            case "status" -> sendStatus(player);
            default -> player.sendMessage(Component.text("用法：/vote [reload|status|url]", NamedTextColor.YELLOW));
        }
        return true;
    }

    private void sendUrl(Player player) {
        if (!plugin.getSettings().webEnabled) {
            player.sendMessage(Component.text("网页管理端当前已关闭。", NamedTextColor.YELLOW));
            return;
        }
        player.sendMessage(Component.text("网页管理端：http://" + displayHost() + ":"
                + plugin.getSettings().webPort + "/", NamedTextColor.AQUA));
    }

    private void sendStatus(Player player) {
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                int total = plugin.getVoteService().countAll();
                int active = plugin.getVoteService().count(VoteStatus.ACTIVE);
                int optOuts = plugin.getOptOutService().count();
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    player.sendMessage(Component.text("XiaoVote 状态", NamedTextColor.GOLD));
                    player.sendMessage(Component.text("数据库："
                            + (plugin.getSettings().isMysql() ? "MySQL" : "SQLite"), NamedTextColor.GRAY));
                    player.sendMessage(Component.text("投票总数：" + total + "，进行中：" + active, NamedTextColor.GRAY));
                    player.sendMessage(Component.text("永久关闭人数：" + optOuts, NamedTextColor.GRAY));
                    if (plugin.getSettings().webEnabled) {
                        player.sendMessage(Component.text("网页管理端：http://" + displayHost() + ":"
                                + plugin.getSettings().webPort + "/", NamedTextColor.AQUA));
                    } else {
                        player.sendMessage(Component.text("网页管理端：已关闭", NamedTextColor.GRAY));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "读取投票状态失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("读取投票状态失败，请查看控制台。", NamedTextColor.RED));
                    }
                });
            }
        });
    }

    private String displayHost() {
        String host = plugin.getSettings().webHost;
        if (host == null || host.isBlank() || "0.0.0.0".equals(host) || "::".equals(host)) {
            return "服务器IP";
        }
        return host;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("xiaovote.admin")) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("reload", "status", "url").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
