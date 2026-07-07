package org.pc.websocket;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import org.common.websocket.WsEnvelope;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.pc.session.UserSession;

public class RealtimeWebSocketClient {
    private static final long CONNECT_TIMEOUT_SECONDS = 10;

    private final URI serverUri;
    private final UserSession session;
    private final RealtimeEventRouter eventRouter;
    private final ReconnectPolicy reconnectPolicy;
    private volatile ConnectionState connectionState;
    private final BlockingQueue<String> pendingMessages;
    private final ScheduledExecutorService reconnectExecutor;
    private final Object lifecycleLock = new Object();
    private volatile WebSocketClient client;
    private volatile CompletableFuture<Void> connectFuture;
    private volatile ScheduledFuture<?> reconnectTask;
    private volatile boolean manualDisconnect;

    public RealtimeWebSocketClient() {
        this(defaultServerUri(), new UserSession(0L, "anonymous", "Anonymous", "", null));
    }

    public RealtimeWebSocketClient(UserSession session) {
        this(defaultServerUri(), session);
    }

    public RealtimeWebSocketClient(URI serverUri, UserSession session) {
        this(serverUri, session, new RealtimeEventRouter(), new ReconnectPolicy());
    }

    public RealtimeWebSocketClient(
            URI serverUri,
            UserSession session,
            RealtimeEventRouter eventRouter,
            ReconnectPolicy reconnectPolicy
    ) {
        this.serverUri = Objects.requireNonNull(serverUri, "serverUri");
        this.session = Objects.requireNonNull(session, "session");
        this.eventRouter = Objects.requireNonNull(eventRouter, "eventRouter");
        this.reconnectPolicy = Objects.requireNonNull(reconnectPolicy, "reconnectPolicy");
        this.connectionState = ConnectionState.DISCONNECTED;
        this.pendingMessages = new LinkedBlockingQueue<>();
        this.reconnectExecutor = Executors.newSingleThreadScheduledExecutor(new ReconnectThreadFactory());
    }

    public CompletableFuture<Void> connect() {
        synchronized (lifecycleLock) {
            if (isConnected()) {
                return CompletableFuture.completedFuture(null);
            }
            if (isConnectingState(connectionState) && connectFuture != null && !connectFuture.isDone()) {
                return connectFuture;
            }

            manualDisconnect = false;
            connectFuture = new CompletableFuture<>();
            connectionState = connectionState == ConnectionState.RECONNECTING
                    ? ConnectionState.RECONNECTING
                    : ConnectionState.CONNECTING;
            WebSocketClient targetClient = new RealtimeClientAdapter(serverUri);
            client = targetClient;

            CompletableFuture.runAsync(() -> connectBlocking(targetClient, connectFuture));
            return connectFuture;
        }
    }

    public void disconnect() {
        WebSocketClient activeClient;
        synchronized (lifecycleLock) {
            manualDisconnect = true;
            cancelReconnectTask();
            connectionState = ConnectionState.DISCONNECTED;
            activeClient = client;
            client = null;
            completeConnectFutureExceptionally(new IllegalStateException("WebSocket disconnected"));
        }

        if (activeClient != null) {
            activeClient.close();
        }
    }

    public boolean isConnected() {
        WebSocketClient activeClient = client;
        return activeClient != null
                && activeClient.isOpen()
                && (connectionState == ConnectionState.CONNECTED || connectionState == ConnectionState.AUTHENTICATED);
    }

    public void sendEnvelope(WsEnvelope envelope) {
        Objects.requireNonNull(envelope, "envelope");
        sendText(envelope.toJson());
    }

    public void sendText(String payload) {
        Objects.requireNonNull(payload, "payload");
        WebSocketClient activeClient = client;
        if (activeClient != null && activeClient.isOpen()) {
            try {
                activeClient.send(payload);
                return;
            } catch (RuntimeException exception) {
                pendingMessages.offer(payload);
                onError(exception);
                return;
            }
        }

        pendingMessages.offer(payload);
        if (!manualDisconnect) {
            scheduleReconnect();
        }
    }

    public void authenticate() {
        String token = session.token();
        String payload = "{"
                + jsonField("token", token) + ","
                + numericField("userId", session.userId()) + ","
                + jsonField("username", session.username())
                + "}";
        sendEnvelope(WsEnvelope.of("auth", payload));
        connectionState = ConnectionState.AUTHENTICATED;
    }

    public void flushPendingMessages() {
        while (isConnected()) {
            String payload = pendingMessages.poll();
            if (payload == null) {
                return;
            }

            WebSocketClient activeClient = client;
            if (activeClient == null || !activeClient.isOpen()) {
                pendingMessages.offer(payload);
                return;
            }

            try {
                activeClient.send(payload);
            } catch (RuntimeException exception) {
                pendingMessages.offer(payload);
                onError(exception);
                return;
            }
        }
    }

