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