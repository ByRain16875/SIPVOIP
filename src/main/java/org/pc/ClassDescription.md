# org.pc 客户端模块类设计说明

本文档用于规划 PC 端后续扩展：发送文本消息、发送图片、添加联系人、音视频通话、发起群聊、聊天记录存储与读取。

当前 `org.pc` 已有登录、注册、SIP 配置入口，但聊天、联系人、通话、群聊、本地存储还没有完整业务层。后续建议采用以下分层：

- `ui`：JavaFX 界面，只负责控件展示和用户输入。
- `viewmodel`：页面状态和 UI 事件编排，连接 UI 与业务服务。
- `service` 类：业务入口，负责聊天、联系人、群聊、通话等操作。
- `repository` / `dao`：本地数据读写。
- `websocket`：长连接、实时消息收发、事件分发。
- `sip` / `call`：SIP 注册、音视频通话状态和 PJSUA2 桥接。
- `media`：图片、附件、缩略图、本地文件缓存。
- `session`：当前登录用户、应用上下文、登录态。

## 一、现有类说明

### `org.pc.app.PcApplication`

PC 客户端 JavaFX 主应用类。

建议属性：

- `private static final double WIDTH`：窗口默认宽度。
- `private static final double HEIGHT`：窗口默认高度。
- `private final AuthWebSocketClient authClient`：认证请求客户端，只用于登录、注册、SIP 配置。
- `private AppContext appContext`：应用上下文，保存当前用户、服务对象、连接对象。
- `private Stage primaryStage`：主窗口引用，便于页面切换。

建议方法：

- `start(Stage stage)`：JavaFX 启动入口，初始化登录页、窗口标题、主场景。
- `showSignInView()`：显示登录/注册页面。
- `showSipConfigureView(Account account)`：登录成功后进入 SIP 配置页。
- `showHomeView(UserSession session)`：SIP 配置完成后进入主界面。
- `createAppContext(Account account)`：创建客户端运行上下文，初始化实时 WebSocket、服务层、存储层。
- `stop()`：应用关闭时释放 WebSocket、SIP、数据库连接等资源。

作用：

- 负责应用生命周期和一级页面切换。
- 不应该直接处理聊天、联系人、通话业务。

### `org.pc.app.PcLauncher`

JavaFX 启动包装类。

建议属性：

- 无业务属性。

建议方法：

- `main(String[] args)`：调用 `Application.launch(PcApplication.class, args)` 启动客户端。

作用：

- 作为 Maven JavaFX 插件或 IDE 的稳定启动入口。

### `org.pc.account.Account`

当前 PC 客户端账号对象。

建议属性：

- `String username`：登录用户名。
- `String password`：登录密码。后续不建议长期明文保存，可替换为 token。
- `Long userId`：服务端用户 ID。建议登录接口返回后加入。
- `String displayName`：用户显示名。
- `String avatarUrl`：头像地址或本地头像路径。

建议方法：

- `username()`：返回用户名。
- `password()`：返回密码。
- `userId()`：返回服务端用户 ID。
- `displayName()`：返回显示名。
- `avatarUrl()`：返回头像。

作用：

- 代表当前登录账号的基础身份信息。
- 后续建议演进为不保存明文密码的 `LoginPrincipal` 或 `CurrentUser`。

### `org.pc.account.AuthResponse`

认证请求返回结果。

建议属性：

- `boolean success`：请求是否成功。
- `String message`：服务端返回的提示信息。
- `String token`：登录成功后的访问令牌，建议后续增加。
- `Long userId`：登录成功后的用户 ID，建议后续增加。

建议方法：

- `success()`：是否成功。
- `message()`：返回提示信息。
- `token()`：返回登录令牌。
- `userId()`：返回用户 ID。
- `static failure(String message)`：创建失败响应。
- `static success(String message, Long userId, String token)`：创建成功响应。

作用：

- 封装登录、注册、SIP 配置等一次性请求的结果。

### `org.pc.account.AuthWebSocketClient`

认证 WebSocket 客户端。

当前职责是一次请求一次连接，适合登录、注册、配置 SIP，不适合做聊天实时长连接。

建议属性：

- `private final URI serverUri`：认证 WebSocket 地址，例如 `ws://localhost:8080/auth`。
- `private final Duration connectTimeout`：连接超时时间。

建议方法：

- `CompletableFuture<AuthResponse> login(String username, String password)`：登录。
- `CompletableFuture<AuthResponse> register(String username, String password)`：注册。
- `CompletableFuture<AuthResponse> configureSip(String username, String password, String sipUsername, String sipDomain, String sipPassword)`：保存并注册 SIP 账号。
- `private CompletableFuture<AuthResponse> send(String payload)`：发送一次性请求。
- `private static String property(String propertyName, String envName, String defaultValue)`：读取 JVM 参数或环境变量。

内部类 `OneShotClient` 建议属性：

- `String payload`：待发送请求内容。
- `CompletableFuture<AuthResponse> future`：异步结果。

内部类 `OneShotClient` 建议方法：

- `onOpen(ServerHandshake handshake)`：连接建立后发送请求。
- `onMessage(String message)`：接收响应，解析为 `AuthResponse`。
- `onClose(int code, String reason, boolean remote)`：连接关闭时补全失败结果。
- `onError(Exception exception)`：连接错误时补全失败结果。

作用：

- 只处理认证类短请求。
- 后续聊天、联系人、群聊实时事件应使用 `RealtimeWebSocketClient`。

### `org.pc.ui.SignInView`

登录/注册页面。

建议属性：

- `private final AuthWebSocketClient authClient`：认证客户端。
- `private final Consumer<Account> loginSuccessHandler`：登录成功回调。
- `private TextField usernameField`：用户名输入框。
- `private PasswordField passwordField`：密码输入框。
- `private Label resultLabel`：结果提示。

建议方法：

