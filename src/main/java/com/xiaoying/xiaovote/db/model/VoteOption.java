package com.xiaoying.xiaovote.db.model;

public record VoteOption(long id, long voteId, int position, String label) {
}
