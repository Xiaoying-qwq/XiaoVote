package com.xiaoying.xiaovote.db;

import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteOption;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.db.model.VoteType;
import com.xiaoying.xiaovote.service.VoteDraft;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class VoteRepository {

    private final Database db;

    public VoteRepository(Database db) {
        this.db = db;
    }

    public long insert(Connection connection, VoteDraft draft, long now) throws SQLException {
        String sql = "INSERT INTO " + db.table("votes")
                + " (title, body, type, allow_anonymous, allow_revote, color_codes, status, red_text, blue_text, created_by, created_at, published_at, end_at, closed_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, NULL)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, draft.title());
            statement.setString(2, draft.body());
            statement.setString(3, draft.type().name());
            statement.setBoolean(4, draft.allowAnonymous());
            statement.setBoolean(5, draft.allowRevote());
            statement.setBoolean(6, draft.colorCodes());
            statement.setString(7, VoteStatus.DRAFT.name());
            statement.setString(8, draft.redText());
            statement.setString(9, draft.blueText());
            statement.setString(10, draft.createdBy());
            statement.setLong(11, now);
            setNullableLong(statement, 12, draft.endAt());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        throw new SQLException("创建投票失败：没有返回自增 ID");
    }

    public void insertOptions(Connection connection, long voteId, List<String> labels) throws SQLException {
        if (labels.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO " + db.table("options") + " (vote_id, position, label) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < labels.size(); i++) {
                statement.setLong(1, voteId);
                statement.setInt(2, i);
                statement.setString(3, labels.get(i));
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public Vote findById(Connection connection, long id) throws SQLException {
        String sql = "SELECT * FROM " + db.table("votes") + " WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return mapVote(resultSet, findOptions(connection, id));
            }
        }
    }

    public List<Vote> findAll(Connection connection, VoteStatus status) throws SQLException {
        String sql = "SELECT * FROM " + db.table("votes")
                + (status == null ? "" : " WHERE status = ?")
                + " ORDER BY created_at DESC, id DESC";
        List<Vote> votes = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (status != null) {
                statement.setString(1, status.name());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    long id = resultSet.getLong("id");
                    votes.add(mapVote(resultSet, findOptions(connection, id)));
                }
            }
        }
        return votes;
    }

    public List<Vote> findActiveWithoutBallot(Connection connection, UUID playerUuid) throws SQLException {
        String sql = "SELECT v.* FROM " + db.table("votes") + " v"
                + " WHERE v.status = ?"
                + " AND NOT EXISTS (SELECT 1 FROM " + db.table("ballots")
                + " b WHERE b.vote_id = v.id AND b.player_uuid = ?)"
                + " ORDER BY COALESCE(v.published_at, v.created_at) DESC, v.id DESC";
        List<Vote> votes = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, VoteStatus.ACTIVE.name());
            statement.setString(2, playerUuid.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    long id = resultSet.getLong("id");
                    votes.add(mapVote(resultSet, findOptions(connection, id)));
                }
            }
        }
        return votes;
    }

    public void updateDraft(Connection connection, long id, VoteDraft draft) throws SQLException {
        String sql = "UPDATE " + db.table("votes")
                + " SET title = ?, body = ?, type = ?, allow_anonymous = ?, allow_revote = ?, color_codes = ?,"
                + " red_text = ?, blue_text = ?, end_at = ?"
                + " WHERE id = ? AND status = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, draft.title());
            statement.setString(2, draft.body());
            statement.setString(3, draft.type().name());
            statement.setBoolean(4, draft.allowAnonymous());
            statement.setBoolean(5, draft.allowRevote());
            statement.setBoolean(6, draft.colorCodes());
            statement.setString(7, draft.redText());
            statement.setString(8, draft.blueText());
            setNullableLong(statement, 9, draft.endAt());
            statement.setLong(10, id);
            statement.setString(11, VoteStatus.DRAFT.name());
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM " + db.table("options") + " WHERE vote_id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    public int publish(Connection connection, long id, long now) throws SQLException {
        String sql = "UPDATE " + db.table("votes")
                + " SET status = ?, published_at = ? WHERE id = ? AND status = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, VoteStatus.ACTIVE.name());
            statement.setLong(2, now);
            statement.setLong(3, id);
            statement.setString(4, VoteStatus.DRAFT.name());
            return statement.executeUpdate();
        }
    }

    public int close(Connection connection, long id, long now) throws SQLException {
        String sql = "UPDATE " + db.table("votes")
                + " SET status = ?, closed_at = ? WHERE id = ? AND status = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, VoteStatus.CLOSED.name());
            statement.setLong(2, now);
            statement.setLong(3, id);
            statement.setString(4, VoteStatus.ACTIVE.name());
            return statement.executeUpdate();
        }
    }

    public int updateDeadline(Connection connection, long id, Long endAt) throws SQLException {
        String sql = "UPDATE " + db.table("votes")
                + " SET end_at = ? WHERE id = ? AND status IN (?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setNullableLong(statement, 1, endAt);
            statement.setLong(2, id);
            statement.setString(3, VoteStatus.DRAFT.name());
            statement.setString(4, VoteStatus.ACTIVE.name());
            return statement.executeUpdate();
        }
    }

    public void delete(Connection connection, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM " + db.table("votes") + " WHERE id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    public int count(Connection connection, VoteStatus status) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + db.table("votes") + " WHERE status = ?")) {
            statement.setString(1, status.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    public int countAll(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + db.table("votes"));
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    public int closeExpired(Connection connection, long now) throws SQLException {
        String sql = "UPDATE " + db.table("votes")
                + " SET status = ?, closed_at = end_at"
                + " WHERE status = ? AND end_at IS NOT NULL AND end_at <= ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, VoteStatus.CLOSED.name());
            statement.setString(2, VoteStatus.ACTIVE.name());
            statement.setLong(3, now);
            return statement.executeUpdate();
        }
    }

    private List<VoteOption> findOptions(Connection connection, long voteId) throws SQLException {
        String sql = "SELECT * FROM " + db.table("options")
                + " WHERE vote_id = ? ORDER BY position ASC, id ASC";
        List<VoteOption> options = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, voteId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    options.add(new VoteOption(
                            resultSet.getLong("id"),
                            resultSet.getLong("vote_id"),
                            resultSet.getInt("position"),
                            resultSet.getString("label")
                    ));
                }
            }
        }
        return options;
    }

    private Vote mapVote(ResultSet resultSet, List<VoteOption> options) throws SQLException {
        return new Vote(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                resultSet.getString("body"),
                VoteType.from(resultSet.getString("type")),
                resultSet.getBoolean("allow_anonymous"),
                resultSet.getBoolean("allow_revote"),
                resultSet.getBoolean("color_codes"),
                VoteStatus.parse(resultSet.getString("status")),
                resultSet.getString("red_text"),
                resultSet.getString("blue_text"),
                resultSet.getString("created_by"),
                resultSet.getLong("created_at"),
                getNullableLong(resultSet, "published_at"),
                getNullableLong(resultSet, "end_at"),
                getNullableLong(resultSet, "closed_at"),
                options
        );
    }

    private static Long getNullableLong(ResultSet resultSet, String column) throws SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private static void setNullableLong(PreparedStatement statement, int index, Long value) throws SQLException {
        if (value == null) {
            statement.setNull(index, java.sql.Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }
}