- `buildView()`：初始化整体布局。
- `showLoginPage()`：显示登录表单。
- `showRegisterPage()`：显示注册表单。
- `createUsernameField()`：创建用户名输入框。
- `createPasswordField()`：创建密码输入框。
- `createResultLabel(String message)`：创建结果提示控件。
- `submit(boolean login, TextField usernameField, PasswordField passwordField, Label resultLabel, Button submitButton, Button navigationButton)`：提交登录或注册请求。
- `setButtonsDisabled(boolean disabled, Button submitButton, Button navigationButton)`：设置按钮禁用状态。
- `showResult(Label resultLabel, boolean success, String message)`：显示操作结果。

作用：

- 负责登录/注册界面。
- 后续可改为调用 `SignInViewModel`，避免 UI 直接依赖 `AuthWebSocketClient`。

### `org.pc.ui.SipConfigureView`

SIP 账号配置页面。

建议属性：

- `private final AuthWebSocketClient authClient`：认证客户端。
- `private final Account account`：当前登录账号。
- `private TextField sipUsernameField`：SIP 用户名输入框。
- `private TextField sipDomainField`：SIP 域名输入框。
- `private PasswordField sipPasswordField`：SIP 密码输入框。
- `private Label resultLabel`：结果提示。
- `private Consumer<SipAccountConfig> sipConfiguredHandler`：SIP 配置成功后的回调。

建议方法：

- `buildView()`：初始化页面布局。
- `createTextField(String prompt)`：创建普通输入框。
- `createResultLabel(String message)`：创建结果提示控件。
- `submit(...)`：校验输入并提交 SIP 配置。
- `showResult(Label resultLabel, boolean success, String message)`：显示结果。
- `toSipAccountConfig()`：把用户输入转换为 `SipAccountConfig`。

作用：

- 负责配置当前账号对应的 SIP 信息。
- 配置成功后应进入主界面 `HomeView`。

### `org.pc.ui.HomeView`

PC 主界面容器。

建议属性：

- `private final HomeViewModel viewModel`：主界面状态。
- `private final ListView<Conversation> conversationListView`：会话列表。
- `private final ListView<Contact> contactListView`：联系人列表。
- `private final BorderPane rootPane`：主布局容器。
- `private ChatView chatView`：聊天区域。
- `private ContactView contactView`：联系人区域。
- `private CallView callView`：通话区域。

建议方法：

- `buildView()`：构建主界面框架。
- `showChat(Conversation conversation)`：打开指定会话。
- `showContacts()`：切换到联系人页。
- `showCalls()`：切换到通话页。
- `bindViewModel()`：绑定会话列表、联系人列表、未读数等状态。
- `dispose()`：退出主界面时释放页面资源。

作用：

- PC 客户端登录后的主工作台。
- 不直接发送消息，不直接查数据库，只负责组织页面。

### `org.pc.ui.ChatView`

聊天页面。

建议属性：

- `private final ChatViewModel viewModel`：聊天页面状态。
- `private final ListView<ChatMessage> messageListView`：消息列表。
- `private final TextArea messageInput`：文本输入框。
- `private final Button sendButton`：发送文本按钮。
- `private final Button imageButton`：发送图片按钮。
- `private final Button audioCallButton`：语音通话按钮。
- `private final Button videoCallButton`：视频通话按钮。
- `private final Label titleLabel`：当前会话标题。

建议方法：

- `buildView()`：构建聊天界面。
- `bindViewModel()`：绑定消息列表、发送状态、当前会话标题。
- `sendTextMessage()`：读取输入框内容并触发发送文本消息。
- `chooseAndSendImage()`：选择本地图片并触发发送图片。
- `startAudioCall()`：发起语音通话。
- `startVideoCall()`：发起视频通话。
- `scrollToLatestMessage()`：滚动到最新消息。
- `renderMessageCell(ChatMessage message)`：渲染文本、图片、系统提示等不同消息类型。

作用：

- 负责单聊和群聊的消息展示与发送入口。
- 实际发送逻辑交给 `ChatViewModel` 和 `ChatService`。

### `org.pc.ui.ContactView`

联系人页面。

建议属性：

- `private final ContactViewModel viewModel`：联系人页状态。
- `private final ListView<Contact> contactListView`：联系人列表。
- `private final TextField searchField`：搜索输入框。
- `private final Button addContactButton`：添加联系人按钮。
- `private final Button createGroupButton`：发起群聊按钮。
- `private final ListView<ContactRequest> requestListView`：好友申请列表。

建议方法：

- `buildView()`：构建联系人界面。
- `bindViewModel()`：绑定联系人列表、申请列表、搜索结果。
- `showAddContactDialog()`：显示添加联系人弹窗。
- `sendContactRequest(String targetUsername, String remark)`：发送好友申请。
- `acceptRequest(ContactRequest request)`：同意好友申请。
- `rejectRequest(ContactRequest request)`：拒绝好友申请。
- `openChat(Contact contact)`：打开与联系人的会话。
- `showCreateGroupDialog()`：选择联系人并创建群聊。

作用：

- 管理联系人展示、添加联系人、好友申请和创建群聊入口。

### `org.pc.sip.Register`

当前为空壳类，建议后续重命名或替换为 `SipRegistrationManager`。

如果保留该类，建议属性：

- `private SipClient sipClient`：底层 SIP 客户端。
- `private SipAccountConfig accountConfig`：SIP 账号配置。

建议方法：

- `register(SipAccountConfig config)`：向 SIP 服务注册账号。
- `unregister()`：注销 SIP 注册。
- `isRegistered()`：判断当前是否已注册。

作用：

- 当前名称过于宽泛，建议不要继续扩展太多逻辑。
- 更推荐使用下面的 `SipRegistrationManager`。

## 二、session 包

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

## 三、websocket 包

``### `org.pc.websocket.RealtimeWebSocketClient`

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

- 控制 WebSocket 断线重连行为。``

## 四、chat 包

### `org.pc.chat.ChatService`

聊天业务入口。

建议属性：

- `private final RealtimeWebSocketClient realtimeClient`：实时消息发送客户端。
- `private final MessageRepository messageRepository`：本地消息仓库。
- `private final ConversationService conversationService`：会话服务。
- `private final AttachmentService attachmentService`：附件服务。
- `private final UserSession session`：当前用户会话。

建议方法：

