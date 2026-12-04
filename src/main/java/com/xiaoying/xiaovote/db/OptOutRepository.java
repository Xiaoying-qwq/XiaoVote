package com.xiaoying.xiaovote.db;

import com.xiaoying.xiaovote.db.model.OptOut;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class OptOutRepository {

    private final Database db;

    public OptOutRepository(Database db) {
        this.db = db;
    }

    public boolean exists(Connection connection, UUID playerUuid) throws SQLException {
        String sql = "SELECT 1 FROM " + db.table("optouts") + " WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    public void add(Connection connection, UUID playerUuid, String playerName, long now) throws SQLException {
        String table = db.table("optouts");
        String sql;
        if (db.isMysql()) {
            sql = "INSERT INTO " + table + " (player_uuid, player_name, created_at) VALUES (?, ?, ?)"
                    + " ON DUPLICATE KEY UPDATE player_name = VALUES(player_name)";
        } else {
            sql = "INSERT INTO " + table + " (player_uuid, player_name, created_at) VALUES (?, ?, ?)"
                    + " ON CONFLICT(player_uuid) DO UPDATE SET player_name = excluded.player_name";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid.toString());
            statement.setString(2, playerName);
            statement.setLong(3, now);
            statement.executeUpdate();
        }
    }

    public void remove(Connection connection, UUID playerUuid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM " + db.table("optouts") + " WHERE player_uuid = ?")) {
            statement.setString(1, playerUuid.toString());
            statement.executeUpdate();
        }
    }

    public List<OptOut> list(Connection connection) throws SQLException {
        String sql = "SELECT * FROM " + db.table("optouts") + " ORDER BY created_at DESC";
        List<OptOut> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                result.add(new OptOut(
                        UUID.fromString(resultSet.getString("player_uuid")),
                        resultSet.getString("player_name"),
                        resultSet.getLong("created_at")
                ));
            }
        }
        return result;
    }

    public int count(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + db.table("optouts"));
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }
}
