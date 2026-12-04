package com.xiaoying.xiaovote.db.model;

import java.util.List;
import java.util.UUID;

public record Ballot(
        long id,
        long voteId,
        UUID playerUuid,
        String playerName,
        boolean anonymous,
        boolean abstained,
        long createdAt,
        long updatedAt,
        List<Long> optionIds
) {

    public Ballot {
        optionIds = optionIds == null ? List.of() : List.copyOf(optionIds);
    }

    public boolean hasOption(long optionId) {
        return optionIds.contains(optionId);
    }
}