    public void scheduleReconnect() {
        synchronized (lifecycleLock) {
            if (manualDisconnect || isConnected()) {
                return;
            }
            if (reconnectTask != null && !reconnectTask.isDone()) {
                connectionState = ConnectionState.RECONNECTING;
                return;
            }
            if (!reconnectPolicy.canRetry()) {
                connectionState = ConnectionState.FAILED;
                return;
            }

            reconnectPolicy.recordFailure();
            Duration delay = reconnectPolicy.nextDelay();
            connectionState = ConnectionState.RECONNECTING;
            reconnectTask = reconnectExecutor.schedule(() -> {
                synchronized (lifecycleLock) {
                    reconnectTask = null;
                }
                connect();
            }, delay.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    public void onOpen(ServerHandshake handshake) {
        reconnectPolicy.reset();
        connectionState = ConnectionState.CONNECTED;
        completeConnectFuture();
        authenticate();
        flushPendingMessages();
    }

    public void onMessage(String message) {
        eventRouter.route(message);
    }

    public void onClose(int code, String reason, boolean remote) {
        if (manualDisconnect) {
            connectionState = ConnectionState.DISCONNECTED;
            return;
        }

        connectionState = ConnectionState.DISCONNECTED;
        completeConnectFutureExceptionally(new IllegalStateException(closeMessage(code, reason, remote)));
        scheduleReconnect();
    }

    public void onError(Exception exception) {
        if (manualDisconnect) {
            return;
        }

        connectionState = ConnectionState.FAILED;
        completeConnectFutureExceptionally(exception);
        scheduleReconnect();
    }

    public ConnectionState connectionState() {
        return connectionState;
    }

    public ConnectionState getConnectionState() {
        return connectionState;
    }

    public URI serverUri() {
        return serverUri;
    }

    public UserSession session() {
        return session;
    }

    public RealtimeEventRouter eventRouter() {
        return eventRouter;
    }

    public ReconnectPolicy reconnectPolicy() {
        return reconnectPolicy;
    }

    public int pendingMessageCount() {
        return pendingMessages.size();
    }

    private void connectBlocking(WebSocketClient targetClient, CompletableFuture<Void> future) {
        try {
            boolean connected = targetClient.connectBlocking(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!connected) {
                connectionState = ConnectionState.FAILED;
                future.completeExceptionally(new IllegalStateException("WebSocket connect timeout"));
                targetClient.close();
                scheduleReconnect();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            connectionState = ConnectionState.FAILED;
            future.completeExceptionally(exception);
            scheduleReconnect();
        } catch (RuntimeException exception) {
            connectionState = ConnectionState.FAILED;
            future.completeExceptionally(exception);
            scheduleReconnect();
        }
    }

    private void completeConnectFuture() {
        CompletableFuture<Void> future = connectFuture;
        if (future != null && !future.isDone()) {
            future.complete(null);
        }
    }

    private void completeConnectFutureExceptionally(Exception exception) {
        CompletableFuture<Void> future = connectFuture;
        if (future != null && !future.isDone()) {
            future.completeExceptionally(exception);
        }
    }

    private void cancelReconnectTask() {
        ScheduledFuture<?> task = reconnectTask;
        if (task != null) {
            task.cancel(false);
            reconnectTask = null;
        }
    }

    private static boolean isConnectingState(ConnectionState state) {
        return state == ConnectionState.CONNECTING || state == ConnectionState.RECONNECTING;
    }

    private static URI defaultServerUri() {
        return URI.create(property("sipvoip.realtime.ws.uri", "SIPVOIP_REALTIME_WS_URI", "ws://localhost:8080/realtime"));
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static String closeMessage(int code, String reason, boolean remote) {
        String normalizedReason = reason == null || reason.isBlank() ? "connection closed" : reason;
        return "WebSocket closed: code=" + code + ", remote=" + remote + ", reason=" + normalizedReason;
    }

    private static String jsonField(String name, String value) {
        return quote(name) + ":" + quote(value == null ? "" : value);
    }

    private static String numericField(String name, long value) {
        return quote(name) + ":" + value;
    }

    private static String quote(String value) {
        StringBuilder builder = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            switch (current) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> builder.append(current);
            }
        }
        return builder.append('"').toString();
    }

    private class RealtimeClientAdapter extends WebSocketClient {
        RealtimeClientAdapter(URI serverUri) {
            super(serverUri);
        }

        @Override
        public void onOpen(ServerHandshake handshake) {
            RealtimeWebSocketClient.this.onOpen(handshake);
        }

        @Override
        public void onMessage(String message) {
            RealtimeWebSocketClient.this.onMessage(message);
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            RealtimeWebSocketClient.this.onClose(code, reason, remote);
        }

        @Override
        public void onError(Exception exception) {
            RealtimeWebSocketClient.this.onError(exception);
        }
    }

    private static class ReconnectThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "realtime-websocket-reconnect");
            thread.setDaemon(true);
            return thread;
        }
    }
}