- `CompletableFuture<ChatMessage> sendTextMessage(String conversationId, String text)`：发送文本消息。
- `CompletableFuture<ChatMessage> sendImageMessage(String conversationId, Path imagePath)`：发送图片消息。
- `void receiveMessage(ChatMessage message)`：处理服务端推送的新消息。
- `List<ChatMessage> loadHistory(String conversationId, int limit, long beforeMessageId)`：读取历史消息。
- `void markAsRead(String conversationId)`：标记会话已读。
- `void resendMessage(String messageId)`：重发失败消息。
- `void revokeMessage(String messageId)`：撤回消息。
- `void deleteLocalMessage(String messageId)`：删除本地消息。

作用：

- 统一处理消息发送、接收、落库、状态更新。

### `org.pc.chat.ConversationService`

会话业务服务。

建议属性：

- `private final ConversationRepository conversationRepository`：本地会话仓库。
- `private final MessageRepository messageRepository`：消息仓库。
- `private final RealtimeWebSocketClient realtimeClient`：实时客户端。

建议方法：

- `Conversation getOrCreateSingleConversation(long targetUserId)`：获取或创建单聊会话。
- `Conversation getOrCreateGroupConversation(String groupId)`：获取或创建群聊会话。
- `List<Conversation> listConversations()`：加载会话列表。
- `void updateLastMessage(ChatMessage message)`：根据新消息更新会话摘要。
- `void pinConversation(String conversationId, boolean pinned)`：置顶或取消置顶。
- `void muteConversation(String conversationId, boolean muted)`：免打扰或取消免打扰。
- `void removeConversation(String conversationId)`：从本地移除会话。

作用：

- 管理会话列表、未读数、最后一条消息、置顶和免打扰。

### `org.pc.chat.MessageSyncService`

消息同步服务。

建议属性：

- `private final RealtimeWebSocketClient realtimeClient`：实时客户端。
- `private final MessageRepository messageRepository`：本地消息仓库。
- `private final ConversationRepository conversationRepository`：会话仓库。
- `private volatile boolean syncing`：是否正在同步。

建议方法：

- `void syncAfterLogin()`：登录后同步离线消息。
- `void syncConversation(String conversationId)`：同步指定会话。
- `void handleAck(String clientMessageId, String serverMessageId)`：处理服务端确认。
- `void handleDeliveryReceipt(String messageId)`：处理送达回执。
- `void handleReadReceipt(String conversationId, long userId, long readAt)`：处理已读回执。
- `long lastSyncCursor()`：读取本地同步游标。
- `void updateSyncCursor(long cursor)`：更新同步游标。

作用：

- 保证客户端断线、退出后重新登录还能补齐消息。

### `org.pc.chat.ChatMessage`

聊天消息实体。

建议属性：

- `private final String messageId`：服务端消息 ID。
- `private final String clientMessageId`：客户端临时消息 ID，用于发送前后匹配。
- `private final String conversationId`：所属会话 ID。
- `private final long senderId`：发送人 ID。
- `private final String senderName`：发送人名称。
- `private final MessageType type`：消息类型。
- `private final String content`：文本内容或图片说明。
- `private final String attachmentId`：附件 ID。
- `private final String localPath`：本地附件路径。
- `private final String remoteUrl`：远程附件地址。
- `private final MessageStatus status`：消息状态。
- `private final long createdAt`：创建时间。
- `private final long sentAt`：发送时间。

建议方法：

- `boolean isOutgoing(long currentUserId)`：是否为自己发送。
- `boolean isImage()`：是否图片消息。
- `boolean isText()`：是否文本消息。
- `ChatMessage withStatus(MessageStatus status)`：返回更新状态后的消息对象。
- `ChatMessage withServerId(String messageId)`：服务端确认后填充正式 ID。

作用：

- 表示单条聊天消息。

### `org.pc.chat.Conversation`

会话实体。

建议属性：

- `private final String conversationId`：会话 ID。
- `private final ConversationType type`：单聊或群聊。
- `private final String title`：会话标题。
- `private final String avatarUrl`：会话头像。
- `private final ChatMessage lastMessage`：最后一条消息。
- `private final int unreadCount`：未读数。
- `private final boolean pinned`：是否置顶。
- `private final boolean muted`：是否免打扰。
- `private final long updatedAt`：更新时间。

建议方法：

- `boolean isGroup()`：是否群聊。
- `boolean isSingle()`：是否单聊。
- `Conversation withLastMessage(ChatMessage message)`：更新最后消息。
- `Conversation withUnreadCount(int unreadCount)`：更新未读数。
- `Conversation markRead()`：清空未读数。

作用：

- 表示左侧会话列表中的一项。

### `org.pc.chat.MessageType`

消息类型枚举。

建议枚举值：

- `TEXT`：文本。
- `IMAGE`：图片。
- `FILE`：文件。
- `AUDIO_CALL`：语音通话记录。
- `VIDEO_CALL`：视频通话记录。
- `SYSTEM`：系统提示。

作用：

- 决定消息发送协议和 UI 渲染方式。

### `org.pc.chat.MessageStatus`

消息状态枚举。

建议枚举值：

- `SENDING`：发送中。
- `SENT`：已发送到服务端。
- `DELIVERED`：已送达对方。
- `READ`：已读。
- `FAILED`：发送失败。
- `REVOKED`：已撤回。

作用：

- 用于消息气泡旁边的状态展示和重发逻辑。

### `org.pc.chat.ConversationType`

会话类型枚举。

建议枚举值：

- `SINGLE`：单聊。
- `GROUP`：群聊。

作用：

- 区分单聊和群聊的业务处理。

## 五、contact 包

### `org.pc.contact.ContactService`

联系人业务服务。

建议属性：

- `private final RealtimeWebSocketClient realtimeClient`：实时客户端。
- `private final ContactRepository contactRepository`：联系人仓库。
- `private final UserSession session`：当前用户会话。

建议方法：

