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