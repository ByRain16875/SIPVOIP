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