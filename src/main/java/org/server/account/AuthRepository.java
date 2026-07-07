package org.server.account;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.server.kamailio.KamailioRegistrar;
import org.server.kamailio.KamailioSubscriberRepository;

public class AuthRepository {
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;
    private final PasswordHasher passwordHasher;
    private final KamailioRegistrar kamailioRegistrar;
    private final KamailioSubscriberRepository kamailioSubscriberRepository;

    public AuthRepository() {
        this(
                property("sipvoip.db.url", "SIPVOIP_DB_URL", "jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&createDatabaseIfNotExist=true"),
                property("sipvoip.db.user", "SIPVOIP_DB_USER", "sipvoip"),
                property("sipvoip.db.password", "SIPVOIP_DB_PASSWORD", "123456")
        );
    }

    public AuthRepository(String jdbcUrl, String dbUser, String dbPassword) {
        this.jdbcUrl = jdbcUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
        this.passwordHasher = new PasswordHasher();
        this.kamailioRegistrar = new KamailioRegistrar();
        this.kamailioSubscriberRepository = new KamailioSubscriberRepository();
    }

    public void initSchema() throws SQLException {
        String usersSql = """
                CREATE TABLE IF NOT EXISTS users (
                    id BIGINT PRIMARY KEY AUTO_INCREMENT,
                    username VARCHAR(64) NOT NULL UNIQUE,
                    password_hash VARCHAR(255) NOT NULL,
                    salt VARCHAR(255) NOT NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        String sipAccountsSql = """
                CREATE TABLE IF NOT EXISTS sip_accounts (
                    id BIGINT PRIMARY KEY AUTO_INCREMENT,
                    user_id BIGINT NOT NULL UNIQUE,
                    sip_username VARCHAR(64) NOT NULL,
                    sip_domain VARCHAR(255) NOT NULL,
                    sip_password VARCHAR(255) NOT NULL,
                    registered_at TIMESTAMP NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    CONSTRAINT fk_sip_accounts_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;

        try (Connection connection = openConnection();
             PreparedStatement usersStatement = connection.prepareStatement(usersSql);
             PreparedStatement sipAccountsStatement = connection.prepareStatement(sipAccountsSql)) {
            usersStatement.executeUpdate();
            sipAccountsStatement.executeUpdate();
        }
    }

    public AuthResult register(String username, String password) {
        String validationError = validateInput(username, password);
        if (validationError != null) {
            return AuthResult.failure(validationError);
        }

        try (Connection connection = openConnection()) {
            if (findByUsername(connection, username) != null) {
                return AuthResult.failure("账号已存在");
            }

            PasswordHasher.HashedPassword hashedPassword = passwordHasher.hash(password);
            String sql = "INSERT INTO users (username, password_hash, salt) VALUES (?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, username);
                statement.setString(2, hashedPassword.hash());
                statement.setString(3, hashedPassword.salt());
                statement.executeUpdate();
            }
            return AuthResult.success("注册成功");
        } catch (SQLException exception) {
            if ("23000".equals(exception.getSQLState())) {
                return AuthResult.failure("账号已存在");
            }
            return AuthResult.failure("数据库错误: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return AuthResult.failure("注册失败: " + exception.getMessage());
        }
    }

    public AuthResult login(String username, String password) {
        String validationError = validateInput(username, password);
        if (validationError != null) {
            return AuthResult.failure(validationError);
        }

        try (Connection connection = openConnection()) {
            Account account = findByUsername(connection, username);
            if (!validAccountPassword(account, password)) {
                return AuthResult.failure("用户名或密码错误");
            }
            return AuthResult.success("登录成功", account.id());
        } catch (SQLException exception) {
            return AuthResult.failure("数据库错误: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return AuthResult.failure("登录失败: " + exception.getMessage());
        }
    }

    public AuthResult configureSip(String username, String password, String sipUsername, String sipDomain, String sipPassword) {
        String accountValidationError = validateInput(username, password);
        if (accountValidationError != null) {
            return AuthResult.failure(accountValidationError);
        }
        String sipValidationError = validateSipInput(sipUsername, sipDomain, sipPassword);
        if (sipValidationError != null) {
            return AuthResult.failure(sipValidationError);
        }

        try (Connection connection = openConnection()) {
            Account account = findByUsername(connection, username);
            if (!validAccountPassword(account, password)) {
                return AuthResult.failure("当前账号验证失败，请重新登录");
            }

            upsertSipAccount(connection, account.id(), sipUsername, sipDomain, sipPassword);
            kamailioSubscriberRepository.upsert(sipUsername, sipDomain, sipPassword);
            kamailioRegistrar.register(sipUsername, sipDomain, sipPassword);
            markSipRegistered(connection, account.id());
            return AuthResult.success("SIP配置已保存，并已向Kamailio发送注册消息");
        } catch (SQLException exception) {
            return AuthResult.failure("数据库错误: " + exception.getMessage());
        } catch (IOException exception) {
            return AuthResult.failure("Kamailio注册消息发送失败: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return AuthResult.failure("SIP配置失败: " + exception.getMessage());
        }
    }

    private void upsertSipAccount(Connection connection, long userId, String sipUsername, String sipDomain, String sipPassword) throws SQLException {
        String sql = """
                INSERT INTO sip_accounts (user_id, sip_username, sip_domain, sip_password)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    sip_username = VALUES(sip_username),
                    sip_domain = VALUES(sip_domain),
                    sip_password = VALUES(sip_password),
                    registered_at = NULL
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setString(2, sipUsername);
            statement.setString(3, sipDomain);
            statement.setString(4, sipPassword);
            statement.executeUpdate();
        }
    }

    private void markSipRegistered(Connection connection, long userId) throws SQLException {
        String sql = "UPDATE sip_accounts SET registered_at = CURRENT_TIMESTAMP WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.executeUpdate();
        }
    }

    private Account findByUsername(Connection connection, String username) throws SQLException {
        String sql = "SELECT id, username, password_hash, salt FROM users WHERE username = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new Account(
                        resultSet.getLong("id"),
                        resultSet.getString("username"),
                        resultSet.getString("password_hash"),
                        resultSet.getString("salt")
                );
            }
        }
    }

    private boolean validAccountPassword(Account account, String password) {
        return account != null && passwordHasher.verify(password, account.salt(), account.passwordHash());
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, dbUser, dbPassword);
    }

    private String validateInput(String username, String password) {
        if (username == null || username.isBlank()) {
            return "用户名不能为空";
        }
        if (password == null || password.isBlank()) {
            return "密码不能为空";
        }
        if (username.length() > 64) {
            return "用户名不能超过64个字符";
        }
        return null;
    }

    private String validateSipInput(String sipUsername, String sipDomain, String sipPassword) {
        if (sipUsername == null || sipUsername.isBlank()) {
            return "SIP用户不能为空";
        }
        if (sipDomain == null || sipDomain.isBlank()) {
            return "SIP域不能为空";
        }
        if (sipPassword == null || sipPassword.isBlank()) {
            return "SIP密码不能为空";
        }
        if (sipUsername.length() > 64) {
            return "SIP用户不能超过64个字符";
        }
        if (sipDomain.length() > 255) {
            return "SIP域不能超过255个字符";
        }
        if (sipPassword.length() > 255) {
            return "SIP密码不能超过255个字符";
        }
        return null;
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null ? defaultValue : value;
    }
}
