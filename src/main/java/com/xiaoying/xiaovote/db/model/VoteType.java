package com.xiaoying.xiaovote.db.model;

import java.util.Locale;

public enum VoteType {
    SINGLE,
    MULTI,
    RED_BLUE;

    public static VoteType parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static VoteType from(String value) {
        VoteType type = parse(value);
        return type == null ? SINGLE : type;
    }
}
