package com.xiaoying.xiaovote.web.dto;

import java.util.List;

public record VoteDetail(
        long id,
        String title,
        String body,
        String type,
        String status,
        boolean allowAnonymous,
        boolean allowRevote,
        boolean colorCodes,
        String redText,
        String blueText,
        long createdAt,
        Long publishedAt,
        Long endAt,
        Long closedAt,
        List<OptionStat> options,
        int participants,
        int voters,
        int abstainCount,
        int anonymousCount,
        List<BallotView> ballots
) {
}