- `List<Contact> listContacts()`：读取联系人列表。
- `CompletableFuture<Void> sendAddContactRequest(String targetUsername, String remark)`：发送添加联系人申请。
- `void receiveContactRequest(ContactRequest request)`：处理收到的好友申请。
- `CompletableFuture<Void> acceptRequest(String requestId)`：同意好友申请。
- `CompletableFuture<Void> rejectRequest(String requestId, String reason)`：拒绝好友申请。
- `List<Contact> searchLocalContacts(String keyword)`：本地搜索联系人。
- `CompletableFuture<List<Contact>> searchRemoteUsers(String keyword)`：远程搜索用户。
- `void deleteContact(long contactUserId)`：删除联系人。
- `void updateRemark(long contactUserId, String remark)`：修改联系人备注。

作用：

- 管理联系人列表、好友申请、联系人搜索和备注。

### `org.pc.contact.ContactRepository`

联系人本地仓库。

建议属性：

- `private final ContactDao contactDao`：联系人 DAO。
- `private final ContactRequestDao contactRequestDao`：好友申请 DAO。

建议方法：

- `List<Contact> findAll()`：查询全部联系人。
- `Optional<Contact> findByUserId(long userId)`：按用户 ID 查询联系人。
- `void save(Contact contact)`：保存联系人。
- `void saveAll(List<Contact> contacts)`：批量保存联系人。
- `void delete(long userId)`：删除联系人。
- `List<Contact> search(String keyword)`：按关键字搜索联系人。
- `void saveRequest(ContactRequest request)`：保存好友申请。
- `List<ContactRequest> findPendingRequests()`：查询待处理申请。

作用：

- 封装联系人本地存储细节。

### `org.pc.contact.Contact`

联系人实体。

建议属性：

- `private final long userId`：联系人用户 ID。
- `private final String username`：用户名。
- `private final String displayName`：显示名。
- `private final String remark`：备注。
- `private final String avatarUrl`：头像。
- `private final ContactStatus status`：联系人状态。
- `private final long addedAt`：添加时间。
- `private final long updatedAt`：更新时间。

建议方法：

- `String displayTitle()`：优先返回备注，其次显示名，最后用户名。
- `boolean isBlocked()`：是否已拉黑。
- `Contact withRemark(String remark)`：返回修改备注后的联系人。
- `Contact withStatus(ContactStatus status)`：返回修改状态后的联系人。

作用：

- 表示通讯录中的一个联系人。

### `org.pc.contact.ContactRequest`

好友申请实体。

建议属性：

- `private final String requestId`：申请 ID。
- `private final long fromUserId`：申请人 ID。
- `private final String fromUsername`：申请人用户名。
- `private final long toUserId`：接收人 ID。
- `private final String remark`：申请备注。
- `private final ContactRequestStatus status`：申请状态。
- `private final long createdAt`：创建时间。
- `private final long handledAt`：处理时间。

建议方法：

- `boolean isPending()`：是否待处理。
- `ContactRequest accepted(long handledAt)`：返回同意后的申请对象。
- `ContactRequest rejected(long handledAt)`：返回拒绝后的申请对象。

作用：

- 表示添加联系人申请。

### `org.pc.contact.ContactStatus`

联系人状态枚举。

建议枚举值：

- `NORMAL`：正常。
- `BLOCKED`：已拉黑。
- `DELETED`：已删除。

作用：

- 控制联系人是否可聊天、是否展示。

### `org.pc.contact.ContactRequestStatus`

好友申请状态枚举。

建议枚举值：

- `PENDING`：待处理。
- `ACCEPTED`：已同意。
- `REJECTED`：已拒绝。
- `EXPIRED`：已过期。

作用：

- 管理好友申请生命周期。

## 六、group 包

### `org.pc.group.GroupService`

群聊业务服务。

建议属性：

- `private final RealtimeWebSocketClient realtimeClient`：实时客户端。
- `private final GroupRepository groupRepository`：群聊仓库。
- `private final ConversationService conversationService`：会话服务。
- `private final UserSession session`：当前用户会话。

建议方法：

- `CompletableFuture<Group> createGroup(String groupName, List<Long> memberIds)`：创建群聊。
- `CompletableFuture<Void> inviteMembers(String groupId, List<Long> memberIds)`：邀请成员。
- `CompletableFuture<Void> removeMember(String groupId, long memberId)`：移除成员。
- `CompletableFuture<Void> quitGroup(String groupId)`：退出群聊。
- `CompletableFuture<Void> dismissGroup(String groupId)`：解散群聊。
- `CompletableFuture<Void> renameGroup(String groupId, String newName)`：修改群名。
- `Group getGroup(String groupId)`：获取群信息。
- `List<GroupMember> listMembers(String groupId)`：获取群成员。
- `void handleGroupEvent(WsEnvelope envelope)`：处理群聊相关推送事件。

作用：

- 负责群聊创建、成员管理、群资料更新。

### `org.pc.group.GroupRepository`

群聊本地仓库。

建议属性：

- `private final GroupDao groupDao`：群 DAO。
- `private final GroupMemberDao groupMemberDao`：群成员 DAO。

建议方法：

- `void save(Group group)`：保存群信息。
- `Optional<Group> findById(String groupId)`：查询群。
- `List<Group> findAll()`：查询本地所有群。
- `void delete(String groupId)`：删除群。
- `void saveMembers(String groupId, List<GroupMember> members)`：保存群成员。
- `List<GroupMember> findMembers(String groupId)`：查询群成员。
- `void removeMember(String groupId, long userId)`：删除群成员。

作用：

- 封装群聊和群成员的本地存储。

### `org.pc.group.Group`

群聊实体。

建议属性：

- `private final String groupId`：群 ID。
- `private final String name`：群名称。
- `private final String avatarUrl`：群头像。
- `private final long ownerId`：群主 ID。
- `private final int memberCount`：成员数量。
- `private final long createdAt`：创建时间。
- `private final long updatedAt`：更新时间。

建议方法：

- `boolean isOwner(long userId)`：判断用户是否群主。
- `Group withName(String name)`：返回修改群名后的对象。
- `Group withMemberCount(int memberCount)`：返回修改成员数后的对象。

作用：

- 表示一个群聊。

### `org.pc.group.GroupMember`

群成员实体。

建议属性：

- `private final String groupId`：群 ID。
- `private final long userId`：成员用户 ID。
- `private final String username`：用户名。
- `private final String displayName`：显示名。
- `private final String groupNickname`：群昵称。
- `private final GroupRole role`：群角色。
- `private final long joinedAt`：入群时间。

