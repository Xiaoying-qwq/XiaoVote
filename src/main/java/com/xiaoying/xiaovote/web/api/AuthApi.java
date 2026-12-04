package com.xiaoying.xiaovote.web.api;

import com.sun.net.httpserver.HttpExchange;
import com.xiaoying.xiaovote.config.PluginConfig;
import com.xiaoying.xiaovote.web.ApiException;
import com.xiaoying.xiaovote.web.HttpUtil;
import com.xiaoying.xiaovote.web.LoginRateLimiter;
import com.xiaoying.xiaovote.web.SessionManager;
import com.xiaoying.xiaovote.web.dto.ApiError;
import com.xiaoying.xiaovote.web.dto.LoginRequest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

public final class AuthApi {

    private final PluginConfig config;
    private final SessionManager sessions;
    private final LoginRateLimiter rateLimiter;

    public AuthApi(PluginConfig config, SessionManager sessions, LoginRateLimiter rateLimiter) {
        this.config = config;
        this.sessions = sessions;
        this.rateLimiter = rateLimiter;
    }

    public void login(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        String ip = HttpUtil.remoteIp(exchange);
        if (rateLimiter.isBlocked(ip)) {
            HttpUtil.sendJson(exchange, 429, new ApiError("尝试次数过多，请稍后再试"));
            return;
        }

        LoginRequest request = HttpUtil.readJson(exchange, LoginRequest.class);
        boolean usernameOk = constantTimeEquals(request.username(), config.webUsername);
        boolean passwordOk = constantTimeEquals(request.password(), config.webPassword);
        if (!usernameOk || !passwordOk) {
            rateLimiter.recordFailure(ip);
            HttpUtil.sendJson(exchange, 401, new ApiError("用户名或密码错误"));
            return;
        }

        rateLimiter.reset(ip);
        SessionManager.Session session = sessions.create(config.webUsername);
        sessions.setCookie(exchange, session);
        HttpUtil.sendJson(exchange, 200, Map.of(
                "username", session.username(),
                "csrfToken", session.csrfToken()
        ));
    }

    public void logout(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "POST");
        SessionManager.Session session = sessions.get(exchange);
        if (session != null) {
            sessions.invalidate(session.token());
        }
        sessions.clearCookie(exchange);
        HttpUtil.sendJson(exchange, 200, Map.of("ok", true));
    }

    public void me(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        SessionManager.Session session = sessions.get(exchange);
        if (session == null) {
            HttpUtil.sendJson(exchange, 401, new ApiError("未登录或会话已过期"));
            return;
        }
        HttpUtil.sendJson(exchange, 200, Map.of(
                "username", session.username(),
                "csrfToken", session.csrfToken()
        ));
    }

    private static void requireMethod(HttpExchange exchange, String method) {
        if (!method.equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(405, "Method Not Allowed");
        }
    }

    private static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return MessageDigest.isEqual(
                left.getBytes(StandardCharsets.UTF_8),
                right.getBytes(StandardCharsets.UTF_8)
        );
    }
}
