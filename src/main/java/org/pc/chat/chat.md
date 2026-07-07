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