建议方法：

- `boolean isOwner()`：是否群主。
- `boolean isAdmin()`：是否管理员。
- `String displayTitle()`：优先返回群昵称，其次显示名，最后用户名。
- `GroupMember withRole(GroupRole role)`：返回修改角色后的成员对象。

作用：

- 表示群聊中的一个成员。

### `org.pc.group.GroupRole`

群成员角色枚举。

建议枚举值：

- `OWNER`：群主。
- `ADMIN`：管理员。
- `MEMBER`：普通成员。

作用：

- 控制群管理权限。

### `org.pc.group.CreateGroupRequest`

创建群聊请求对象。

建议属性：

- `private final String groupName`：群名称。
- `private final List<Long> memberIds`：初始成员 ID 列表。
- `private final String avatarPath`：可选群头像路径。

建议方法：

- `String groupName()`：返回群名。
- `List<Long> memberIds()`：返回成员列表。
- `String avatarPath()`：返回头像路径。
- `boolean isValid()`：校验群名和成员数量。

作用：

- 封装创建群聊时 UI 传给业务层的数据。

## 七、call 包

### `org.pc.call.CallService`

音视频通话业务服务。

建议属性：

- `private final SipCallBridge sipCallBridge`：SIP 通话桥接。
- `private final RealtimeWebSocketClient realtimeClient`：实时信令客户端。
- `private final MediaDeviceService mediaDeviceService`：媒体设备服务。
- `private CallSession currentCallSession`：当前通话会话。
- `private final UserSession session`：当前用户会话。

建议方法：

- `CompletableFuture<CallSession> startAudioCall(long targetUserId)`：发起语音通话。
- `CompletableFuture<CallSession> startVideoCall(long targetUserId)`：发起视频通话。
- `void receiveIncomingCall(CallSession session)`：处理来电。
- `void acceptCall(String callId)`：接听。
- `void rejectCall(String callId)`：拒接。
- `void hangup(String callId)`：挂断。
- `void toggleMute(boolean muted)`：静音/取消静音。
- `void toggleCamera(boolean enabled)`：开关摄像头。
- `void switchCamera(String deviceId)`：切换摄像头。
- `Optional<CallSession> currentCall()`：返回当前通话。

作用：

- 管理音视频通话生命周期。

### `org.pc.call.CallSession`

通话会话实体。

建议属性：

- `private final String callId`：通话 ID。
- `private final long callerId`：主叫用户 ID。
- `private final long calleeId`：被叫用户 ID。
- `private final CallType type`：语音或视频。
- `private final CallState state`：当前通话状态。
- `private final long startedAt`：发起时间。
- `private final long acceptedAt`：接听时间。
- `private final long endedAt`：结束时间。
- `private final String sipCallId`：底层 SIP 通话 ID。

建议方法：

- `boolean isIncoming(long currentUserId)`：对当前用户来说是否来电。
- `boolean isActive()`：是否通话中。
- `CallSession withState(CallState state)`：返回更新状态后的对象。
- `long durationSeconds()`：计算通话时长。

作用：

- 表示一次语音或视频通话。

### `org.pc.call.CallType`

通话类型枚举。

建议枚举值：

- `AUDIO`：语音通话。
- `VIDEO`：视频通话。

作用：

- 区分通话类型。

### `org.pc.call.CallState`

通话状态枚举。

建议枚举值：

- `IDLE`：空闲。
- `OUTGOING`：呼出中。
- `INCOMING`：来电中。
- `RINGING`：振铃中。
- `CONNECTING`：连接中。
- `ACTIVE`：通话中。
- `ENDED`：已结束。
- `FAILED`：失败。
- `REJECTED`：已拒接。
- `MISSED`：未接。

作用：

- 驱动通话 UI 展示和按钮状态。

### `org.pc.call.IncomingCallHandler`

来电处理器。

建议属性：

- `private final CallService callService`：通话服务。
- `private final Consumer<CallSession> showIncomingCallView`：显示来电弹窗的回调。

建议方法：

- `void onIncomingCall(CallSession session)`：收到来电事件。
- `void accept(CallSession session)`：接听来电。
- `void reject(CallSession session)`：拒接来电。
- `void timeout(CallSession session)`：来电超时处理。

作用：

- 专门处理来电提示、超时、接听、拒接逻辑。

### `org.pc.call.MediaDeviceService`

媒体设备服务。

建议属性：

- `private List<MediaDevice> microphones`：麦克风列表。
- `private List<MediaDevice> speakers`：扬声器列表。
- `private List<MediaDevice> cameras`：摄像头列表。
- `private MediaDevice selectedMicrophone`：当前麦克风。
- `private MediaDevice selectedSpeaker`：当前扬声器。
- `private MediaDevice selectedCamera`：当前摄像头。

建议方法：

- `List<MediaDevice> listMicrophones()`：列出麦克风。
- `List<MediaDevice> listSpeakers()`：列出扬声器。
- `List<MediaDevice> listCameras()`：列出摄像头。
- `void selectMicrophone(String deviceId)`：选择麦克风。
- `void selectSpeaker(String deviceId)`：选择扬声器。
- `void selectCamera(String deviceId)`：选择摄像头。
- `void refreshDevices()`：刷新设备列表。

作用：

- 管理本机音频和视频设备。

### `org.pc.call.MediaDevice`

媒体设备实体。

建议属性：

- `private final String deviceId`：设备 ID。
- `private final String name`：设备名称。
- `private final MediaDeviceType type`：设备类型。
- `private final boolean defaultDevice`：是否默认设备。

建议方法：

- `String deviceId()`：返回设备 ID。
- `String name()`：返回设备名称。
- `MediaDeviceType type()`：返回设备类型。
- `boolean defaultDevice()`：是否默认设备。

作用：

- 表示麦克风、扬声器、摄像头等设备。

### `org.pc.call.MediaDeviceType`

媒体设备类型枚举。

建议枚举值：

- `MICROPHONE`：麦克风。
- `SPEAKER`：扬声器。
- `CAMERA`：摄像头。

