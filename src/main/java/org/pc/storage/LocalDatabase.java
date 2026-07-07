package org.pc.storage;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

public class LocalDatabase {
    private final String jdbcUrl;
    private Connection connection;
    private DatabaseMigrator migrator;

    public LocalDatabase() {
        this("jdbc:sqlite:sipvoip.db");
    }

    public LocalDatabase(String jdbcUrl) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
    }

    public void open() {
        if (isOpen()) {
            return;
        }
        try {
            connection = DriverManager.getConnection(jdbcUrl);
            migrator = new DatabaseMigrator(connection);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to open local database: " + jdbcUrl, e);
        }
    }

    public void close() {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to close local database", e);
        } finally {
            connection = null;
            migrator = null;
        }
    }

    public Connection connection() {
        if (!isOpen()) {
            throw new IllegalStateException("Local database is not open");
        }
        return connection;
    }

    public void migrate() {
        if (!isOpen()) {
            open();
        }
        migrator.migrate();
    }

    public boolean isOpen() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }
}
