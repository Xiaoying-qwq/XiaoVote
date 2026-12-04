package com.xiaoying.xiaovote;

import com.xiaoying.xiaovote.command.VoteCommand;
import com.xiaoying.xiaovote.compat.AuthMeHook;
import com.xiaoying.xiaovote.config.ConfigLoader;
import com.xiaoying.xiaovote.config.PluginConfig;
import com.xiaoying.xiaovote.db.BallotRepository;
import com.xiaoying.xiaovote.db.Database;
import com.xiaoying.xiaovote.db.OptOutRepository;
import com.xiaoying.xiaovote.db.PlayerRepository;
import com.xiaoying.xiaovote.db.VoteRepository;
import com.xiaoying.xiaovote.dialog.DialogManager;
import com.xiaoying.xiaovote.listener.PlayerJoinListener;
import com.xiaoying.xiaovote.service.BallotService;
import com.xiaoying.xiaovote.service.DeadlineTask;
import com.xiaoying.xiaovote.service.OptOutService;
import com.xiaoying.xiaovote.service.VoteService;
import com.xiaoying.xiaovote.web.WebServer;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class XiaoVotePlugin extends JavaPlugin {

    private volatile PluginConfig settings;
    private Database database;
    private VoteService voteService;
    private BallotService ballotService;
    private OptOutService optOutService;
    private DialogManager dialogManager;
    private DeadlineTask deadlineTask;
    private WebServer webServer;
    private AuthMeHook authMeHook;
    private PlayerJoinListener joinListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            settings = ConfigLoader.load(this);

            database = new Database(this, settings);
            database.init();

            VoteRepository voteRepository = new VoteRepository(database);
            BallotRepository ballotRepository = new BallotRepository(database);
            OptOutRepository optOutRepository = new OptOutRepository(database);
            PlayerRepository playerRepository = new PlayerRepository(database);

            voteService = new VoteService(this, database, voteRepository, ballotRepository,
                    optOutRepository, playerRepository);
            ballotService = new BallotService(database, voteRepository, ballotRepository);
            optOutService = new OptOutService(database, optOutRepository);
            dialogManager = new DialogManager(this, voteService, ballotService, optOutService);

            if (getServer().getPluginManager().getPlugin("AuthMe") != null) {
                authMeHook = new AuthMeHook(this);
            }
            joinListener = new PlayerJoinListener(this);
            getServer().getPluginManager().registerEvents(joinListener, this);

            PluginCommand command = getCommand("vote");
            if (command == null) {
                getLogger().severe("找不到 /vote 命令，请检查 plugin.yml");
            } else {
                VoteCommand executor = new VoteCommand(this);
                command.setExecutor(executor);
                command.setTabCompleter(executor);
            }

            deadlineTask = new DeadlineTask(this, voteService);
            startWebServer();
            warnDefaultCredentials();
            getLogger().info("XiaoVote 已启用。");
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "XiaoVote 启动失败", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (joinListener != null) {
            joinListener.shutdown();
            joinListener = null;
        }
        authMeHook = null;
        if (deadlineTask != null) {
            deadlineTask.cancel();
            deadlineTask = null;
        }
        stopWebServer();
        if (database != null) {
            database.close();
            database = null;
        }
        getLogger().info("XiaoVote 已关闭。");
    }

    public void reloadPluginConfig() {
        PluginConfig old = settings;
        reloadConfig();
        PluginConfig fresh = ConfigLoader.load(this);
        settings = fresh;

        boolean webChanged = old == null
                || old.webEnabled != fresh.webEnabled
                || !old.webHost.equals(fresh.webHost)
                || old.webPort != fresh.webPort
                || !old.webUsername.equals(fresh.webUsername)
                || !old.webPassword.equals(fresh.webPassword)
                || old.sessionTimeoutMinutes != fresh.sessionTimeoutMinutes
                || !old.allowedIps.equals(fresh.allowedIps);
        if (webChanged) {
            stopWebServer();
            startWebServer();
        }

        if (old != null && (old.databaseType != fresh.databaseType
                || !old.sqliteFile.equals(fresh.sqliteFile)
                || !old.mysqlHost.equals(fresh.mysqlHost)
                || old.mysqlPort != fresh.mysqlPort
                || !old.mysqlDatabase.equals(fresh.mysqlDatabase))) {
            getLogger().warning("数据库连接配置已更改，需要重启服务器后生效。");
        }
        warnDefaultCredentials();
    }

    private void startWebServer() {
        if (!settings.webEnabled) {
            return;
        }
        try {
            webServer = new WebServer(this, settings);
            webServer.start();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "网页管理端启动失败", e);
            webServer = null;
        }
    }

    private void stopWebServer() {
        if (webServer != null) {
            webServer.stop();
            webServer = null;
        }
    }

    private void warnDefaultCredentials() {
        if ("admin".equals(settings.webUsername) && "admin".equals(settings.webPassword)) {
            getLogger().warning("网页管理端仍在使用默认账号密码 admin/admin，请尽快修改 config.yml。");
        }
    }

    public PluginConfig getSettings() {
        return settings;
    }

    public Database getDatabase() {
        return database;
    }

    public VoteService getVoteService() {
        return voteService;
    }

    public BallotService getBallotService() {
        return ballotService;
    }

    public OptOutService getOptOutService() {
        return optOutService;
    }

    public DialogManager getDialogManager() {
        return dialogManager;
    }

    public AuthMeHook getAuthMeHook() {
        return authMeHook;
    }
}
