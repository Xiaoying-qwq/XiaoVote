package com.xiaoying.xiaovote.db;

import com.xiaoying.xiaovote.db.model.Ballot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BallotRepository {

    private final Database db;

    public BallotRepository(Database db) {
        this.db = db;
    }

    public Ballot find(Connection connection, long voteId, UUID playerUuid) throws SQLException {
        String sql = "SELECT * FROM " + db.table("ballots") + " WHERE vote_id = ? AND player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, voteId);
            statement.setString(2, playerUuid.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return mapBallot(resultSet, loadOptionIds(connection, resultSet.getLong("id")));
            }
        }
    }

    public List<Ballot> findByVote(Connection connection, long voteId) throws SQLException {
        String sql = "SELECT * FROM " + db.table("ballots") + " WHERE vote_id = ? ORDER BY created_at ASC, id ASC";
        List<Ballot> ballots = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, voteId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ballots.add(mapBallot(resultSet, loadOptionIds(connection, resultSet.getLong("id"))));
                }
            }
        }
        return ballots;
    }

    public long upsert(Connection connection, long voteId, UUID playerUuid, String playerName,
                       boolean anonymous, boolean abstained, List<Long> optionIds, long now) throws SQLException {
        Long existingId = findId(connection, voteId, playerUuid);
        long ballotId;
        if (existingId != null) {
            String sql = "UPDATE " + db.table("ballots")
                    + " SET player_name = ?, anonymous = ?, abstained = ?, updated_at = ? WHERE id = ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerName);
                statement.setBoolean(2, anonymous);
                statement.setBoolean(3, abstained);
                statement.setLong(4, now);
                statement.setLong(5, existingId);
                statement.executeUpdate();
            }
            ballotId = existingId;
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM " + db.table("ballot_selections") + " WHERE ballot_id = ?")) {
                statement.setLong(1, ballotId);
                statement.executeUpdate();
            }
        } else {
            String sql = "INSERT INTO " + db.table("ballots")
                    + " (vote_id, player_uuid, player_name, anonymous, abstained, created_at, updated_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setLong(1, voteId);
                statement.setString(2, playerUuid.toString());
                statement.setString(3, playerName);
                statement.setBoolean(4, anonymous);
                statement.setBoolean(5, abstained);
                statement.setLong(6, now);
                statement.setLong(7, now);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("保存选票失败：没有返回自增 ID");
                    }
                    ballotId = keys.getLong(1);
                }
            }
        }

        if (!abstained && !optionIds.isEmpty()) {
            String sql = "INSERT INTO " + db.table("ballot_selections") + " (ballot_id, option_id) VALUES (?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (Long optionId : optionIds) {
                    statement.setLong(1, ballotId);
                    statement.setLong(2, optionId);
                    statement.addBatch();
                }
                statement.executeBatch();
            }
        }
        return ballotId;
    }

    public int countByVote(Connection connection, long voteId) throws SQLException {
        return count(connection, "SELECT COUNT(*) FROM " + db.table("ballots") + " WHERE vote_id = ?", voteId);
    }

    public int countAbstain(Connection connection, long voteId) throws SQLException {
        return count(connection, "SELECT COUNT(*) FROM " + db.table("ballots")
                + " WHERE vote_id = ? AND abstained = 1", voteId);
    }

    public int countAnonymous(Connection connection, long voteId) throws SQLException {
        return count(connection, "SELECT COUNT(*) FROM " + db.table("ballots")
                + " WHERE vote_id = ? AND anonymous = 1", voteId);
    }

    public int countAll(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + db.table("ballots"));
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    private Long findId(Connection connection, long voteId, UUID playerUuid) throws SQLException {
        String sql = "SELECT id FROM " + db.table("ballots") + " WHERE vote_id = ? AND player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, voteId);
            statement.setString(2, playerUuid.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong(1) : null;
            }
        }
    }

    private List<Long> loadOptionIds(Connection connection, long ballotId) throws SQLException {
        String sql = "SELECT option_id FROM " + db.table("ballot_selections")
                + " WHERE ballot_id = ? ORDER BY option_id ASC";
        List<Long> optionIds = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ballotId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    optionIds.add(resultSet.getLong(1));
                }
            }
        }
        return optionIds;
    }

    private Ballot mapBallot(ResultSet resultSet, List<Long> optionIds) throws SQLException {
        return new Ballot(
                resultSet.getLong("id"),
                resultSet.getLong("vote_id"),
                UUID.fromString(resultSet.getString("player_uuid")),
                resultSet.getString("player_name"),
                resultSet.getBoolean("anonymous"),
                resultSet.getBoolean("abstained"),
                resultSet.getLong("created_at"),
                resultSet.getLong("updated_at"),
                optionIds
        );
    }

    private int count(Connection connection, String sql, long voteId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, voteId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }
}
