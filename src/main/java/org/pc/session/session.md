### `org.pc.session.UserSession`

当前登录会话对象。

建议属性：

- `private final long userId`：当前用户 ID。
- `private final String username`：当前用户名。
- `private final String displayName`：显示名。
- `private final String token`：登录令牌。
- `private final SipAccountConfig sipAccountConfig`：当前用户 SIP 配置。
- `private final Instant loginAt`：登录时间。

建议方法：

- `userId()`：返回用户 ID。
- `username()`：返回用户名。
- `displayName()`：返回显示名。
- `token()`：返回登录令牌。
- `sipAccountConfig()`：返回 SIP 配置。
- `loginAt()`：返回登录时间。
- `boolean hasSipConfigured()`：是否已配置 SIP。

作用：

- 保存当前登录用户的运行期身份。
- 服务层、WebSocket、SIP 模块都应从这里读取当前用户信息。

### `org.pc.session.SessionManager`

登录态管理器。

建议属性：

- `private UserSession currentSession`：当前会话。
- `private final List<SessionListener> listeners`：会话变化监听器。

建议方法：

- `Optional<UserSession> currentSession()`：返回当前会话。
- `void setCurrentSession(UserSession session)`：设置当前会话。
- `void clear()`：退出登录并清空会话。
- `boolean isLoggedIn()`：是否已登录。
- `void addListener(SessionListener listener)`：添加会话监听器。
- `void removeListener(SessionListener listener)`：移除会话监听器。
- `private void notifySessionChanged()`：通知监听器。

作用：

- 集中管理登录、退出、会话变化。
- 避免到处传递 `Account` 和密码。

### `org.pc.session.SessionListener`

会话变化监听接口。

建议方法：

- `void onSessionChanged(UserSession session)`：当前会话变化时回调。
- `void onLogout()`：退出登录时回调。

作用：

- 让 UI、WebSocket、SIP 模块感知登录态变化。

### `org.pc.session.AppContext`

PC 端应用上下文。

建议属性：

- `private final SessionManager sessionManager`：会话管理器。
- `private final RealtimeWebSocketClient realtimeClient`：实时长连接客户端。
- `private final ChatService chatService`：聊天服务。
- `private final ContactService contactService`：联系人服务。
- `private final GroupService groupService`：群聊服务。
- `private final CallService callService`：通话服务。
- `private final LocalDatabase localDatabase`：本地数据库。
- `private final AttachmentService attachmentService`：附件服务。

建议方法：

- `sessionManager()`：返回会话管理器。
- `realtimeClient()`：返回实时 WebSocket 客户端。
- `chatService()`：返回聊天服务。
- `contactService()`：返回联系人服务。
- `groupService()`：返回群聊服务。
- `callService()`：返回通话服务。
- `localDatabase()`：返回本地数据库。
- `void start()`：启动实时连接、加载本地数据。
- `void shutdown()`：释放连接、数据库、SIP 资源。

作用：

- 管理 PC 端核心对象的生命周期。
- 避免每个 View 自己创建服务对象。