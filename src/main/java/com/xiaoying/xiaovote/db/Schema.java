package com.xiaoying.xiaovote.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Schema {

    private Schema() {
    }

    public static void create(Connection connection, boolean mysql, String prefix) throws SQLException {
        List<String> statements = new ArrayList<>();
        String votes = prefix + "votes";
        String options = prefix + "options";
        String ballots = prefix + "ballots";
        String selections = prefix + "ballot_selections";
        String optouts = prefix + "optouts";
        String players = prefix + "players";

        if (mysql) {
            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        title VARCHAR(255) NOT NULL,
                        body LONGTEXT NOT NULL,
                        type VARCHAR(16) NOT NULL,
                        allow_anonymous TINYINT(1) NOT NULL DEFAULT 0,
                        allow_revote TINYINT(1) NOT NULL DEFAULT 0,
                        color_codes TINYINT(1) NOT NULL DEFAULT 0,
                        status VARCHAR(16) NOT NULL,
                        red_text TEXT NULL,
                        blue_text TEXT NULL,
                        created_by VARCHAR(64) NULL,
                        created_at BIGINT NOT NULL,
                        published_at BIGINT NULL,
                        end_at BIGINT NULL,
                        closed_at BIGINT NULL,
                        PRIMARY KEY (id),
                        KEY idx_%svotes_status (status)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(votes, prefix));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        vote_id BIGINT NOT NULL,
                        position INT NOT NULL,
                        label VARCHAR(255) NOT NULL,
                        PRIMARY KEY (id),
                        KEY idx_%soptions_vote (vote_id),
                        CONSTRAINT fk_%soptions_vote FOREIGN KEY (vote_id) REFERENCES %s (id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(options, prefix, prefix, votes));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        vote_id BIGINT NOT NULL,
                        player_uuid VARCHAR(36) NOT NULL,
                        player_name VARCHAR(32) NOT NULL,
                        anonymous TINYINT(1) NOT NULL DEFAULT 0,
                        abstained TINYINT(1) NOT NULL DEFAULT 0,
                        created_at BIGINT NOT NULL,
                        updated_at BIGINT NOT NULL,
                        PRIMARY KEY (id),
                        UNIQUE KEY uq_%sballots_vote_player (vote_id, player_uuid),
                        KEY idx_%sballots_player (player_uuid),
                        CONSTRAINT fk_%sballots_vote FOREIGN KEY (vote_id) REFERENCES %s (id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(ballots, prefix, prefix, prefix, votes));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        ballot_id BIGINT NOT NULL,
                        option_id BIGINT NOT NULL,
                        PRIMARY KEY (ballot_id, option_id),
                        CONSTRAINT fk_%sselections_ballot FOREIGN KEY (ballot_id) REFERENCES %s (id) ON DELETE CASCADE,
                        CONSTRAINT fk_%sselections_option FOREIGN KEY (option_id) REFERENCES %s (id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(selections, prefix, ballots, prefix, options));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid VARCHAR(36) NOT NULL,
                        player_name VARCHAR(32) NOT NULL,
                        created_at BIGINT NOT NULL,
                        PRIMARY KEY (player_uuid)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(optouts));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid VARCHAR(36) NOT NULL,
                        player_name VARCHAR(32) NOT NULL,
                        last_seen BIGINT NOT NULL,
                        PRIMARY KEY (player_uuid)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """.formatted(players));
        } else {
            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        title TEXT NOT NULL,
                        body TEXT NOT NULL,
                        type TEXT NOT NULL,
                        allow_anonymous INTEGER NOT NULL DEFAULT 0,
                        allow_revote INTEGER NOT NULL DEFAULT 0,
                        color_codes INTEGER NOT NULL DEFAULT 0,
                        status TEXT NOT NULL,
                        red_text TEXT,
                        blue_text TEXT,
                        created_by TEXT,
                        created_at INTEGER NOT NULL,
                        published_at INTEGER,
                        end_at INTEGER,
                        closed_at INTEGER
                    )
                    """.formatted(votes));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        vote_id INTEGER NOT NULL,
                        position INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        FOREIGN KEY (vote_id) REFERENCES %s (id) ON DELETE CASCADE
                    )
                    """.formatted(options, votes));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        vote_id INTEGER NOT NULL,
                        player_uuid TEXT NOT NULL,
                        player_name TEXT NOT NULL,
                        anonymous INTEGER NOT NULL DEFAULT 0,
                        abstained INTEGER NOT NULL DEFAULT 0,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL,
                        UNIQUE (vote_id, player_uuid),
                        FOREIGN KEY (vote_id) REFERENCES %s (id) ON DELETE CASCADE
                    )
                    """.formatted(ballots, votes));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        ballot_id INTEGER NOT NULL,
                        option_id INTEGER NOT NULL,
                        PRIMARY KEY (ballot_id, option_id),
                        FOREIGN KEY (ballot_id) REFERENCES %s (id) ON DELETE CASCADE,
                        FOREIGN KEY (option_id) REFERENCES %s (id) ON DELETE CASCADE
                    )
                    """.formatted(selections, ballots, options));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid TEXT NOT NULL PRIMARY KEY,
                        player_name TEXT NOT NULL,
                        created_at INTEGER NOT NULL
                    )
                    """.formatted(optouts));

            statements.add("""
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid TEXT NOT NULL PRIMARY KEY,
                        player_name TEXT NOT NULL,
                        last_seen INTEGER NOT NULL
                    )
                    """.formatted(players));

            statements.add("CREATE INDEX IF NOT EXISTS idx_" + prefix + "votes_status ON " + votes + " (status)");
            statements.add("CREATE INDEX IF NOT EXISTS idx_" + prefix + "options_vote ON " + options + " (vote_id)");
            statements.add("CREATE INDEX IF NOT EXISTS idx_" + prefix + "ballots_vote ON " + ballots + " (vote_id)");
            statements.add("CREATE INDEX IF NOT EXISTS idx_" + prefix + "ballots_player ON " + ballots + " (player_uuid)");
        }

        try (Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
        ensureColorCodesColumn(connection, mysql, votes);
    }

    private static void ensureColorCodesColumn(Connection connection, boolean mysql, String votes) throws SQLException {
        String sql = "ALTER TABLE " + votes + " ADD COLUMN color_codes "
                + (mysql ? "TINYINT(1) NOT NULL DEFAULT 0" : "INTEGER NOT NULL DEFAULT 0");
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            String message = e.getMessage();
            if (message == null || !message.toLowerCase(Locale.ROOT).contains("duplicate column")) {
                throw e;
            }
        }
    }
}
