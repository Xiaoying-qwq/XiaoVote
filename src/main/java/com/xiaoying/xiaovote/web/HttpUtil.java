package com.xiaoying.xiaovote.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class HttpUtil {

    public static final int MAX_BODY_BYTES = 1024 * 1024;
    public static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private HttpUtil() {
    }

    public static void securityHeaders(HttpExchange exchange) {
        var headers = exchange.getResponseHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Permissions-Policy", "geolocation=(), microphone=(), camera=()");
        headers.set("Content-Security-Policy",
                "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; "
                        + "connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
    }

    public static void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        sendBytes(exchange, status, "application/json; charset=utf-8", bytes, "no-store");
    }

    public static void sendEmpty(HttpExchange exchange, int status) throws IOException {
        securityHeaders(exchange);
        exchange.sendResponseHeaders(status, -1);
    }

    public static void sendBytes(HttpExchange exchange, int status, String contentType,
                                 byte[] bytes, String cacheControl) throws IOException {
        securityHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", cacheControl);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public static String readBody(HttpExchange exchange) throws IOException {
        String lengthHeader = exchange.getRequestHeaders().getFirst("Content-Length");
        if (lengthHeader != null) {
            try {
                long length = Long.parseLong(lengthHeader);
                if (length > MAX_BODY_BYTES) {
                    throw new ApiException(413, "请求体过大");
                }
            } catch (NumberFormatException ignored) {
            }
        }
        try (InputStream input = exchange.getRequestBody()) {
            byte[] bytes = input.readAllBytes();
            if (bytes.length > MAX_BODY_BYTES) {
                throw new ApiException(413, "请求体过大");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    public static <T> T readJson(HttpExchange exchange, Class<T> type) throws IOException {
        String body = readBody(exchange);
        if (body.isBlank()) {
            throw new ApiException(400, "请求体不能为空");
        }
        try {
            T value = GSON.fromJson(body, type);
            if (value == null) {
                throw new ApiException(400, "请求体格式错误");
            }
            return value;
        } catch (JsonSyntaxException e) {
            throw new ApiException(400, "JSON 格式错误");
        }
    }

    public static String query(HttpExchange exchange, String key) {
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int index = pair.indexOf('=');
            String rawKey = index >= 0 ? pair.substring(0, index) : pair;
            String rawValue = index >= 0 ? pair.substring(index + 1) : "";
            if (decode(rawKey).equals(key)) {
                return decode(rawValue);
            }
        }
        return null;
    }

    public static Map<String, String> cookies(HttpExchange exchange) {
        Map<String, String> result = new HashMap<>();
        String header = exchange.getRequestHeaders().getFirst("Cookie");
        if (header == null) {
            return result;
        }
        for (String part : header.split(";")) {
            String trimmed = part.trim();
            int index = trimmed.indexOf('=');
            if (index > 0) {
                result.put(trimmed.substring(0, index), trimmed.substring(index + 1));
            }
        }
        return result;
    }

    public static String cookie(HttpExchange exchange, String name) {
        return cookies(exchange).get(name);
    }

    public static void setCookie(HttpExchange exchange, String name, String value, int maxAgeSeconds) {
        exchange.getResponseHeaders().add("Set-Cookie",
                name + "=" + value + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAgeSeconds);
    }

    public static void clearCookie(HttpExchange exchange, String name) {
        exchange.getResponseHeaders().add("Set-Cookie",
                name + "=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");
    }

    public static String remoteIp(HttpExchange exchange) {
        return exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    public static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
