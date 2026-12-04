package com.xiaoying.xiaovote.db.model;

import java.util.UUID;

public record OptOut(UUID playerUuid, String playerName, long createdAt) {
}
