package com.xiaoying.xiaovote.web.dto;

public record VoteSummary(
        long id,
        String title,
        String type,
        String status,
        boolean allowAnonymous,
        boolean allowRevote,
        int optionCount,
        long createdAt,
        Long publishedAt,
        Long endAt,
        Long closedAt,
        int participants,
        int voters,
        int abstainCount,
        int anonymousCount
) {
}
