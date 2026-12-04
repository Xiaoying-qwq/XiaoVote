package com.xiaoying.xiaovote.web;

import com.sun.net.httpserver.HttpExchange;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SessionManager {

    public record Session(String token, String username, String csrfToken, long expiresAt) {
    }

    private final String cookieName;
    private final long timeoutMillis;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public SessionManager(String cookieName, int timeoutMinutes) {
        this.cookieName = cookieName;
        this.timeoutMillis = timeoutMinutes * 60_000L;
    }

    public Session create(String username) {
        byte[] tokenBytes = new byte[32];
        byte[] csrfBytes = new byte[32];
        random.nextBytes(tokenBytes);
        random.nextBytes(csrfBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String csrfToken = Base64.getUrlEncoder().withoutPadding().encodeToString(csrfBytes);
        Session session = new Session(token, username, csrfToken, System.currentTimeMillis() + timeoutMillis);
        sessions.put(token, session);
        cleanup();
        return session;
    }

    public Session get(HttpExchange exchange) {
        String token = HttpUtil.cookie(exchange, cookieName);
        if (token == null || token.isBlank()) {
            return null;
        }
        Session session = sessions.get(token);
        if (session == null) {
            return null;
        }
        if (session.expiresAt() <= System.currentTimeMillis()) {
            sessions.remove(token);
            return null;
        }
        return session;
    }

    public void invalidate(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public void setCookie(HttpExchange exchange, Session session) {
        HttpUtil.setCookie(exchange, cookieName, session.token(), (int) (timeoutMillis / 1000));
    }

    public void clearCookie(HttpExchange exchange) {
        HttpUtil.clearCookie(exchange, cookieName);
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        sessions.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
    }
}
