# SIPVOIP

## WebSocket 登录/注册与 SIP 配置

服务端启动后会自动在 MySQL 中创建 `sipvoip.users` 表和 `sipvoip.sip_accounts` 表。客户端 JavaFX 页面通过 WebSocket 完成登录/注册，登录成功后会跳转到 SIP 配置页，用户输入 SIP 用户、域和密码后，服务端会保存配置、关联当前登录账号，并向 Kamailio 发送一条 SIP `REGISTER` 消息。

### 数据库配置

默认配置：

- 地址：`jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&createDatabaseIfNotExist=true`
- 用户：`sipvoip`
- 密码：`123456`

可通过 JVM 参数或环境变量覆盖：

- `-Dsipvoip.db.url=...` 或 `SIPVOIP_DB_URL`
- `-Dsipvoip.db.user=...` 或 `SIPVOIP_DB_USER`
- `-Dsipvoip.db.password=...` 或 `SIPVOIP_DB_PASSWORD`
- `-Dsipvoip.ws.port=8080` 或 `SIPVOIP_WS_PORT`
- `-Dsipvoip.ws.uri=ws://localhost:8080/auth` 或 `SIPVOIP_WS_URI`

### Kamailio 配置

服务端默认通过 UDP 向 SIP 域名或以下配置的 Kamailio 地址发送 `REGISTER`：

- `-Dsipvoip.kamailio.host=127.0.0.1` 或 `SIPVOIP_KAMAILIO_HOST`
- `-Dsipvoip.kamailio.port=5060` 或 `SIPVOIP_KAMAILIO_PORT`
- `-Dsipvoip.kamailio.contact.host=127.0.0.1` 或 `SIPVOIP_KAMAILIO_CONTACT_HOST`
- `-Dsipvoip.kamailio.contact.port=5060` 或 `SIPVOIP_KAMAILIO_CONTACT_PORT`
- `-Dsipvoip.kamailio.expires=3600` 或 `SIPVOIP_KAMAILIO_EXPIRES`
- `-Dsipvoip.kamailio.timeout.ms=3000` 或 `SIPVOIP_KAMAILIO_TIMEOUT_MS`

Kamailio 认证使用 `subscriber` 表。服务端会在发送 `REGISTER` 前同步 `username`、`domain`、`password`、`ha1` 和 `ha1b`：

- `-Dsipvoip.kamailio.db.url=jdbc:mysql://localhost:3306/kamailio?...` 或 `SIPVOIP_KAMAILIO_DB_URL`
- `-Dsipvoip.kamailio.db.user=...` 或 `SIPVOIP_KAMAILIO_DB_USER`
- `-Dsipvoip.kamailio.db.password=...` 或 `SIPVOIP_KAMAILIO_DB_PASSWORD`
- `-Dsipvoip.kamailio.subscriber.table=subscriber` 或 `SIPVOIP_KAMAILIO_SUBSCRIBER_TABLE`

### 启动服务端

```bash
mvn -Dexec.mainClass=org.server.server.ServerRun exec:java
```

### 启动 JavaFX 客户端

```bash
mvn javafx:run
```
