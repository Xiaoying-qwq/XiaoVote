package com.xiaoying.xiaovote.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

public final class PlayerRepository {

    private final Database db;

    public PlayerRepository(Database db) {
        this.db = db;
    }

    public void upsert(Connection connection, UUID playerUuid, String playerName, long now) throws SQLException {
        String table = db.table("players");
        String sql;
        if (db.isMysql()) {
            sql = "INSERT INTO " + table + " (player_uuid, player_name, last_seen) VALUES (?, ?, ?)"
                    + " ON DUPLICATE KEY UPDATE player_name = VALUES(player_name), last_seen = VALUES(last_seen)";
        } else {
            sql = "INSERT INTO " + table + " (player_uuid, player_name, last_seen) VALUES (?, ?, ?)"
                    + " ON CONFLICT(player_uuid) DO UPDATE SET player_name = excluded.player_name, last_seen = excluded.last_seen";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid.toString());
            statement.setString(2, playerName);
            statement.setLong(3, now);
            statement.executeUpdate();
        }
    }

    public int count(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + db.table("players"));
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }
}