作用：

- 区分设备用途。

## 八、sip 包

### `org.pc.sip.SipClient`

SIP 客户端外观类。

建议属性：

- `private final Pjsua2Endpoint endpoint`：PJSUA2 封装对象。
- `private SipAccountConfig accountConfig`：当前 SIP 账号配置。
- `private boolean started`：SIP 栈是否已启动。

建议方法：

- `void start()`：启动 SIP 栈。
- `void stop()`：停止 SIP 栈。
- `void configure(SipAccountConfig config)`：配置 SIP 账号。
- `void register()`：注册 SIP 账号。
- `void unregister()`：注销 SIP 账号。
- `String makeCall(String targetSipUri, boolean video)`：发起通话。
- `void answerCall(String sipCallId)`：接听。
- `void hangupCall(String sipCallId)`：挂断。
- `boolean isStarted()`：是否已启动。

作用：

- 为业务层提供简单稳定的 SIP 操作入口。

### `org.pc.sip.SipAccountConfig`

SIP 账号配置。

建议属性：

- `private final String sipUsername`：SIP 用户名。
- `private final String sipDomain`：SIP 域。
- `private final String sipPassword`：SIP 密码。
- `private final String proxyHost`：代理服务器地址。
- `private final int proxyPort`：代理端口。
- `private final String transport`：传输协议，例如 UDP/TCP/TLS。

建议方法：

- `String sipUsername()`：返回 SIP 用户。
- `String sipDomain()`：返回 SIP 域。
- `String sipPassword()`：返回 SIP 密码。
- `String sipUri()`：返回 `sip:username@domain`。
- `String registrarUri()`：返回注册服务器 URI。
- `boolean isValid()`：校验配置是否完整。

作用：

- 表示用户的 SIP 注册配置。

### `org.pc.sip.SipRegistrationManager`

SIP 注册管理器。

建议属性：

- `private final SipClient sipClient`：SIP 客户端。
- `private SipAccountConfig currentConfig`：当前配置。
- `private boolean registered`：是否已注册。

建议方法：

- `void register(SipAccountConfig config)`：注册账号。
- `void refreshRegistration()`：刷新注册。
- `void unregister()`：注销。
- `boolean isRegistered()`：是否已注册。
- `SipAccountConfig currentConfig()`：返回当前配置。

作用：

- 专门负责 SIP 注册生命周期。

### `org.pc.sip.SipCallBridge`

SIP 通话桥接类。

建议属性：

- `private final SipClient sipClient`：SIP 客户端。
- `private final Map<String, CallSession> callSessions`：SIP callId 与业务通话对象的映射。

建议方法：

- `CallSession startCall(long targetUserId, String targetSipUri, CallType type)`：发起 SIP 通话并创建业务会话。
- `void answer(String callId)`：接听通话。
- `void hangup(String callId)`：挂断通话。
- `void onSipIncomingCall(String sipCallId, String fromUri)`：底层 SIP 来电回调。
- `void onSipCallStateChanged(String sipCallId, CallState state)`：底层 SIP 状态变化回调。
- `Optional<CallSession> findBySipCallId(String sipCallId)`：按 SIP callId 查询业务会话。

作用：

- 把 PJSUA2/SIP 层的通话事件转换成业务层 `CallSession`。

### `org.pc.sip.Pjsua2Endpoint`

PJSUA2 底层封装。

建议属性：

- `private org.pjsip.pjsua2.Endpoint endpoint`：PJSUA2 Endpoint。
- `private org.pjsip.pjsua2.Account account`：PJSUA2 账号对象。
- `private boolean initialized`：是否初始化完成。

建议方法：

- `void init()`：初始化 PJSUA2。
- `void createTransport(int port)`：创建 SIP transport。
- `void start()`：启动 endpoint。
- `void shutdown()`：关闭 endpoint。
- `void createAccount(SipAccountConfig config)`：创建 SIP 账号。
- `String makeCall(String sipUri, boolean video)`：发起底层 SIP 通话。
- `void answer(String sipCallId)`：接听底层通话。
- `void hangup(String sipCallId)`：挂断底层通话。

作用：

- 隔离 PJSUA2 API，避免业务层直接依赖复杂原生接口。

## 九、media 包

### `org.pc.media.AttachmentService`

附件业务服务。

建议属性：

- `private final LocalAttachmentStore localAttachmentStore`：本地附件存储。
- `private final ThumbnailGenerator thumbnailGenerator`：缩略图生成器。
- `private final RealtimeWebSocketClient realtimeClient`：实时客户端或上传请求入口。

建议方法：

- `Attachment prepareImage(Path imagePath)`：发送前处理图片。
- `Attachment saveIncomingAttachment(Attachment attachment, byte[] data)`：保存收到的附件。
- `Path resolveLocalPath(String attachmentId)`：查询本地文件路径。
- `CompletableFuture<Attachment> upload(Path path)`：上传附件。
- `CompletableFuture<Path> download(String attachmentId, String remoteUrl)`：下载附件。
- `boolean existsLocal(String attachmentId)`：本地是否已有附件。

作用：

- 统一处理图片、文件等附件的保存、上传、下载。

### `org.pc.media.LocalAttachmentStore`

本地附件文件存储。

建议属性：

- `private final Path rootDir`：附件根目录。
- `private final Path imageDir`：图片目录。
- `private final Path thumbnailDir`：缩略图目录。

建议方法：

- `Path save(String attachmentId, InputStream inputStream)`：保存附件文件。
- `Path copyFrom(Path sourcePath, String attachmentId)`：复制本地文件到附件目录。
- `Optional<Path> find(String attachmentId)`：查询附件路径。
- `void delete(String attachmentId)`：删除附件文件。
- `Path thumbnailPath(String attachmentId)`：返回缩略图路径。
- `void ensureDirectories()`：确保目录存在。

作用：

- 管理 PC 本地附件文件目录。

### `org.pc.media.ImageMessageService`

图片消息服务。

建议属性：

- `private final AttachmentService attachmentService`：附件服务。
- `private final ChatService chatService`：聊天服务。

建议方法：

