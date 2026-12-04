package com.xiaoying.xiaovote.db.model;

public record VoteCenterEntry(
        Vote vote,
        Ballot ballot,
        boolean optedOut,
        boolean canVote
) {
}
