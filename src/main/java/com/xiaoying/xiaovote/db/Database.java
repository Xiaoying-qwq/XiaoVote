package com.xiaoying.xiaovote.db;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.config.PluginConfig;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class Database implements AutoCloseable {

    private final XiaoVotePlugin plugin;
    private final PluginConfig config;
    private final ExecutorService executor;
    private final Object lock = new Object();

    private volatile Connection connection;
    private volatile Thread dbThread;
    private volatile boolean closed;
    private volatile boolean initialized;

    public Database(XiaoVotePlugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "XiaoVote-DB");
            thread.setDaemon(true);
            dbThread = thread;
            return thread;
        });
    }

    public void init() {
        try {
            if (config.isMysql()) {
                Class.forName("com.mysql.cj.jdbc.Driver");
                createMysqlDatabase();
            } else {
                Class.forName("org.sqlite.JDBC");
            }
            synchronized (lock) {
                connection = openConnection();
                Schema.create(connection, config.isMysql(), config.mysqlTablePrefix);
                initialized = true;
            }
            plugin.getLogger().info("数据库已连接: " + (config.isMysql()
                    ? "MySQL " + config.mysqlHost + ":" + config.mysqlPort + "/" + config.mysqlDatabase
                    : "SQLite " + config.sqliteFile));
        } catch (Exception e) {
            throw new DatabaseException("数据库初始化失败", e);
        }
    }

    public <T> T call(SqlFunction<T> function) {
        if (closed) {
            throw new DatabaseException("数据库已关闭");
        }
        if (Thread.currentThread() == dbThread) {
            throw new DatabaseException("不能在数据库线程内嵌套调用数据库");
        }

        Future<T> future = executor.submit(() -> {
            synchronized (lock) {
                ensureConnection();
                try {
                    return function.apply(connection);
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new DatabaseException("数据库操作失败", e);
                }
            }
        });

        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DatabaseException("数据库操作被中断", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new DatabaseException("数据库操作失败", cause);
        } catch (TimeoutException e) {
            throw new DatabaseException("数据库操作超时", e);
        }
    }

    public <T> T transaction(SqlFunction<T> function) {
        return call(connection -> {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                T result = function.apply(connection);
                connection.commit();
                return result;
            } catch (Exception e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            } finally {
                try {
                    connection.setAutoCommit(autoCommit);
                } catch (SQLException ignored) {
                }
            }
        });
    }

    public String table(String name) {
        return config.mysqlTablePrefix + name;
    }

    public boolean isMysql() {
        return config.isMysql();
    }

    public boolean isInitialized() {
        return initialized;
    }

    private void ensureConnection() {
        try {
            if (connection != null && !connection.isClosed()) {
                if (!config.isMysql() || connection.isValid(2)) {
                    return;
                }
            }
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException ignored) {
                }
            }
            connection = openConnection();
            Schema.create(connection, config.isMysql(), config.mysqlTablePrefix);
            initialized = true;
        } catch (SQLException e) {
            throw new DatabaseException("数据库连接失效，重新连接失败", e);
        }
    }

    private Connection openConnection() throws SQLException {
        Connection result;
        if (config.isMysql()) {
            result = DriverManager.getConnection(mysqlUrl(), config.mysqlUsername, config.mysqlPassword);
        } else {
            File file = new File(plugin.getDataFolder(), config.sqliteFile);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().warning("无法创建数据库目录: " + parent.getAbsolutePath());
            }
            result = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            applySqlitePragmas(result);
        }
        result.setAutoCommit(true);
        return result;
    }

    private void applySqlitePragmas(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
    }

    private void createMysqlDatabase() {
        if (!config.mysqlDatabase.matches("[A-Za-z0-9_]+")) {
            throw new DatabaseException("MySQL 数据库名只能包含字母、数字和下划线");
        }
        String baseUrl = "jdbc:mysql://" + config.mysqlHost + ":" + config.mysqlPort
                + "/?useSSL=" + config.mysqlUseSsl
                + "&allowPublicKeyRetrieval=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai";
        try (Connection root = DriverManager.getConnection(baseUrl, config.mysqlUsername, config.mysqlPassword);
             Statement statement = root.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS `" + config.mysqlDatabase
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        } catch (SQLException e) {
            plugin.getLogger().warning("自动创建 MySQL 数据库失败（数据库已存在或账号无权限时请忽略）: " + e.getMessage());
        }
    }

    private String mysqlUrl() {
        return "jdbc:mysql://" + config.mysqlHost + ":" + config.mysqlPort + "/" + config.mysqlDatabase
                + "?useSSL=" + config.mysqlUseSsl
                + "&allowPublicKeyRetrieval=true"
                + "&useUnicode=true"
                + "&characterEncoding=utf8"
                + "&serverTimezone=Asia/Shanghai";
    }

    @Override
    public void close() {
        closed = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        synchronized (lock) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException e) {
                    plugin.getLogger().warning("关闭数据库连接失败: " + e.getMessage());
                }
                connection = null;
            }
            initialized = false;
        }
    }

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws Exception;
    }
}
