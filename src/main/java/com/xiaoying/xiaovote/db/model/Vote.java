package com.xiaoying.xiaovote.db.model;

import java.util.List;

public record Vote(
        long id,
        String title,
        String body,
        VoteType type,
        boolean allowAnonymous,
        boolean allowRevote,
        boolean colorCodes,
        VoteStatus status,
        String redText,
        String blueText,
        String createdBy,
        long createdAt,
        Long publishedAt,
        Long endAt,
        Long closedAt,
        List<VoteOption> options
) {

    public Vote {
        options = options == null ? List.of() : List.copyOf(options);
    }

    public boolean isRedBlue() {
        return type == VoteType.RED_BLUE;
    }

    public boolean isActive() {
        return status == VoteStatus.ACTIVE;
    }

    public boolean isClosed() {
        return status == VoteStatus.CLOSED;
    }

    public boolean isDraft() {
        return status == VoteStatus.DRAFT;
    }

    public VoteOption optionById(long optionId) {
        for (VoteOption option : options) {
            if (option.id() == optionId) {
                return option;
            }
        }
        return null;
    }

    public VoteOption redOption() {
        return options.isEmpty() ? null : options.getFirst();
    }

    public VoteOption blueOption() {
        return options.size() < 2 ? null : options.get(1);
    }

    public List<Long> optionIds() {
        return options.stream().map(VoteOption::id).toList();
    }
}
