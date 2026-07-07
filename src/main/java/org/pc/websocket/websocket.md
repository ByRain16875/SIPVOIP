### `org.pc.websocket.RealtimeWebSocketClient`

实时业务 WebSocket 客户端。

建议属性：

- `private final URI serverUri`：实时 WebSocket 地址，例如 `ws://localhost:8080/realtime`。
- `private final UserSession session`：当前登录会话。
- `private final RealtimeEventRouter eventRouter`：消息事件路由器。
- `private final ReconnectPolicy reconnectPolicy`：重连策略。
- `private ConnectionState connectionState`：当前连接状态。
- `private final BlockingQueue<String> pendingMessages`：离线或未连接时待发送消息队列。

建议方法：

- `CompletableFuture<Void> connect()`：建立长连接。
- `void disconnect()`：断开长连接。
- `boolean isConnected()`：是否已连接。
- `void sendEnvelope(WsEnvelope envelope)`：发送统一协议包。
- `void sendText(String payload)`：发送原始文本消息。
- `void authenticate()`：连接建立后发送 token 鉴权。
- `void flushPendingMessages()`：连接恢复后发送积压消息。
- `void scheduleReconnect()`：按重连策略安排重连。
- `void onOpen(...)`：连接建立回调。
- `void onMessage(String message)`：接收服务端消息并交给 `RealtimeEventRouter`。
- `void onClose(...)`：连接关闭回调。
- `void onError(Exception exception)`：连接错误回调。

作用：

- 承载聊天、联系人、群聊、通话信令等实时事件。
- 与 `AuthWebSocketClient` 分离。

### `org.pc.websocket.RealtimeEventRouter`

实时事件分发器。

建议属性：

- `private final Map<String, List<RealtimeEventListener>> listeners`：按事件类型保存监听器。

建议方法：

- `void register(String eventType, RealtimeEventListener listener)`：注册事件监听器。
- `void unregister(String eventType, RealtimeEventListener listener)`：移除事件监听器。
- `void route(String rawMessage)`：解析原始消息并分发。
- `void route(WsEnvelope envelope)`：分发已解析的协议包。
- `private void notifyListeners(WsEnvelope envelope)`：通知监听器。

作用：

- 把服务端推送事件转发给聊天、联系人、群聊、通话服务。
- 避免 WebSocket 客户端直接依赖所有业务服务。

### `org.pc.websocket.RealtimeEventListener`

实时事件监听接口。

建议方法：

- `String eventType()`：监听的事件类型。
- `void onEvent(WsEnvelope envelope)`：收到事件时执行。

作用：

- 让不同业务模块独立订阅消息事件。

### `org.pc.websocket.ConnectionState`

连接状态枚举。

建议枚举值：

- `DISCONNECTED`：未连接。
- `CONNECTING`：连接中。
- `CONNECTED`：已连接。
- `AUTHENTICATED`：已鉴权。
- `RECONNECTING`：重连中。
- `FAILED`：连接失败。

作用：

- 为 UI 和服务层提供稳定的连接状态。

### `org.pc.websocket.ReconnectPolicy`

重连策略。

建议属性：

- `private final int maxAttempts`：最大重试次数。
- `private final Duration initialDelay`：首次重连延迟。
- `private final Duration maxDelay`：最大延迟。
- `private int currentAttempts`：当前已重试次数。

建议方法：

- `boolean canRetry()`：是否还能重试。
- `Duration nextDelay()`：计算下一次重连延迟。
- `void reset()`：连接成功后重置次数。
- `void recordFailure()`：记录一次失败。

作用：

- 控制 WebSocket 断线重连行为。