- `CompletableFuture<ChatMessage> sendImage(String conversationId, Path imagePath)`：发送图片消息。
- `boolean isSupportedImage(Path path)`：判断是否支持该图片格式。
- `Dimension readImageSize(Path path)`：读取图片尺寸。
- `Attachment createImageAttachment(Path imagePath)`：创建图片附件对象。

作用：

- 把图片处理和聊天发送组合起来。

### `org.pc.media.ThumbnailGenerator`

缩略图生成器。

建议属性：

- `private final int maxWidth`：缩略图最大宽度。
- `private final int maxHeight`：缩略图最大高度。

建议方法：

- `Path generate(Path sourceImage, Path targetPath)`：生成缩略图。
- `BufferedImage resize(BufferedImage source)`：缩放图片。
- `boolean shouldGenerate(Path sourceImage)`：判断是否需要生成缩略图。

作用：

- 为聊天列表和消息气泡生成轻量预览图。

### `org.pc.media.Attachment`

附件实体。

建议属性：

- `private final String attachmentId`：附件 ID。
- `private final String fileName`：文件名。
- `private final String contentType`：MIME 类型。
- `private final long size`：文件大小。
- `private final String localPath`：本地路径。
- `private final String remoteUrl`：远程地址。
- `private final String thumbnailPath`：缩略图路径。

建议方法：

- `boolean isImage()`：是否图片。
- `boolean hasLocalFile()`：是否存在本地文件。
- `Attachment withRemoteUrl(String remoteUrl)`：返回更新远程地址后的对象。
- `Attachment withThumbnail(String thumbnailPath)`：返回更新缩略图后的对象。

作用：

- 表示图片、文件等消息附件。

## 十、storage 包

### `org.pc.storage.LocalDatabase`

本地数据库入口。

建议属性：

- `private final String jdbcUrl`：本地数据库 JDBC 地址。
- `private Connection connection`：数据库连接。
- `private final DatabaseMigrator migrator`：数据库迁移器。

建议方法：

- `void open()`：打开数据库连接。
- `void close()`：关闭连接。
- `Connection connection()`：返回当前连接。
- `void migrate()`：执行建表和版本迁移。
- `boolean isOpen()`：连接是否可用。

作用：

- 管理本地聊天记录、联系人、群聊、附件索引数据库。
- 可以使用 SQLite 或 H2。当前 `pom.xml` 还没有本地数据库依赖，需要后续添加。

### `org.pc.storage.DatabaseMigrator`

本地数据库迁移器。

建议属性：

- `private final Connection connection`：数据库连接。
- `private final List<Migration> migrations`：迁移脚本列表。

建议方法：

- `void migrate()`：执行所有未执行迁移。
- `int currentVersion()`：读取当前数据库版本。
- `void apply(Migration migration)`：执行单个迁移。
- `void createVersionTableIfAbsent()`：创建版本表。

作用：

- 负责本地表结构创建和升级。

### `org.pc.storage.MessageDao`

消息 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void insert(ChatMessage message)`：插入消息。
- `void updateStatus(String messageId, MessageStatus status)`：更新消息状态。
- `void updateServerId(String clientMessageId, String serverMessageId)`：更新服务端消息 ID。
- `List<ChatMessage> findByConversationId(String conversationId, int limit, long beforeCreatedAt)`：分页查询会话消息。
- `Optional<ChatMessage> findById(String messageId)`：按 ID 查询消息。
- `void deleteLocal(String messageId)`：删除本地消息。
- `void markConversationRead(String conversationId)`：标记会话消息已读。

作用：

- 负责聊天消息的本地存储和读取。

### `org.pc.storage.ConversationDao`

会话 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void upsert(Conversation conversation)`：新增或更新会话。
- `Optional<Conversation> findById(String conversationId)`：按 ID 查询会话。
- `List<Conversation> findAllOrderByUpdatedAt()`：按更新时间查询会话列表。
- `void updateUnreadCount(String conversationId, int unreadCount)`：更新未读数。
- `void updateLastMessage(String conversationId, ChatMessage lastMessage)`：更新最后一条消息。
- `void delete(String conversationId)`：删除会话。

作用：

- 负责会话列表本地持久化。

### `org.pc.storage.ContactDao`

联系人 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void upsert(Contact contact)`：新增或更新联系人。
- `Optional<Contact> findByUserId(long userId)`：按用户 ID 查询。
- `List<Contact> findAll()`：查询全部联系人。
- `List<Contact> search(String keyword)`：搜索联系人。
- `void delete(long userId)`：删除联系人。

作用：

- 负责联系人本地持久化。

### `org.pc.storage.GroupDao`

群聊 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void upsert(Group group)`：新增或更新群。
- `Optional<Group> findById(String groupId)`：查询群。
- `List<Group> findAll()`：查询所有群。
- `void delete(String groupId)`：删除群。

作用：

- 负责群聊资料本地持久化。

### `org.pc.storage.GroupMemberDao`

