package com.xiaoying.xiaovote.web;

import com.sun.net.httpserver.HttpExchange;
import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.config.PluginConfig;
import com.xiaoying.xiaovote.service.VoteException;
import com.xiaoying.xiaovote.web.api.AuthApi;
import com.xiaoying.xiaovote.web.api.OptOutApi;
import com.xiaoying.xiaovote.web.api.OverviewApi;
import com.xiaoying.xiaovote.web.api.VoteApi;
import com.xiaoying.xiaovote.web.dto.ApiError;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

public final class ApiRouter {

    private final XiaoVotePlugin plugin;
    private final PluginConfig config;
    private final SessionManager sessions;
    private final AuthApi authApi;
    private final OverviewApi overviewApi;
    private final VoteApi voteApi;
    private final OptOutApi optOutApi;

    public ApiRouter(XiaoVotePlugin plugin, PluginConfig config, SessionManager sessions,
                     AuthApi authApi, OverviewApi overviewApi, VoteApi voteApi, OptOutApi optOutApi) {
        this.plugin = plugin;
        this.config = config;
        this.sessions = sessions;
        this.authApi = authApi;
        this.overviewApi = overviewApi;
        this.voteApi = voteApi;
        this.optOutApi = optOutApi;
    }

    public void handle(HttpExchange exchange) throws IOException {
        HttpUtil.securityHeaders(exchange);
        if (!ipAllowed(HttpUtil.remoteIp(exchange))) {
            HttpUtil.sendJson(exchange, 403, new ApiError("禁止访问"));
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);

        try {
            if (path.equals("/api/health")) {
                if (!"GET".equals(method)) {
                    methodNotAllowed(exchange);
                    return;
                }
                HttpUtil.sendJson(exchange, 200, Map.of("status", "ok"));
                return;
            }
            if (path.equals("/api/auth/login")) {
                authApi.login(exchange);
                return;
            }
            if (path.equals("/api/auth/logout")) {
                authApi.logout(exchange);
                return;
            }
            if (path.equals("/api/auth/me")) {
                authApi.me(exchange);
                return;
            }

            SessionManager.Session session = sessions.get(exchange);
            if (session == null) {
                HttpUtil.sendJson(exchange, 401, new ApiError("未登录或会话已过期"));
                return;
            }
            if (isStateChanging(method)) {
                String csrf = exchange.getRequestHeaders().getFirst("X-CSRF-Token");
                if (csrf == null || !csrf.equals(session.csrfToken())) {
                    HttpUtil.sendJson(exchange, 403, new ApiError("CSRF 校验失败"));
                    return;
                }
            }

            if (path.equals("/api/overview")) {
                overviewApi.handle(exchange);
                return;
            }

            if (path.equals("/api/votes")) {
                if ("GET".equals(method)) {
                    voteApi.list(exchange);
                    return;
                }
                if ("POST".equals(method)) {
                    voteApi.create(exchange, session.username());
                    return;
                }
                methodNotAllowed(exchange);
                return;
            }

            if (path.startsWith("/api/votes/")) {
                String rest = path.substring("/api/votes/".length());
                String[] parts = rest.split("/");
                long id = parseId(parts[0]);
                if (parts.length == 1) {
                    switch (method) {
                        case "GET" -> voteApi.get(exchange, id);
                        case "PUT" -> voteApi.update(exchange, id, session.username());
                        case "DELETE" -> voteApi.delete(exchange, id);
                        default -> methodNotAllowed(exchange);
                    }
                    return;
                }
                if (parts.length == 2) {
                    switch (parts[1]) {
                        case "publish" -> {
                            if (!"POST".equals(method)) {
                                methodNotAllowed(exchange);
                                return;
                            }
                            voteApi.publish(exchange, id);
                            return;
                        }
                        case "close" -> {
                            if (!"POST".equals(method)) {
                                methodNotAllowed(exchange);
                                return;
                            }
                            voteApi.close(exchange, id);
                            return;
                        }
                        case "deadline" -> {
                            if (!"PUT".equals(method)) {
                                methodNotAllowed(exchange);
                                return;
                            }
                            voteApi.updateDeadline(exchange, id);
                            return;
                        }
                        case "stats" -> {
                            if (!"GET".equals(method)) {
                                methodNotAllowed(exchange);
                                return;
                            }
                            voteApi.stats(exchange, id);
                            return;
                        }
                        case "export.csv" -> {
                            if (!"GET".equals(method)) {
                                methodNotAllowed(exchange);
                                return;
                            }
                            voteApi.exportCsv(exchange, id);
                            return;
                        }
                        default -> {
                        }
                    }
                }
                HttpUtil.sendJson(exchange, 404, new ApiError("接口不存在"));
                return;
            }

            if (path.equals("/api/optouts")) {
                if (!"GET".equals(method)) {
                    methodNotAllowed(exchange);
                    return;
                }
                optOutApi.list(exchange);
                return;
            }

            if (path.startsWith("/api/optouts/")) {
                if (!"DELETE".equals(method)) {
                    methodNotAllowed(exchange);
                    return;
                }
                optOutApi.remove(exchange, path.substring("/api/optouts/".length()));
                return;
            }

            HttpUtil.sendJson(exchange, 404, new ApiError("接口不存在"));
        } catch (ApiException e) {
            HttpUtil.sendJson(exchange, e.status(), new ApiError(e.getMessage()));
        } catch (VoteException e) {
            HttpUtil.sendJson(exchange, 400, new ApiError(e.getMessage()));
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "网页 API 处理失败: " + method + " " + path, e);
            HttpUtil.sendJson(exchange, 500, new ApiError("服务器内部错误"));
        }
    }

    private boolean ipAllowed(String ip) {
        return config.allowedIps.isEmpty() || config.allowedIps.contains(ip);
    }

    private static long parseId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException("non-positive");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "无效的投票 ID");
        }
    }

    private static boolean isStateChanging(String method) {
        return "POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method) || "PATCH".equals(method);
    }

    private static void methodNotAllowed(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Allow", "GET, POST, PUT, DELETE");
        HttpUtil.sendJson(exchange, 405, new ApiError("Method Not Allowed"));
    }
}
