package com.xiaoying.xiaovote.service;

import com.xiaoying.xiaovote.db.Database;
import com.xiaoying.xiaovote.db.OptOutRepository;
import com.xiaoying.xiaovote.db.model.OptOut;

import java.util.List;
import java.util.UUID;

public final class OptOutService {

    private final Database database;
    private final OptOutRepository repository;

    public OptOutService(Database database, OptOutRepository repository) {
        this.database = database;
        this.repository = repository;
    }

    public void add(UUID playerUuid, String playerName) {
        long now = System.currentTimeMillis();
        database.call(connection -> {
            repository.add(connection, playerUuid, safeName(playerName), now);
            return null;
        });
    }

    public void remove(UUID playerUuid) {
        database.call(connection -> {
            repository.remove(connection, playerUuid);
            return null;
        });
    }

    public boolean isOptedOut(UUID playerUuid) {
        return database.call(connection -> repository.exists(connection, playerUuid));
    }

    public List<OptOut> list() {
        return database.call(repository::list);
    }

    public int count() {
        return database.call(repository::count);
    }

    private static String safeName(String playerName) {
        if (playerName == null || playerName.isBlank()) {
            return "未知";
        }
        return playerName.length() > 32 ? playerName.substring(0, 32) : playerName;
    }
}