群成员 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void replaceMembers(String groupId, List<GroupMember> members)`：替换群成员列表。
- `void upsertMember(GroupMember member)`：新增或更新成员。
- `List<GroupMember> findByGroupId(String groupId)`：查询群成员。
- `void deleteMember(String groupId, long userId)`：删除成员。

作用：

- 负责群成员本地持久化。

### `org.pc.storage.AttachmentDao`

附件 DAO。

建议属性：

- `private final Connection connection`：数据库连接。

建议方法：

- `void insert(Attachment attachment)`：插入附件记录。
- `void updateRemoteUrl(String attachmentId, String remoteUrl)`：更新远程地址。
- `void updateLocalPath(String attachmentId, String localPath)`：更新本地路径。
- `Optional<Attachment> findById(String attachmentId)`：查询附件。
- `void delete(String attachmentId)`：删除附件记录。

作用：

- 保存附件 ID、本地路径、远程地址、缩略图路径等索引信息。

## 十一、viewmodel 包

### `org.pc.viewmodel.HomeViewModel`

主界面状态模型。

建议属性：

- `private final ConversationService conversationService`：会话服务。
- `private final ContactService contactService`：联系人服务。
- `private final ObservableList<Conversation> conversations`：会话列表。
- `private final ObservableList<Contact> contacts`：联系人列表。
- `private final ObjectProperty<Conversation> selectedConversation`：当前选中会话。
- `private final StringProperty connectionStateText`：连接状态文案。

建议方法：

- `void loadInitialData()`：加载会话和联系人。
- `void selectConversation(Conversation conversation)`：选中会话。
- `ObservableList<Conversation> conversations()`：返回会话列表。
- `ObservableList<Contact> contacts()`：返回联系人列表。
- `ObjectProperty<Conversation> selectedConversationProperty()`：当前会话属性。
- `void refreshConnectionState(ConnectionState state)`：刷新连接状态。

作用：

- 为 `HomeView` 提供可绑定状态。

### `org.pc.viewmodel.ChatViewModel`

聊天页面状态模型。

建议属性：

- `private final ChatService chatService`：聊天服务。
- `private final Conversation conversation`：当前会话。
- `private final ObservableList<ChatMessage> messages`：消息列表。
- `private final BooleanProperty sending`：是否正在发送。
- `private final StringProperty draftText`：输入框草稿。

建议方法：

- `void loadHistory()`：加载历史消息。
- `void sendText()`：发送当前草稿文本。
- `void sendImage(Path imagePath)`：发送图片。
- `void appendMessage(ChatMessage message)`：追加新消息。
- `void markAsRead()`：标记已读。
- `ObservableList<ChatMessage> messages()`：返回消息列表。
- `StringProperty draftTextProperty()`：返回输入草稿属性。
- `BooleanProperty sendingProperty()`：返回发送状态属性。

作用：

- 隔离 `ChatView` 和 `ChatService`。
- 负责把业务结果转换为 JavaFX 可观察状态。

### `org.pc.viewmodel.ContactViewModel`

联系人页面状态模型。

建议属性：

- `private final ContactService contactService`：联系人服务。
- `private final ObservableList<Contact> contacts`：联系人列表。
- `private final ObservableList<ContactRequest> pendingRequests`：待处理申请。
- `private final StringProperty keyword`：搜索关键字。

建议方法：

- `void loadContacts()`：加载联系人。
- `void loadPendingRequests()`：加载好友申请。
- `void search(String keyword)`：搜索联系人。
- `void sendAddRequest(String targetUsername, String remark)`：发送好友申请。
- `void accept(ContactRequest request)`：同意申请。
- `void reject(ContactRequest request)`：拒绝申请。
- `ObservableList<Contact> contacts()`：返回联系人列表。
- `ObservableList<ContactRequest> pendingRequests()`：返回申请列表。

作用：

- 为联系人 UI 提供状态和操作入口。

### `org.pc.viewmodel.GroupViewModel`

群聊页面或创建群聊弹窗状态模型。

建议属性：

- `private final GroupService groupService`：群聊服务。
- `private final ObservableList<Contact> selectableContacts`：可选择联系人。
- `private final ObservableList<Contact> selectedContacts`：已选择联系人。
- `private final StringProperty groupName`：群名。
- `private final BooleanProperty creating`：是否正在创建。

建议方法：

- `void loadSelectableContacts()`：加载可选联系人。
- `void selectContact(Contact contact)`：选择联系人。
- `void unselectContact(Contact contact)`：取消选择。
- `CompletableFuture<Group> createGroup()`：创建群聊。
- `boolean canCreate()`：是否满足创建条件。
- `ObservableList<Contact> selectedContacts()`：返回已选联系人。

作用：

- 管理创建群聊、邀请成员等 UI 状态。

### `org.pc.viewmodel.CallViewModel`

通话页面状态模型。

建议属性：

- `private final CallService callService`：通话服务。
- `private final ObjectProperty<CallSession> currentCall`：当前通话。
- `private final BooleanProperty muted`：是否静音。
- `private final BooleanProperty cameraEnabled`：摄像头是否开启。
- `private final StringProperty durationText`：通话时长显示。

建议方法：

- `void startAudioCall(long targetUserId)`：发起语音通话。
- `void startVideoCall(long targetUserId)`：发起视频通话。
- `void accept()`：接听。
- `void reject()`：拒接。
- `void hangup()`：挂断。
- `void toggleMute()`：切换静音。
- `void toggleCamera()`：切换摄像头。
- `void updateDuration()`：刷新通话时长。
- `ObjectProperty<CallSession> currentCallProperty()`：返回当前通话属性。

作用：

- 为通话 UI 提供状态绑定和按钮操作。

## 十二、建议实现顺序

建议不要一次性创建所有类并填满逻辑，优先做最小闭环：

1. 创建 `session`、`websocket` 基础类：`UserSession`、`AppContext`、`RealtimeWebSocketClient`、`RealtimeEventRouter`。
2. 创建 `storage` 最小表：`LocalDatabase`、`DatabaseMigrator`、`MessageDao`、`ConversationDao`。
3. 创建 `chat` 最小闭环：`ChatMessage`、`Conversation`、`ChatService`、`ConversationService`。
4. 扩展 `HomeView`、`ChatView`、`HomeViewModel`、`ChatViewModel`，完成文本消息发送和本地读取。
5. 增加 `media`，完成图片消息。
6. 增加 `contact`，完成添加联系人和联系人列表。
7. 增加 `group`，完成发起群聊和群消息。
8. 最后扩展 `sip` 和 `call`，完成音视频通话。

## 十三、需要同步扩展的 common/server

PC 端新增类后，服务端和公共协议也必须配套扩展：

- `org.common.websocket.WsEnvelope`：统一实时消息外层协议。
- `org.common.chat.ChatProtocol`：聊天消息协议。
- `org.common.contact.ContactProtocol`：联系人协议。
- `org.common.group.GroupProtocol`：群聊协议。
- `org.common.call.CallSignalProtocol`：通话信令协议。
- `org.server.websocket.RealtimeServer`：实时 WebSocket 服务端。
- `org.server.chat.ChatRepository`：服务端聊天记录存储。
- `org.server.contact.ContactRepository`：服务端联系人存储。
- `org.server.group.GroupRepository`：服务端群聊存储。

否则 PC 端只能完成 UI 和本地结构，无法真正跨客户端通信。
