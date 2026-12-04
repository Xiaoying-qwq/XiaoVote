package com.xiaoying.xiaovote.web;

import com.sun.net.httpserver.HttpServer;
import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.config.PluginConfig;
import com.xiaoying.xiaovote.web.api.AuthApi;
import com.xiaoying.xiaovote.web.api.OptOutApi;
import com.xiaoying.xiaovote.web.api.OverviewApi;
import com.xiaoying.xiaovote.web.api.VoteApi;
import com.xiaoying.xiaovote.web.dto.ApiError;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

public final class WebServer {

    private final XiaoVotePlugin plugin;
    private final PluginConfig config;
    private HttpServer server;
    private ExecutorService executor;

    public WebServer(XiaoVotePlugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void start() throws IOException {
        SessionManager sessions = new SessionManager("XIAOVOTE_SESSION", config.sessionTimeoutMinutes);
        LoginRateLimiter rateLimiter = new LoginRateLimiter();
        AuthApi authApi = new AuthApi(config, sessions, rateLimiter);
        OverviewApi overviewApi = new OverviewApi(plugin);
        VoteApi voteApi = new VoteApi(plugin);
        OptOutApi optOutApi = new OptOutApi(plugin);
        ApiRouter router = new ApiRouter(plugin, config, sessions, authApi, overviewApi, voteApi, optOutApi);
        StaticHandler staticHandler = new StaticHandler(plugin);

        server = HttpServer.create(new InetSocketAddress(config.webHost, config.webPort), 0);
        executor = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "XiaoVote-Web");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            try {
                String path = exchange.getRequestURI().getPath();
                if (path.startsWith("/api/")) {
                    router.handle(exchange);
                } else {
                    staticHandler.handle(exchange);
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "处理网页请求失败", e);
                try {
                    HttpUtil.sendJson(exchange, 500, new ApiError("服务器内部错误"));
                } catch (Exception ignored) {
                }
            } finally {
                exchange.close();
            }
        });
        server.start();
        plugin.getLogger().info("网页管理端已启动: http://" + config.webHost + ":" + config.webPort + "/");
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}
