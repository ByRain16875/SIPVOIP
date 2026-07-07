package org.pc.account;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.common.auth.AuthProtocol;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

public class AuthWebSocketClient {
    private final URI serverUri;

    public AuthWebSocketClient() {
        this(URI.create(property("sipvoip.ws.uri", "SIPVOIP_WS_URI", "ws://localhost:8081/auth")));
    }

    public AuthWebSocketClient(URI serverUri) {
        this.serverUri = serverUri;
    }

    public CompletableFuture<AuthResponse> login(String username, String password) {
        return send(AuthProtocol.request(AuthProtocol.ACTION_LOGIN, username, password));
    }

    public CompletableFuture<AuthResponse> register(String username, String password) {
        return send(AuthProtocol.request(AuthProtocol.ACTION_REGISTER, username, password));
    }

    public CompletableFuture<AuthResponse> configureSip(
            String username,
            String password,
            String sipUsername,
            String sipDomain,
            String sipPassword
    ) {
        return send(AuthProtocol.sipConfigureRequest(username, password, sipUsername, sipDomain, sipPassword));
    }

    private CompletableFuture<AuthResponse> send(String payload) {
        CompletableFuture<AuthResponse> future = new CompletableFuture<>();
        OneShotClient client = new OneShotClient(serverUri, payload, future);

        CompletableFuture.runAsync(() -> {
            try {
                if (!client.connectBlocking(5, TimeUnit.SECONDS)) {
                    future.complete(AuthResponse.failure("连接服务器超时"));
                    client.close();
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                future.complete(AuthResponse.failure("连接被中断"));
            } catch (RuntimeException exception) {
                future.complete(AuthResponse.failure("连接服务器失败: " + exception.getMessage()));
            }
        });

        return future;
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null ? defaultValue : value;
    }

    private static class OneShotClient extends WebSocketClient {
        private final String payload;
        private final CompletableFuture<AuthResponse> future;

        OneShotClient(URI serverUri, String payload, CompletableFuture<AuthResponse> future) {
            super(serverUri);
            this.payload = payload;
            this.future = future;
        }

        @Override
        public void onOpen(ServerHandshake handshake) {
            send(payload);
        }

        @Override
        public void onMessage(String message) {
            Map<String, String> values = AuthProtocol.parse(message);
            future.complete(new AuthResponse(
                    AuthProtocol.success(values),
                    values.getOrDefault("message", "服务器未返回消息"),
                    parseLong(values.get("userId"), 0L)
            ));
            close();
        }

        private long parseLong(String value, long fallback) {
            if (value == null || value.isBlank()) {
                return fallback;
            }
            try {
                return Long.parseLong(value.trim());
            } catch (NumberFormatException exception) {
                return fallback;
            }
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            if (!future.isDone()) {
                future.complete(AuthResponse.failure(reason == null || reason.isBlank() ? "连接已关闭" : reason));
            }
        }

        @Override
        public void onError(Exception exception) {
            if (!future.isDone()) {
                future.complete(AuthResponse.failure("WebSocket错误: " + exception.getMessage()));
            }
        }
    }
}
