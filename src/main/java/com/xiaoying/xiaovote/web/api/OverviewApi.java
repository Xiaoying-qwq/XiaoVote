package com.xiaoying.xiaovote.web.api;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.web.ApiException;
import com.xiaoying.xiaovote.web.HttpUtil;
import com.xiaoying.xiaovote.web.VoteWebMapper;
import com.xiaoying.xiaovote.web.dto.Overview;
import com.xiaoying.xiaovote.web.dto.VoteSummary;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class OverviewApi {

    private final XiaoVotePlugin plugin;

    public OverviewApi(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    public void handle(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");

        int totalVotes = plugin.getVoteService().countAll();
        int draftVotes = plugin.getVoteService().count(VoteStatus.DRAFT);
        int activeVotes = plugin.getVoteService().count(VoteStatus.ACTIVE);
        int closedVotes = plugin.getVoteService().count(VoteStatus.CLOSED);
        int totalBallots = plugin.getVoteService().countTotalBallots();
        int totalOptOuts = plugin.getOptOutService().count();
        int knownPlayers = plugin.getVoteService().countKnownPlayers();

        List<Vote> votes = plugin.getVoteService().list(null);
        List<VoteSummary> recent = new ArrayList<>();
        for (int i = 0; i < votes.size() && i < 5; i++) {
            Vote vote = votes.get(i);
            VoteStats stats = plugin.getVoteService().stats(vote.id());
            recent.add(VoteWebMapper.summary(stats));
        }

        HttpUtil.sendJson(exchange, 200, new Overview(
                totalVotes, draftVotes, activeVotes, closedVotes,
                totalBallots, totalOptOuts, knownPlayers, recent
        ));
    }

    private static void requireMethod(HttpExchange exchange, String method) {
        if (!method.equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(405, "Method Not Allowed");
        }
    }
}
