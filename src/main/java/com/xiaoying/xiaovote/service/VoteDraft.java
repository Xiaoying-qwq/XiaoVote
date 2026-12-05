package com.xiaoying.xiaovote.service;

import com.xiaoying.xiaovote.db.model.VoteType;

import java.util.List;

public record VoteDraft(
        String title,
        String body,
        VoteType type,
        boolean allowAnonymous,
        boolean allowRevote,
        boolean colorCodes,
        String redText,
        String blueText,
        Long endAt,
        List<String> options,
        String createdBy
) {

    public VoteDraft {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
