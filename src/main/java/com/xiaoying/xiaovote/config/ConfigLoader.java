package com.xiaoying.xiaovote.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class ConfigLoader {

    private ConfigLoader() {
    }

    public static PluginConfig load(JavaPlugin plugin) {
        FileConfiguration c = plugin.getConfig();

        String type = c.getString("database.type", "sqlite");
        PluginConfig.DatabaseType databaseType = "mysql".equalsIgnoreCase(type)
                ? PluginConfig.DatabaseType.MYSQL
                : PluginConfig.DatabaseType.SQLITE;

        List<String> allowedIps = c.getStringList("web.allowed-ips");

        return new PluginConfig(
                c.getBoolean("web.enabled", true),
                c.getString("web.host", "0.0.0.0"),
                c.getInt("web.port", 7373),
                c.getString("web.username", "admin"),
                c.getString("web.password", "admin"),
                c.getInt("web.session-timeout-minutes", 120),
                allowedIps,
                databaseType,
                c.getString("database.sqlite.file", "xiaovote.db"),
                c.getString("database.mysql.host", "127.0.0.1"),
                c.getInt("database.mysql.port", 3306),
                c.getString("database.mysql.database", "xiaovote"),
                c.getString("database.mysql.username", "root"),
                c.getString("database.mysql.password", ""),
                c.getString("database.mysql.table-prefix", "xiaovote_"),
                c.getBoolean("database.mysql.use-ssl", false),
                c.getBoolean("vote.auto-popup", true),
                c.getLong("vote.join-delay-ticks", 40),
                c.getInt("vote.page-size", 5),
                c.getInt("vote.max-options", 10),
                c.getInt("vote.max-title-length", 80),
                c.getInt("vote.max-body-length", 2000),
                c.getInt("vote.max-option-length", 80)
        );
    }
}
