package org.server.kamailio;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

public class KamailioSubscriberRepository {
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;
    private final String tableName;
    private final String authRealm;

    public KamailioSubscriberRepository() {
        this(
                property("sipvoip.kamailio.db.url", "SIPVOIP_KAMAILIO_DB_URL", property("sipvoip.db.url", "SIPVOIP_DB_URL", "jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai")),
                property("sipvoip.kamailio.db.user", "SIPVOIP_KAMAILIO_DB_USER", property("sipvoip.db.user", "SIPVOIP_DB_USER", "sipvoip")),
                property("sipvoip.kamailio.db.password", "SIPVOIP_KAMAILIO_DB_PASSWORD", property("sipvoip.db.password", "SIPVOIP_DB_PASSWORD", "123456")),
                property("sipvoip.kamailio.subscriber.table", "SIPVOIP_KAMAILIO_SUBSCRIBER_TABLE", property("sipvoip.subscriber.table", "SIPVOIP_SUBSCRIBER_TABLE", "subscriber")),
                property("sipvoip.kamailio.auth.realm", "SIPVOIP_KAMAILIO_AUTH_REALM", "")
        );
    }

    public KamailioSubscriberRepository(String jdbcUrl, String dbUser, String dbPassword, String tableName) {
        this(jdbcUrl, dbUser, dbPassword, tableName, "");
    }

    public KamailioSubscriberRepository(String jdbcUrl, String dbUser, String dbPassword, String tableName, String authRealm) {
        this.jdbcUrl = jdbcUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
        this.tableName = tableName;
        this.authRealm = authRealm;
    }

    public void upsert(String username, String domain, String password) throws SQLException {
        String realm = authRealm == null || authRealm.isBlank() ? domain : authRealm;
        String ha1 = md5(username + ':' + realm + ':' + password);
        String ha1b = md5(username + '@' + domain + ':' + realm + ':' + password);
        String sql = """
                INSERT INTO %s (username, domain, password, ha1, ha1b)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    password = VALUES(password),
                    ha1 = VALUES(ha1),
                    ha1b = VALUES(ha1b)
                """.formatted(tableName());
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, domain);
            statement.setString(3, password);
            statement.setString(4, ha1);
            statement.setString(5, ha1b);
            statement.executeUpdate();
        }
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, dbUser, dbPassword);
    }

    private String tableName() {
        if (!tableName.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Kamailio subscriber表名非法");
        }
        return tableName;
    }

    private String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前JVM不支持MD5", exception);
        }
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null ? defaultValue : value;
    }
}
