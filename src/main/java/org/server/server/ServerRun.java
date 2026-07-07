package org.server.server;

import java.net.InetSocketAddress;
import java.util.Map;
import org.common.auth.AuthProtocol;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.server.account.AuthRepository;
import org.server.account.AuthResult;

public class ServerRun extends WebSocketServer {
    private final AuthRepository authRepository;

    public ServerRun(InetSocketAddress address, AuthRepository authRepository) {
        super(address);
        this.authRepository = authRepository;
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(property("sipvoip.ws.port", "SIPVOIP_WS_PORT", "8081"));
        AuthRepository authRepository = new AuthRepository();
        authRepository.initSchema();

        ServerRun server = new ServerRun(new InetSocketAddress(port), authRepository);
        server.start();
        System.out.println("WebSocket认证服务已启动: ws://localhost:" + port + "/auth");
    }

    @Override
    public void onOpen(WebSocket connection, ClientHandshake handshake) {
        System.out.println("客户端已连接: " + connection.getRemoteSocketAddress());
    }

    @Override
    public void onClose(WebSocket connection, int code, String reason, boolean remote) {
        System.out.println("客户端已断开: " + connection.getRemoteSocketAddress());
    }

    @Override
    public void onMessage(WebSocket connection, String message) {
        Map<String, String> request = AuthProtocol.parse(message);
        String action = request.get("action");
        String username = request.get("username");
        String password = request.get("password");

        AuthResult result = switch (action == null ? "" : action) {
            case AuthProtocol.ACTION_LOGIN -> authRepository.login(username, password);
            case AuthProtocol.ACTION_REGISTER -> authRepository.register(username, password);
            case AuthProtocol.ACTION_CONFIGURE_SIP -> authRepository.configureSip(
                    username,
                    password,
                    request.get("sipUsername"),
                    request.get("sipDomain"),
                    request.get("sipPassword")
            );
            default -> AuthResult.failure("未知操作");
        };

        connection.send(AuthProtocol.response(action == null ? "" : action, result.success(), result.message(), result.userId()));
    }

    @Override
    public void onError(WebSocket connection, Exception exception) {
        exception.printStackTrace();
    }

    @Override
    public void onStart() {
        setConnectionLostTimeout(60);
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null ? defaultValue : value;
    }
}
