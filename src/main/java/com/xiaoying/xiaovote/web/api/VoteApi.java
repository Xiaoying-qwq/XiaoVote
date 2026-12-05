package com.xiaoying.xiaovote.web.api;

import com.sun.net.httpserver.HttpExchange;
import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.db.model.VoteType;
import com.xiaoying.xiaovote.service.VoteDraft;
import com.xiaoying.xiaovote.service.VoteException;
import com.xiaoying.xiaovote.web.ApiException;
import com.xiaoying.xiaovote.web.HttpUtil;
import com.xiaoying.xiaovote.web.VoteWebMapper;
import com.xiaoying.xiaovote.web.dto.BallotView;
import com.xiaoying.xiaovote.web.dto.DeadlineRequest;
import com.xiaoying.xiaovote.web.dto.OptionStat;
import com.xiaoying.xiaovote.web.dto.VoteDetail;
import com.xiaoying.xiaovote.web.dto.VoteRequest;
import com.xiaoying.xiaovote.web.dto.VoteSummary;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public final class VoteApi {

    private final XiaoVotePlugin plugin;

    public VoteApi(XiaoVotePlugin plugin) {
        this.plugin = plugin;
    }

    public void list(HttpExchange exchange) throws IOException {
        requireMethod(exchange, "GET");
        VoteStatus status = parseStatus(HttpUtil.query(exchange, "status"));
        List<VoteSummary> summaries = new ArrayList<>();
        for (Vote vote : plugin.getVoteService().list(status)) {
            try {
                VoteStats stats = plugin.getVoteService().stats(vote.id());
                summaries.add(VoteWebMapper.summary(stats));
            } catch (VoteException ignored) {
            }
        }
        HttpUtil.sendJson(exchange, 200, Map.of("votes", summaries));
    }

    public void create(HttpExchange exchange, String username) throws IOException {
        requireMethod(exchange, "POST");
        VoteRequest request = HttpUtil.readJson(exchange, VoteRequest.class);
        VoteDraft draft = toDraft(request, username);
        Vote vote = plugin.getVoteService().create(draft);
        VoteStats stats = plugin.getVoteService().stats(vote.id());
        HttpUtil.sendJson(exchange, 201, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void get(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "GET");
        VoteStats stats = statsOr404(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void update(HttpExchange exchange, long id, String username) throws IOException {
        requireMethod(exchange, "PUT");
        VoteRequest request = HttpUtil.readJson(exchange, VoteRequest.class);
        VoteDraft draft = toDraft(request, username);
        plugin.getVoteService().updateDraft(id, draft);
        VoteStats stats = plugin.getVoteService().stats(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void publish(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "POST");
        plugin.getVoteService().publish(id);
        VoteStats stats = plugin.getVoteService().stats(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void close(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "POST");
        plugin.getVoteService().close(id);
        VoteStats stats = plugin.getVoteService().stats(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void updateDeadline(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "PUT");
        DeadlineRequest request = HttpUtil.readJson(exchange, DeadlineRequest.class);
        plugin.getVoteService().updateDeadline(id, request.endAt());
        VoteStats stats = plugin.getVoteService().stats(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void delete(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "DELETE");
        plugin.getVoteService().delete(id);
        HttpUtil.sendEmpty(exchange, 204);
    }

    public void stats(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "GET");
        VoteStats stats = statsOr404(id);
        HttpUtil.sendJson(exchange, 200, Map.of("vote", VoteWebMapper.detail(stats)));
    }

    public void exportCsv(HttpExchange exchange, long id) throws IOException {
        requireMethod(exchange, "GET");
        VoteStats stats = statsOr404(id);
        VoteDetail detail = VoteWebMapper.detail(stats);
        byte[] bytes = ("\uFEFF" + buildCsv(detail)).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"xiaovote-" + id + ".csv\"");
        HttpUtil.sendBytes(exchange, 200, "text/csv; charset=utf-8", bytes, "no-store");
    }

    private VoteDraft toDraft(VoteRequest request, String username) {
        VoteType type = VoteType.parse(request.type());
        if (type == null) {
            throw new ApiException(400, "投票类型无效");
        }
        return new VoteDraft(
                request.title(),
                request.body(),
                type,
                Boolean.TRUE.equals(request.allowAnonymous()),
                Boolean.TRUE.equals(request.allowRevote()),
                Boolean.TRUE.equals(request.colorCodes()),
                request.redText(),
                request.blueText(),
                request.endAt(),
                request.options(),
                username
        );
    }

    private VoteStats statsOr404(long id) {
        Vote vote = plugin.getVoteService().find(id);
        if (vote == null) {
            throw new ApiException(404, "投票不存在或已被删除");
        }
        return plugin.getVoteService().stats(id);
    }

    private static VoteStatus parseStatus(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value)) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "draft" -> VoteStatus.DRAFT;
            case "active" -> VoteStatus.ACTIVE;
            case "closed" -> VoteStatus.CLOSED;
            default -> throw new ApiException(400, "无效的投票状态");
        };
    }

    private static String buildCsv(VoteDetail detail) {
        StringBuilder builder = new StringBuilder();
        builder.append("field,value\n");
        builder.append("id,").append(csv(detail.id())).append('\n');
        builder.append("title,").append(csv(detail.title())).append('\n');
        builder.append("type,").append(csv(detail.type())).append('\n');
        builder.append("status,").append(csv(detail.status())).append('\n');
        builder.append("allow_anonymous,").append(detail.allowAnonymous()).append('\n');
        builder.append("allow_revote,").append(detail.allowRevote()).append('\n');
        builder.append("color_codes,").append(detail.colorCodes()).append('\n');
        builder.append("created_at,").append(csv(detail.createdAt())).append('\n');
        builder.append("published_at,").append(csv(detail.publishedAt())).append('\n');
        builder.append("end_at,").append(csv(detail.endAt())).append('\n');
        builder.append("closed_at,").append(csv(detail.closedAt())).append('\n');
        builder.append("participants,").append(detail.participants()).append('\n');
        builder.append("voters,").append(detail.voters()).append('\n');
        builder.append("abstain_count,").append(detail.abstainCount()).append('\n');
        builder.append("anonymous_count,").append(detail.anonymousCount()).append('\n');
        builder.append('\n');
        builder.append("option_id,label,count,percentage\n");
        for (OptionStat option : detail.options()) {
            builder.append(csv(option.id())).append(',')
                    .append(csv(option.label())).append(',')
                    .append(option.count()).append(',')
                    .append(option.percentage()).append('\n');
        }
        builder.append('\n');
        builder.append("ballot_uuid,player_name,abstained,option_ids,created_at\n");
        for (BallotView ballot : detail.ballots()) {
            builder.append(csv(ballot.uuid())).append(',')
                    .append(csv(ballot.name())).append(',')
                    .append(ballot.abstained()).append(',')
                    .append(csv(ballot.optionIds().stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining("|"))))
                    .append(',')
                    .append(csv(ballot.createdAt())).append('\n');
        }
        return builder.toString();
    }

    private static String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private static void requireMethod(HttpExchange exchange, String method) {
        if (!method.equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(405, "Method Not Allowed");
        }
    }
}
