package org.pc.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class DatabaseMigrator {
    private final Connection connection;
    private final List<Migration> migrations;

    public DatabaseMigrator(Connection connection) {
        this(connection, defaultMigrations());
    }

    public DatabaseMigrator(Connection connection, List<Migration> migrations) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.migrations = List.copyOf(Objects.requireNonNull(migrations, "migrations"));
    }

    public void migrate() {
        createVersionTableIfAbsent();
        int currentVersion = currentVersion();
        for (Migration migration : migrations) {
            if (migration.version() > currentVersion) {
                apply(migration);
            }
        }
    }

    public int currentVersion() {
        createVersionTableIfAbsent();
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return resultSet.next() ? resultSet.getInt(1) : 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read local database version", e);
        }
    }

    public void apply(Migration migration) {
        Objects.requireNonNull(migration, "migration");
        createVersionTableIfAbsent();
        boolean previousAutoCommit;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                for (String sql : migration.statements()) {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute(sql);
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO schema_version(version, description, applied_at) VALUES (?, ?, ?)")) {
                    statement.setInt(1, migration.version());
                    statement.setString(2, migration.description());
                    statement.setLong(3, System.currentTimeMillis());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to apply migration " + migration.version(), e);
        }
    }

    public void createVersionTableIfAbsent() {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                    + "version INTEGER PRIMARY KEY, "
                    + "description VARCHAR(255) NOT NULL, "
                    + "applied_at BIGINT NOT NULL"
                    + ")");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create schema version table", e);
        }
    }

    private static List<Migration> defaultMigrations() {
        List<String> statements = new ArrayList<>();
        statements.add("CREATE TABLE IF NOT EXISTS conversations ("
                + "conversation_id VARCHAR(128) PRIMARY KEY, "
                + "type VARCHAR(32), "
                + "title VARCHAR(255), "
                + "avatar_url VARCHAR(2048), "
                + "unread_count INTEGER NOT NULL DEFAULT 0, "
                + "pinned INTEGER NOT NULL DEFAULT 0, "
                + "muted INTEGER NOT NULL DEFAULT 0, "
                + "updated_at BIGINT NOT NULL DEFAULT 0, "
                + "last_message_id VARCHAR(128), "
                + "last_message_client_id VARCHAR(128), "
                + "last_message_sender_id BIGINT NOT NULL DEFAULT 0, "
                + "last_message_sender_name VARCHAR(255), "
                + "last_message_type VARCHAR(32), "
                + "last_message_content TEXT, "
                + "last_message_attachment_id VARCHAR(128), "
                + "last_message_local_path VARCHAR(1024), "
                + "last_message_remote_url VARCHAR(2048), "
                + "last_message_status VARCHAR(32), "
                + "last_message_created_at BIGINT NOT NULL DEFAULT 0, "
                + "last_message_sent_at BIGINT NOT NULL DEFAULT 0"
                + ")");
        statements.add("CREATE INDEX IF NOT EXISTS idx_conversations_updated_at ON conversations(updated_at)");
        statements.add("CREATE TABLE IF NOT EXISTS messages ("
                + "message_id VARCHAR(128) PRIMARY KEY, "
                + "client_message_id VARCHAR(128), "
                + "conversation_id VARCHAR(128) NOT NULL, "
                + "sender_id BIGINT NOT NULL DEFAULT 0, "
                + "sender_name VARCHAR(255), "
                + "type VARCHAR(32), "
                + "content TEXT, "
                + "attachment_id VARCHAR(128), "
                + "local_path VARCHAR(1024), "
                + "remote_url VARCHAR(2048), "
                + "status VARCHAR(32), "
                + "created_at BIGINT NOT NULL DEFAULT 0, "
                + "sent_at BIGINT NOT NULL DEFAULT 0"
                + ")");
        statements.add("CREATE INDEX IF NOT EXISTS idx_messages_conversation_created_at ON messages(conversation_id, created_at)");
        statements.add("CREATE INDEX IF NOT EXISTS idx_messages_client_message_id ON messages(client_message_id)");
        List<String> contactStatements = new ArrayList<>();
        contactStatements.add("CREATE TABLE IF NOT EXISTS contacts ("
                + "user_id BIGINT PRIMARY KEY, "
                + "username VARCHAR(255), "
                + "display_name VARCHAR(255), "
                + "remark VARCHAR(255), "
                + "avatar_url VARCHAR(2048), "
                + "status VARCHAR(32), "
                + "added_at BIGINT NOT NULL DEFAULT 0, "
                + "updated_at BIGINT NOT NULL DEFAULT 0"
                + ")");
        contactStatements.add("CREATE INDEX IF NOT EXISTS idx_contacts_search ON contacts(username, display_name, remark)");
        contactStatements.add("CREATE TABLE IF NOT EXISTS contact_requests ("
                + "request_id VARCHAR(128) PRIMARY KEY, "
                + "from_user_id BIGINT NOT NULL DEFAULT 0, "
                + "from_username VARCHAR(255), "
                + "to_user_id BIGINT NOT NULL DEFAULT 0, "
                + "remark VARCHAR(255), "
                + "status VARCHAR(32), "
                + "created_at BIGINT NOT NULL DEFAULT 0, "
                + "handled_at BIGINT NOT NULL DEFAULT 0"
                + ")");
        contactStatements.add("CREATE INDEX IF NOT EXISTS idx_contact_requests_status ON contact_requests(status, created_at)");
        List<String> groupStatements = new ArrayList<>();
        groupStatements.add("CREATE TABLE IF NOT EXISTS groups ("
                + "group_id VARCHAR(128) PRIMARY KEY, "
                + "name VARCHAR(255), "
                + "avatar_url VARCHAR(2048), "
                + "owner_id BIGINT NOT NULL DEFAULT 0, "
                + "member_count INTEGER NOT NULL DEFAULT 0, "
                + "created_at BIGINT NOT NULL DEFAULT 0, "
                + "updated_at BIGINT NOT NULL DEFAULT 0"
                + ")");
        groupStatements.add("CREATE INDEX IF NOT EXISTS idx_groups_updated_at ON groups(updated_at)");
        groupStatements.add("CREATE TABLE IF NOT EXISTS group_members ("
                + "group_id VARCHAR(128) NOT NULL, "
                + "user_id BIGINT NOT NULL DEFAULT 0, "
                + "username VARCHAR(255), "
                + "display_name VARCHAR(255), "
                + "group_nickname VARCHAR(255), "
                + "role VARCHAR(32), "
                + "joined_at BIGINT NOT NULL DEFAULT 0, "
                + "PRIMARY KEY(group_id, user_id)"
                + ")");
        groupStatements.add("CREATE INDEX IF NOT EXISTS idx_group_members_user_id ON group_members(user_id)");
        return List.of(
                new Migration(1, "create local chat storage tables", statements),
                new Migration(2, "create local contact storage tables", contactStatements),
                new Migration(3, "create local group storage tables", groupStatements)
        );
    }
}
