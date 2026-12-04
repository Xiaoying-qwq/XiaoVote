package com.xiaoying.xiaovote.compat;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.logging.Level;

public final class AuthMeHook {

    private final XiaoVotePlugin plugin;
    private Object api;
    private Method playerMethod;
    private Method nameMethod;
    private boolean available;
    private boolean warned;

    public AuthMeHook(XiaoVotePlugin plugin) {
        this.plugin = plugin;
        detect();
    }

    private void detect() {
        Plugin authMe = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (authMe == null || !authMe.isEnabled()) {
            return;
        }
        if (plugin.getSettings().autoPopup) {
            plugin.getLogger().warning("检测到 AuthMe。如果 AuthMe 使用老版指令登录，自动投票弹窗会打断登录流程，请在 config.yml 中设置 vote.auto-popup: false。");
        } else {
            plugin.getLogger().info("已检测到 AuthMe，自动投票弹窗已关闭。");
        }
        try {
            ClassLoader loader = authMe.getClass().getClassLoader();
            Class<?> apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi", true, loader);
            api = apiClass.getMethod("getInstance").invoke(null);
            try {
                playerMethod = apiClass.getMethod("isAuthenticated", Player.class);
            } catch (NoSuchMethodException ignored) {
                nameMethod = apiClass.getMethod("isAuthenticated", String.class);
            }
            available = api != null;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "检测到 AuthMe，但无法读取登录状态，将使用普通弹窗逻辑。", t);
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public boolean isAuthenticated(Player player) {
        if (!available) {
            return true;
        }
        try {
            Object result = playerMethod != null
                    ? playerMethod.invoke(api, player)
                    : nameMethod.invoke(api, player.getName());
            return Boolean.TRUE.equals(result);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(Level.WARNING, "AuthMe 登录状态检查失败，将继续等待。", t);
            }
            return false;
        }
    }
}
