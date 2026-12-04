package com.xiaoying.xiaovote.web.dto;

import java.util.List;

public record BallotView(
        String uuid,
        String name,
        boolean anonymous,
        boolean abstained,
        List<Long> optionIds,
        long createdAt
) {
}
