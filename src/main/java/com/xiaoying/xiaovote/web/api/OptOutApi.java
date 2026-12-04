package com.xiaoying.xiaovote.web.api;

import com.sun.net.httpserver.HttpExchange;
import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.web.ApiException;
import com.xiaoying.xiaovote.web.HttpUtil;
import com.xiaoying.xiaovote.web.VoteWebMapper;
import com.xiaoying.xiaovote.web.dto.OptOutView;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OptOutApi {

    private final XiaoVotePlugin plugin;

    public OptOutApi(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    public void list(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        List<OptOutView> optOuts = plugin.getOptOutService().list().stream()
                .map(VoteWebMapper::optOut)
                .toList();
        HttpUtil.sendJson(exchange, 200, Map.of("optouts", optOuts));
    }

    public void remove(HttpExchange exchange, String uuidText) throws IOException {
        requireMethod(exchange, "DELETE");
        UUID uuid;
        try {
            uuid = UUID.fromString(HttpUtil.decode(uuidText));
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, "无效的玩家 UUID");
        }
        plugin.getOptOutService().remove(uuid);
        HttpUtil.sendEmpty(exchange, 204);
    }

    private static void requireMethod(HttpExchange exchange, String method) {
        if (!method.equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(405, "Method Not Allowed");
        }
    }
}
