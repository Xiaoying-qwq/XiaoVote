package com.xiaoying.xiaovote.config;

import java.util.List;

public final class PluginConfig {

    public enum DatabaseType {
        SQLITE,
        MYSQL
    }

    public final boolean webEnabled;
    public final String webHost;
    public final int webPort;
    public final String webUsername;
    public final String webPassword;
    public final int sessionTimeoutMinutes;
    public final List<String> allowedIps;

    public final DatabaseType databaseType;
    public final String sqliteFile;
    public final String mysqlHost;
    public final int mysqlPort;
    public final String mysqlDatabase;
    public final String mysqlUsername;
    public final String mysqlPassword;
    public final String mysqlTablePrefix;
    public final boolean mysqlUseSsl;

    public final boolean autoPopup;
    public final long joinDelayTicks;
    public final int pageSize;
    public final int maxOptions;
    public final int maxTitleLength;
    public final int maxBodyLength;
    public final int maxOptionLength;

    public PluginConfig(
            boolean webEnabled,
            String webHost,
            int webPort,
            String webUsername,
            String webPassword,
            int sessionTimeoutMinutes,
            List<String> allowedIps,
            DatabaseType databaseType,
            String sqliteFile,
            String mysqlHost,
            int mysqlPort,
            String mysqlDatabase,
            String mysqlUsername,
            String mysqlPassword,
            String mysqlTablePrefix,
            boolean mysqlUseSsl,
            boolean autoPopup,
            long joinDelayTicks,
            int pageSize,
            int maxOptions,
            int maxTitleLength,
            int maxBodyLength,
            int maxOptionLength
    ) {
        if (webPort < 1 || webPort > 65535) {
            throw new IllegalArgumentException("web.port 必须在 1-65535 之间");
        }
        if (sessionTimeoutMinutes < 1) {
            throw new IllegalArgumentException("web.session-timeout-minutes 必须大于 0");
        }
        if (!mysqlTablePrefix.matches("[A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("database.mysql.table-prefix 只能包含字母、数字和下划线");
        }
        if (maxOptions < 2) {
            throw new IllegalArgumentException("vote.max-options 不能小于 2");
        }

        this.webEnabled = webEnabled;
        this.webHost = webHost == null || webHost.isBlank() ? "0.0.0.0" : webHost.trim();
        this.webPort = webPort;
        this.webUsername = webUsername == null || webUsername.isBlank() ? "admin" : webUsername;
        this.webPassword = webPassword == null ? "admin" : webPassword;
        this.sessionTimeoutMinutes = sessionTimeoutMinutes;
        this.allowedIps = allowedIps == null ? List.of() : List.copyOf(allowedIps);

        this.databaseType = databaseType == null ? DatabaseType.SQLITE : databaseType;
        this.sqliteFile = sqliteFile == null || sqliteFile.isBlank() ? "xiaovote.db" : sqliteFile;
        this.mysqlHost = mysqlHost == null || mysqlHost.isBlank() ? "127.0.0.1" : mysqlHost;
        this.mysqlPort = mysqlPort;
        this.mysqlDatabase = mysqlDatabase == null || mysqlDatabase.isBlank() ? "xiaovote" : mysqlDatabase;
        this.mysqlUsername = mysqlUsername == null ? "root" : mysqlUsername;
        this.mysqlPassword = mysqlPassword == null ? "" : mysqlPassword;
        this.mysqlTablePrefix = mysqlTablePrefix == null ? "xiaovote_" : mysqlTablePrefix;
        this.mysqlUseSsl = mysqlUseSsl;

        this.autoPopup = autoPopup;
        this.joinDelayTicks = Math.max(0, joinDelayTicks);
        this.pageSize = Math.max(1, pageSize);
        this.maxOptions = maxOptions;
        this.maxTitleLength = Math.max(1, maxTitleLength);
        this.maxBodyLength = Math.max(1, maxBodyLength);
        this.maxOptionLength = Math.max(1, maxOptionLength);
    }

    public boolean isMysql() {
        return databaseType == DatabaseType.MYSQL;
    }
}
