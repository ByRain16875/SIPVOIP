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