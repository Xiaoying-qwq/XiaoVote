package com.xiaoying.xiaovote.db.model;

import java.util.Locale;

public enum VoteStatus {
    DRAFT,
    ACTIVE,
    CLOSED;

    public static VoteStatus parse(String value) {
        if (value == null) {
            return DRAFT;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return DRAFT;
        }
    }
}
