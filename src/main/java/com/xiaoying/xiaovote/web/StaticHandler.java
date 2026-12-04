package com.xiaoying.xiaovote.web;

import com.sun.net.httpserver.HttpExchange;
import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.web.dto.ApiError;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class StaticHandler {

    private final XiaoVotePlugin plugin;
    private final Map<String, byte[]> cache = new ConcurrentHashMap<>();

    public StaticHandler(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpUtil.sendJson(exchange, 405, new ApiError("Method Not Allowed"));
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String resourcePath;
        String contentType;
        String cacheControl;

        if (path.equals("/") || path.equals("/index.html")) {
            resourcePath = "web/index.html";
            contentType = "text/html; charset=utf-8";
            cacheControl = "no-cache";
        } else if (path.equals("/login") || path.equals("/login.html")) {
            resourcePath = "web/login.html";
            contentType = "text/html; charset=utf-8";
            cacheControl = "no-cache";
        } else if (path.equals("/favicon.ico") || path.equals("/favicon.svg")) {
            resourcePath = "web/assets/logo-simple.png";
            contentType = "image/png";
            cacheControl = "public, max-age=3600";
        } else if (path.startsWith("/assets/") && !path.contains("..") && !path.contains("\\")) {
            resourcePath = "web" + path;
            contentType = contentType(path);
            cacheControl = "public, max-age=3600";
        } else {
            HttpUtil.sendJson(exchange, 404, new ApiError("Not Found"));
            return;
        }

        byte[] bytes = cache.computeIfAbsent(resourcePath, this::readResource);
        if (bytes == null) {
            HttpUtil.sendJson(exchange, 404, new ApiError("Not Found"));
            return;
        }
        HttpUtil.sendBytes(exchange, 200, contentType, bytes, cacheControl);
    }

    private byte[] readResource(String path) {
        try (InputStream input = plugin.getResource(path)) {
            return input == null ? null : input.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    private static String contentType(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (lower.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (lower.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".ico")) {
            return "image/x-icon";
        }
        if (lower.endsWith(".json")) {
            return "application/json; charset=utf-8";
        }
        return "application/octet-stream";
    }
}
