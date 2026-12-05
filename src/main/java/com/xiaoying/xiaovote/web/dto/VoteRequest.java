package com.xiaoying.xiaovote.web.dto;

import java.util.List;

public record VoteRequest(
        String title,
        String body,
        String type,
        List<String> options,
        String redText,
        String blueText,
        Boolean allowAnonymous,
        Boolean allowRevote,
        Boolean colorCodes,
        Long endAt
) {

    public VoteRequest {
        options = options == null
                ? List.of()
                : options.stream().map(option -> option == null ? "" : option).toList();
    }
}
