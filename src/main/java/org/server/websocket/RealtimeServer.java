package org.server.websocket;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.common.call.CallSignalProtocol;
import org.common.chat.ChatProtocol;
import org.common.contact.ContactProtocol;
import org.common.group.GroupProtocol;
import org.common.websocket.WsEnvelope;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.pc.chat.ChatMessage;
import org.pc.chat.MessageStatus;
import org.pc.contact.Contact;
import org.pc.contact.ContactRequest;
import org.pc.contact.ContactRequestStatus;
import org.pc.contact.ContactStatus;
import org.pc.group.Group;
import org.pc.group.GroupMember;
import org.pc.group.GroupRole;
import org.server.chat.ChatRepository;
import org.server.contact.ContactRepository;
import org.server.group.GroupRepository;

public class RealtimeServer extends WebSocketServer {
    private static final String EVENT_AUTH = "auth";
    private static final String EVENT_AUTH_ACK = "auth.ack";
    private static final String EVENT_ERROR = "error";
    private static final String EVENT_ATTACHMENT_UPLOAD_REQUEST = "attachment.upload.request";
    private static final String EVENT_ATTACHMENT_UPLOADED = "attachment.uploaded";

    private final ConcurrentMap<WebSocket, ClientSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentMap<Long, Set<WebSocket>> connectionsByUserId = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Set<WebSocket>> connectionsByUsername = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Long> userIdsByUsername = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ContactRepository.ContactRequestRecord> contactRequests = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, CallRecord> calls = new ConcurrentHashMap<>();
    private final ChatRepository chatRepository;
    private final ContactRepository contactRepository;
    private final GroupRepository groupRepository;

    public RealtimeServer(InetSocketAddress address) {
        this(address, new ChatRepository(), new ContactRepository(), new GroupRepository());
    }

    public RealtimeServer(InetSocketAddress address, ChatRepository chatRepository) {
        this(address, chatRepository, new ContactRepository(), new GroupRepository());
    }

    public RealtimeServer(InetSocketAddress address, ChatRepository chatRepository, ContactRepository contactRepository) {
        this(address, chatRepository, contactRepository, new GroupRepository());
    }

    public RealtimeServer(InetSocketAddress address, ChatRepository chatRepository, ContactRepository contactRepository, GroupRepository groupRepository) {
        super(address);
        this.chatRepository = Objects.requireNonNull(chatRepository, "chatRepository");
        this.contactRepository = Objects.requireNonNull(contactRepository, "contactRepository");
        this.groupRepository = Objects.requireNonNull(groupRepository, "groupRepository");
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(property("sipvoip.realtime.ws.port", "SIPVOIP_REALTIME_WS_PORT", "8080"));
        ChatRepository chatRepository = new ChatRepository();
        ContactRepository contactRepository = new ContactRepository();
        GroupRepository groupRepository = new GroupRepository();
        chatRepository.initSchema();
        contactRepository.initSchema();
        groupRepository.initSchema();

        RealtimeServer server = new RealtimeServer(new InetSocketAddress(port), chatRepository, contactRepository, groupRepository);
        server.start();
        System.out.println("WebSocket实时服务已启动: ws://localhost:" + port + "/realtime");
    }

    @Override
    public void onOpen(WebSocket connection, ClientHandshake handshake) {
        sessions.put(connection, new ClientSession());
        System.out.println("实时客户端已连接: " + connection.getRemoteSocketAddress());
    }

    @Override
    public void onClose(WebSocket connection, int code, String reason, boolean remote) {
        unregister(connection);
        System.out.println("实时客户端已断开: " + connection.getRemoteSocketAddress());
    }

    @Override
    public void onMessage(WebSocket connection, String message) {
        logReceived(connection, message);
        WsEnvelope envelope = WsEnvelope.parse(message);
        if (isBlank(envelope.eventType())) {
            sendError(connection, envelope, "事件类型不能为空");
            return;
        }

        try {
            route(connection, envelope);
        } catch (RuntimeException exception) {
            sendError(connection, envelope, exception.getMessage());
        }
    }

    @Override
    public void onError(WebSocket connection, Exception exception) {
        if (connection != null) {
            unregister(connection);
        }
        exception.printStackTrace();
    }

    @Override
    public void onStart() {
        setConnectionLostTimeout(60);
    }

    private void route(WebSocket connection, WsEnvelope envelope) {
        switch (envelope.eventType()) {
            case EVENT_AUTH -> handleAuth(connection, envelope);
            case ChatProtocol.CHAT_MESSAGE_SEND -> handleChatMessage(connection, envelope);
            case ChatProtocol.GROUP_MESSAGE_SEND -> handleGroupMessage(connection, envelope);
            case ChatProtocol.CHAT_CONVERSATION_READ, ChatProtocol.CHAT_MESSAGE_REVOKE -> forwardChatEvent(connection, envelope);
            case ContactProtocol.CONTACT_REQUEST_ADD -> handleContactRequestAdd(connection, envelope);
            case ContactProtocol.CONTACT_REQUEST_ACCEPT, ContactProtocol.CONTACT_REQUEST_REJECT -> handleContactRequestAction(connection, envelope);
            case ContactProtocol.CONTACT_USER_SEARCH -> handleUserSearch(connection, envelope);
            case ContactProtocol.CONTACT_DELETE, ContactProtocol.CONTACT_REMARK_UPDATE -> handleContactUpdate(connection, envelope);
            case GroupProtocol.GROUP_CREATE -> handleGroupCreate(connection, envelope);
            case GroupProtocol.GROUP_RENAME -> handleGroupRename(connection, envelope);
            case GroupProtocol.GROUP_MEMBER_INVITE -> handleGroupMemberInvite(connection, envelope);
            case GroupProtocol.GROUP_MEMBER_REMOVE -> handleGroupMemberRemove(connection, envelope);
            case GroupProtocol.GROUP_QUIT -> handleGroupQuit(connection, envelope);
            case GroupProtocol.GROUP_DISMISS -> handleGroupDismiss(connection, envelope);
            case CallSignalProtocol.CALL_INVITE -> handleCallInvite(connection, envelope);
            case CallSignalProtocol.CALL_ACCEPT, CallSignalProtocol.CALL_REJECT, CallSignalProtocol.CALL_HANGUP,
                    CallSignalProtocol.CALL_STATE -> handleCallSignal(connection, envelope);
            case EVENT_ATTACHMENT_UPLOAD_REQUEST -> handleAttachmentUpload(connection, envelope);
            default -> broadcastExcept(connection, envelope);
        }
    }

    private void handleAuth(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = parseObject(envelope.payload());
        long userId = parseLong(payload.get("userId"), 0L);
        String username = payload.get("username");
        register(connection, userId, username);
        send(connection, reply(envelope, EVENT_AUTH_ACK, "{"
                + jsonField("success", "true") + ","
                + numericField("userId", userId) + ","
                + jsonField("username", username)
                + "}"));
        sendOfflineMessages(connection, userId);
        sendPendingContactRequests(connection, userId);
    }

    private void handleChatMessage(WebSocket connection, WsEnvelope envelope) {
        ChatMessage message = ChatProtocol.messageFromPayload(envelope.payload());
        if (message == null) {
            sendError(connection, envelope, "聊天消息 payload 无效");
            return;
        }

        register(connection, message.senderId(), message.senderName());
        ChatMessage serverMessage = normalizeMessage(message, false);
        Collection<Long> users = singleConversationUsers(serverMessage.conversationId(), serverMessage.senderId());
        saveChatMessage(serverMessage, users);
        WsEnvelope senderEnvelope = reply(envelope, ChatProtocol.CHAT_MESSAGE_RECEIVED, ChatProtocol.messagePayload(serverMessage));
        WsEnvelope receiverEnvelope = reply(envelope, ChatProtocol.CHAT_MESSAGE, ChatProtocol.messagePayload(serverMessage));
        send(connection, senderEnvelope);
        sendToUsers(users, receiverEnvelope, Set.of(connection));
    }

    private void handleGroupMessage(WebSocket connection, WsEnvelope envelope) {
        ChatMessage message = ChatProtocol.messageFromPayload(envelope.payload());
        if (message == null) {
            sendError(connection, envelope, "群消息 payload 无效");
            return;
        }

        register(connection, message.senderId(), message.senderName());
        ChatMessage serverMessage = normalizeMessage(message, true);
        String groupId = ChatProtocol.extractGroupId(serverMessage.conversationId());
        Collection<Long> users = groupMembers(groupId);
        saveChatMessage(serverMessage, withSender(users, serverMessage.senderId()));
        WsEnvelope senderEnvelope = reply(envelope, ChatProtocol.GROUP_MESSAGE_RECEIVED, ChatProtocol.messagePayload(serverMessage));
        WsEnvelope receiverEnvelope = reply(envelope, ChatProtocol.GROUP_MESSAGE, ChatProtocol.messagePayload(serverMessage));
        send(connection, senderEnvelope);
        sendToUsers(users, receiverEnvelope, Set.of(connection));
    }

    private void forwardChatEvent(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = ChatProtocol.parse(envelope.payload());
        String conversationId = payload.get(ChatProtocol.FIELD_CONVERSATION_ID);
        updateChatEventState(connection, envelope);
        if (ChatProtocol.isGroupConversation(conversationId)) {
            sendToUsers(groupMembers(ChatProtocol.extractGroupId(conversationId)), envelope, Set.of(connection));
            return;
        }
        sendToUsers(singleConversationUsers(conversationId, session(connection).userId()), envelope, Set.of(connection));
    }

    private void handleContactRequestAdd(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = ContactProtocol.parse(envelope.payload());
        String requestId = firstNonBlank(payload.get(ContactProtocol.FIELD_REQUEST_ID), UUID.randomUUID().toString());
        long fromUserId = parseLong(payload.get(ContactProtocol.FIELD_FROM_USER_ID), session(connection).userId());
        String fromUsername = firstNonBlank(payload.get(ContactProtocol.FIELD_FROM_USERNAME), session(connection).username());
        String targetUsername = payload.get(ContactProtocol.FIELD_TARGET_USERNAME);
        long toUserId = resolveUserId(targetUsername, parseLong(payload.get(ContactProtocol.FIELD_TO_USER_ID), 0L));
        long createdAt = parseLong(payload.get(ContactProtocol.FIELD_CREATED_AT), System.currentTimeMillis());
        ContactRequest request = new ContactRequest(requestId, fromUserId, fromUsername, toUserId, payload.get(ContactProtocol.FIELD_REMARK), ContactRequestStatus.PENDING, createdAt, 0L);

        register(connection, fromUserId, fromUsername);
        ContactRepository.ContactRequestRecord record = saveContactRequest(request, targetUsername);
        WsEnvelope received = reply(envelope, ContactProtocol.CONTACT_REQUEST_RECEIVED, ContactProtocol.requestPayload(record.request()));
        if (record.request().toUserId() > 0) {
            sendToUsers(List.of(record.request().toUserId()), received, Set.of());
        } else {
            sendToUsername(record.targetUsername(), received, Set.of());
        }
    }

    private void handleContactRequestAction(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = ContactProtocol.parse(envelope.payload());
        String requestId = payload.get(ContactProtocol.FIELD_REQUEST_ID);
        ContactRepository.ContactRequestRecord record = findContactRequest(requestId)
                .orElseGet(() -> fallbackContactRequestRecord(envelope.payload()));
        ContactRequest baseRequest = record == null ? null : record.request();
        if (baseRequest == null) {
            sendError(connection, envelope, "联系人请求不存在: " + requestId);
            return;
        }

        long handledAt = parseLong(payload.get(ContactProtocol.FIELD_HANDLED_AT), System.currentTimeMillis());
        ContactRequest normalizedRequest = new ContactRequest(
                baseRequest.requestId(),
                nonZero(parseLong(payload.get(ContactProtocol.FIELD_FROM_USER_ID), 0L), baseRequest.fromUserId()),
                baseRequest.fromUsername(),
                nonZero(parseLong(payload.get(ContactProtocol.FIELD_TO_USER_ID), 0L), baseRequest.toUserId()),
                baseRequest.remark(),
                baseRequest.status(),
                baseRequest.createdAt(),
                baseRequest.handledAt()
        );
        String reason = payload.get(ContactProtocol.FIELD_REASON);

        if (ContactProtocol.CONTACT_REQUEST_ACCEPT.equals(envelope.eventType())) {
            ContactRepository.AcceptedContacts accepted = acceptContactRequest(normalizedRequest, record.targetUsername(), handledAt);
            WsEnvelope handledEnvelope = reply(envelope, ContactProtocol.CONTACT_REQUEST_HANDLED, ContactProtocol.requestActionPayload(accepted.request(), reason));
            sendToUsers(List.of(accepted.request().fromUserId(), accepted.request().toUserId()), handledEnvelope, Set.of());
            sendContactUpdated(accepted.request().fromUserId(), accepted.requesterSideContact());
            sendContactUpdated(accepted.request().toUserId(), accepted.receiverSideContact());
            return;
        }

        ContactRepository.ContactRequestRecord rejected = rejectContactRequest(normalizedRequest, record.targetUsername(), handledAt);
        WsEnvelope handledEnvelope = reply(envelope, ContactProtocol.CONTACT_REQUEST_HANDLED, ContactProtocol.requestActionPayload(rejected.request(), reason));
        sendToUsers(List.of(rejected.request().fromUserId(), rejected.request().toUserId()), handledEnvelope, Set.of());
    }

    private void handleUserSearch(WebSocket connection, WsEnvelope envelope) {
        String keyword = ContactProtocol.parse(envelope.payload()).get(ContactProtocol.FIELD_KEYWORD);
        List<Contact> contacts = searchUsers(keyword, session(connection).userId());
        for (Contact contact : contacts) {
            send(connection, reply(envelope, ContactProtocol.CONTACT_USER_SEARCH_RESULT, ContactProtocol.contactPayload(contact)));
        }
    }

    private void handleContactUpdate(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = ContactProtocol.parse(envelope.payload());
        long contactUserId = parseLong(payload.get(ContactProtocol.FIELD_USER_ID), 0L);
        if (contactUserId <= 0) {
            sendError(connection, envelope, "联系人 userId 无效");
            return;
        }
        long senderUserId = session(connection).userId();
        ContactStatus status = ContactProtocol.CONTACT_DELETE.equals(envelope.eventType()) ? ContactStatus.DELETED : ContactStatus.NORMAL;
        Contact contact = ContactProtocol.CONTACT_DELETE.equals(envelope.eventType())
                ? updateContactStatus(senderUserId, contactUserId, status)
                : updateContactRemark(senderUserId, contactUserId, payload.get(ContactProtocol.FIELD_REMARK));
        WsEnvelope updated = reply(envelope, ContactProtocol.CONTACT_UPDATED, ContactProtocol.contactPayload(contact));
        send(connection, updated);
        sendToUsers(List.of(senderUserId, contactUserId), updated, Set.of(connection));
    }

    private void handleGroupCreate(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = GroupProtocol.parse(envelope.payload());
        Group group = GroupProtocol.groupFromPayload(payload, payload.get(GroupProtocol.FIELD_GROUP_ID), session(connection).userId());
        if (group == null) {
            sendError(connection, envelope, "群组 payload 无效");
            return;
        }

        register(connection, group.ownerId(), session(connection).username());
        Set<Long> members = new LinkedHashSet<>(GroupProtocol.memberIdsFromPayload(envelope.payload()));
        if (group.ownerId() > 0) {
            members.add(group.ownerId());
        }
        List<GroupMember> groupMembers = members.stream()
                .map(memberId -> member(group.groupId(), memberId, memberId == group.ownerId() ? GroupRole.OWNER : GroupRole.MEMBER))
                .toList();
        Group savedGroup = groupRepository.save(group, groupMembers);

        WsEnvelope created = reply(envelope, GroupProtocol.GROUP_CREATED, GroupProtocol.groupPayload(savedGroup));
        sendToUsers(members, created, Set.of());
        for (GroupMember groupMember : groupMembers) {
            WsEnvelope memberJoined = reply(envelope, GroupProtocol.GROUP_MEMBER_JOINED, GroupProtocol.memberPayload(groupMember));
            sendToUsers(members, memberJoined, Set.of());
        }
    }

    private void handleGroupRename(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = GroupProtocol.parse(envelope.payload());
        String groupId = payload.get(GroupProtocol.FIELD_GROUP_ID);
        Optional<Group> renamed = groupRepository.rename(groupId, payload.get(GroupProtocol.FIELD_NAME));
        if (renamed.isEmpty()) {
            sendError(connection, envelope, "群组不存在: " + groupId);
            return;
        }
        sendToUsers(groupMembers(groupId), reply(envelope, GroupProtocol.GROUP_RENAMED, GroupProtocol.renamePayload(groupId, renamed.get().name())), Set.of());
    }

    private void handleGroupMemberInvite(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = GroupProtocol.parse(envelope.payload());
        String groupId = payload.get(GroupProtocol.FIELD_GROUP_ID);
        List<Long> newMemberIds = GroupProtocol.memberIdsFromPayload(envelope.payload());
        Set<Long> recipients = new LinkedHashSet<>(groupMembers(groupId));
        recipients.addAll(newMemberIds);
        if (groupRepository.findById(groupId).isEmpty()) {
            Group group = new Group(groupId, groupId, "", session(connection).userId(), 0, System.currentTimeMillis(), System.currentTimeMillis());
            groupRepository.save(group);
        }
        List<GroupMember> newMembers = newMemberIds.stream()
                .filter(memberId -> memberId > 0)
                .map(memberId -> member(groupId, memberId, GroupRole.MEMBER))
                .toList();
        groupRepository.saveMembers(groupId, newMembers);

        for (GroupMember newMember : newMembers) {
            WsEnvelope invited = reply(envelope, GroupProtocol.GROUP_MEMBER_INVITED, GroupProtocol.memberPayload(newMember));
            sendToUsers(recipients, invited, Set.of());
        }
    }

    private void handleGroupMemberRemove(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = GroupProtocol.parse(envelope.payload());
        String groupId = payload.get(GroupProtocol.FIELD_GROUP_ID);
        long memberId = parseLong(firstNonBlank(payload.get(GroupProtocol.FIELD_USER_ID), payload.get(GroupProtocol.FIELD_MEMBER_ID)), 0L);
        Set<Long> recipients = new LinkedHashSet<>(groupMembers(groupId));
        if (memberId > 0) {
            recipients.add(memberId);
            groupRepository.removeMember(groupId, memberId);
        }
        sendToUsers(recipients, reply(envelope, GroupProtocol.GROUP_MEMBER_REMOVED, GroupProtocol.userPayload(groupId, memberId)), Set.of());
    }

    private void handleGroupQuit(WebSocket connection, WsEnvelope envelope) {
        String groupId = GroupProtocol.parse(envelope.payload()).get(GroupProtocol.FIELD_GROUP_ID);
        long userId = session(connection).userId();
        Set<Long> recipients = new LinkedHashSet<>(groupMembers(groupId));
        if (userId > 0) {
            groupRepository.removeMember(groupId, userId);
        }
        sendToUsers(recipients, reply(envelope, GroupProtocol.GROUP_MEMBER_LEFT, GroupProtocol.userPayload(groupId, userId)), Set.of());
    }

    private void handleGroupDismiss(WebSocket connection, WsEnvelope envelope) {
        String groupId = GroupProtocol.parse(envelope.payload()).get(GroupProtocol.FIELD_GROUP_ID);
        Set<Long> recipients = new LinkedHashSet<>(groupMembers(groupId));
        groupRepository.delete(groupId);
        sendToUsers(recipients, reply(envelope, GroupProtocol.GROUP_DISMISSED, GroupProtocol.groupPayload(groupId)), Set.of());
    }

    private void handleCallInvite(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = parseObject(envelope.payload());
        String callId = payload.get("callId");
        long callerId = parseLong(payload.get("callerId"), session(connection).userId());
        long calleeId = parseLong(payload.get("calleeId"), 0L);
        register(connection, callerId, session(connection).username());
        if (!isBlank(callId)) {
            calls.put(callId, new CallRecord(callerId, calleeId));
        }
        sendToUsers(List.of(callerId, calleeId), envelope, Set.of(connection));
    }

    private void handleCallSignal(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = parseObject(envelope.payload());
        String callId = payload.get("callId");
        CallRecord record = calls.get(callId);
        Set<Long> recipients = new LinkedHashSet<>();
        if (record != null) {
            recipients.add(record.callerId());
            recipients.add(record.calleeId());
        }
        long userId = parseLong(payload.get("userId"), session(connection).userId());
        recipients.add(userId);
        sendToUsers(recipients, envelope, Set.of(connection));
        if (CallSignalProtocol.CALL_REJECT.equals(envelope.eventType()) || CallSignalProtocol.CALL_HANGUP.equals(envelope.eventType())) {
            calls.remove(callId);
        }
    }

    private void handleAttachmentUpload(WebSocket connection, WsEnvelope envelope) {
        Map<String, String> payload = parseObject(envelope.payload());
        String attachmentId = payload.get("attachmentId");
        String localPath = payload.get("localPath");
        String remoteUrl = isBlank(localPath) ? "" : "file://" + localPath;
        String responsePayload = "{"
                + jsonField("attachmentId", attachmentId) + ","
                + jsonField("remoteUrl", remoteUrl) + ","
                + numericField("uploadedAt", System.currentTimeMillis())
                + "}";
        send(connection, reply(envelope, EVENT_ATTACHMENT_UPLOADED, responsePayload));
    }

    private ChatMessage normalizeMessage(ChatMessage message, boolean groupMessage) {
        long now = System.currentTimeMillis();
        String conversationId = groupMessage ? ChatProtocol.groupConversationId(ChatProtocol.extractGroupId(message.conversationId())) : message.conversationId();
        return new ChatMessage(
                firstNonBlank(message.messageId(), UUID.randomUUID().toString()),
                message.clientMessageId(),
                conversationId,
                message.senderId(),
                message.senderName(),
                message.type(),
                message.content(),
                message.attachmentId(),
                message.localPath(),
                message.remoteUrl(),
                MessageStatus.SENT,
                nonZero(message.createdAt(), now),
                now
        );
    }

    private void saveChatMessage(ChatMessage message, Collection<Long> users) {
        try {
            chatRepository.saveMessage(message, withoutSender(users, message.senderId()));
        } catch (RuntimeException exception) {
            System.err.println("聊天消息落库失败: " + exception.getMessage());
        }
    }

    private void updateChatEventState(WebSocket connection, WsEnvelope envelope) {
        try {
            if (ChatProtocol.CHAT_CONVERSATION_READ.equals(envelope.eventType())) {
                chatRepository.markConversationRead(envelope.payload(), session(connection).userId());
            } else if (ChatProtocol.CHAT_MESSAGE_REVOKE.equals(envelope.eventType())) {
                chatRepository.revokeMessage(envelope.payload());
            }
        } catch (RuntimeException exception) {
            System.err.println("聊天事件状态更新失败: " + exception.getMessage());
        }
    }

    private void sendOfflineMessages(WebSocket connection, long userId) {
        if (userId <= 0) {
            return;
        }
        try {
            for (ChatMessage message : chatRepository.findUndeliveredMessages(userId, 100)) {
                String eventType = ChatProtocol.isGroupConversation(message.conversationId())
                        ? ChatProtocol.GROUP_MESSAGE
                        : ChatProtocol.CHAT_MESSAGE;
                send(connection, WsEnvelope.of(eventType, ChatProtocol.messagePayload(message)));
                chatRepository.markDelivered(message.messageId(), userId);
            }
        } catch (RuntimeException exception) {
            System.err.println("离线聊天消息补发失败: " + exception.getMessage());
        }
    }

    private void sendPendingContactRequests(WebSocket connection, long userId) {
        if (userId <= 0) {
            return;
        }
        try {
            for (ContactRepository.ContactRequestRecord record : contactRepository.findPendingRequests(userId)) {
                contactRequests.put(record.request().requestId(), record);
                send(connection, WsEnvelope.of(ContactProtocol.CONTACT_REQUEST_RECEIVED, ContactProtocol.requestPayload(record.request())));
            }
        } catch (RuntimeException exception) {
            System.err.println("离线联系人申请补发失败: " + exception.getMessage());
        }
    }

    private Collection<Long> withSender(Collection<Long> users, long senderId) {
        Set<Long> normalized = new LinkedHashSet<>();
        if (users != null) {
            for (Long userId : users) {
                if (userId != null && userId > 0) {
                    normalized.add(userId);
                }
            }
        }
        if (senderId > 0) {
            normalized.add(senderId);
        }
        return normalized;
    }

    private Collection<Long> withoutSender(Collection<Long> users, long senderId) {
        Set<Long> normalized = new LinkedHashSet<>();
        if (users == null) {
            return normalized;
        }
        for (Long userId : users) {
            if (userId != null && userId > 0 && userId != senderId) {
                normalized.add(userId);
            }
        }
        return normalized;
    }

    private void sendContactUpdated(long userId, Contact contact) {
        sendToUsers(List.of(userId), WsEnvelope.of(ContactProtocol.CONTACT_UPDATED, ContactProtocol.contactPayload(contact)), Set.of());
    }

    private long resolveUserId(String username, long fallbackUserId) {
        if (fallbackUserId > 0) {
            return fallbackUserId;
        }
        Long onlineUserId = userIdsByUsername.get(usernameKey(username));
        if (onlineUserId != null && onlineUserId > 0) {
            return onlineUserId;
        }
        try {
            return contactRepository.findUserByUsername(username)
                    .map(ContactRepository.UserRecord::userId)
                    .orElse(0L);
        } catch (RuntimeException exception) {
            System.err.println("联系人用户解析失败: " + exception.getMessage());
            return 0L;
        }
    }

    private ContactRepository.ContactRequestRecord saveContactRequest(ContactRequest request, String targetUsername) {
        try {
            ContactRepository.ContactRequestRecord record = contactRepository.saveRequest(request, targetUsername);
            contactRequests.put(record.request().requestId(), record);
            return record;
        } catch (RuntimeException exception) {
            System.err.println("联系人申请落库失败: " + exception.getMessage());
            ContactRepository.ContactRequestRecord record = new ContactRepository.ContactRequestRecord(request, targetUsername);
            contactRequests.put(request.requestId(), record);
            return record;
        }
    }

    private Optional<ContactRepository.ContactRequestRecord> findContactRequest(String requestId) {
        if (isBlank(requestId)) {
            return Optional.empty();
        }
        ContactRepository.ContactRequestRecord cached = contactRequests.get(requestId);
        if (cached != null) {
            return Optional.of(cached);
        }
        try {
            Optional<ContactRepository.ContactRequestRecord> record = contactRepository.findRequestById(requestId);
            record.ifPresent(value -> contactRequests.put(value.request().requestId(), value));
            return record;
        } catch (RuntimeException exception) {
            System.err.println("联系人申请查询失败: " + exception.getMessage());
            return Optional.empty();
        }
    }

    private ContactRepository.ContactRequestRecord fallbackContactRequestRecord(String payload) {
        ContactRequest request = ContactProtocol.requestFromPayload(payload);
        return request == null ? null : new ContactRepository.ContactRequestRecord(request, "");
    }

    private ContactRepository.AcceptedContacts acceptContactRequest(ContactRequest request, String targetUsername, long handledAt) {
        try {
            ContactRepository.AcceptedContacts accepted = contactRepository.acceptRequest(request, targetUsername, handledAt);
            contactRequests.put(accepted.request().requestId(), new ContactRepository.ContactRequestRecord(accepted.request(), targetUsername));
            return accepted;
        } catch (RuntimeException exception) {
            System.err.println("同意联系人申请落库失败: " + exception.getMessage());
            ContactRequest acceptedRequest = request.accepted(handledAt);
            long now = System.currentTimeMillis();
            Contact requesterSideContact = new Contact(acceptedRequest.toUserId(), usernameFor(acceptedRequest.toUserId(), targetUsername), usernameFor(acceptedRequest.toUserId(), targetUsername), acceptedRequest.remark(), "", ContactStatus.NORMAL, now, now);
            Contact receiverSideContact = new Contact(acceptedRequest.fromUserId(), acceptedRequest.fromUsername(), acceptedRequest.fromUsername(), acceptedRequest.remark(), "", ContactStatus.NORMAL, now, now);
            contactRequests.put(acceptedRequest.requestId(), new ContactRepository.ContactRequestRecord(acceptedRequest, targetUsername));
            return new ContactRepository.AcceptedContacts(acceptedRequest, requesterSideContact, receiverSideContact);
        }
    }

    private ContactRepository.ContactRequestRecord rejectContactRequest(ContactRequest request, String targetUsername, long handledAt) {
        try {
            ContactRepository.ContactRequestRecord rejected = contactRepository.rejectRequest(request, targetUsername, handledAt);
            contactRequests.put(rejected.request().requestId(), rejected);
            return rejected;
        } catch (RuntimeException exception) {
            System.err.println("拒绝联系人申请落库失败: " + exception.getMessage());
            ContactRequest rejectedRequest = request.rejected(handledAt);
            ContactRepository.ContactRequestRecord rejected = new ContactRepository.ContactRequestRecord(rejectedRequest, targetUsername);
            contactRequests.put(rejectedRequest.requestId(), rejected);
            return rejected;
        }
    }

    private List<Contact> searchUsers(String keyword, long excludedUserId) {
        try {
            return contactRepository.searchUsers(keyword, excludedUserId, 20);
        } catch (RuntimeException exception) {
            System.err.println("联系人用户搜索失败: " + exception.getMessage());
            String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
            List<Contact> contacts = new ArrayList<>();
            for (Map.Entry<String, Long> entry : userIdsByUsername.entrySet()) {
                String username = entry.getKey();
                if (entry.getValue() != excludedUserId && (normalizedKeyword.isBlank() || username.contains(normalizedKeyword))) {
                    long now = System.currentTimeMillis();
                    contacts.add(new Contact(entry.getValue(), username, username, "", "", ContactStatus.NORMAL, now, now));
                }
            }
            return contacts;
        }
    }

    private Contact updateContactRemark(long ownerUserId, long contactUserId, String remark) {
        try {
            return contactRepository.updateRemark(ownerUserId, contactUserId, remark);
        } catch (RuntimeException exception) {
            System.err.println("联系人备注落库失败: " + exception.getMessage());
            long now = System.currentTimeMillis();
            String username = usernameFor(contactUserId, "user" + contactUserId);
            return new Contact(contactUserId, username, username, remark, "", ContactStatus.NORMAL, now, now);
        }
    }

    private Contact updateContactStatus(long ownerUserId, long contactUserId, ContactStatus status) {
        try {
            return contactRepository.updateStatus(ownerUserId, contactUserId, status);
        } catch (RuntimeException exception) {
            System.err.println("联系人状态落库失败: " + exception.getMessage());
            long now = System.currentTimeMillis();
            String username = usernameFor(contactUserId, "user" + contactUserId);
            return new Contact(contactUserId, username, username, "", "", status, now, now);
        }
    }

    private GroupMember member(String groupId, long userId, GroupRole role) {
        String username = usernameFor(userId, "user" + userId);
        return new GroupMember(groupId, userId, username, username, "", role, System.currentTimeMillis());
    }

    private Collection<Long> groupMembers(String groupId) {
        if (isBlank(groupId)) {
            return List.of();
        }
        return groupRepository.findMemberIds(groupId);
    }

    private Set<Long> singleConversationUsers(String conversationId, long senderId) {
        Set<Long> userIds = new LinkedHashSet<>();
        if (senderId > 0) {
            userIds.add(senderId);
        }
        if (conversationId == null) {
            return userIds;
        }
        String normalized = conversationId.startsWith("single:") ? conversationId.substring("single:".length()) : conversationId;
        for (String part : normalized.split(":")) {
            long userId = parseLong(part, 0L);
            if (userId > 0) {
                userIds.add(userId);
            }
        }
        return userIds;
    }

    private void register(WebSocket connection, long userId, String username) {
        ClientSession session = session(connection);
        if (session.userId() == userId && Objects.equals(session.username(), normalize(username))) {
            return;
        }

        unregisterIndexes(connection, session);
        session.setUserId(userId);
        session.setUsername(normalize(username));
        if (userId > 0) {
            connectionsByUserId.computeIfAbsent(userId, ignored -> ConcurrentHashMap.newKeySet()).add(connection);
        }
        if (!isBlank(username)) {
            String key = usernameKey(username);
            connectionsByUsername.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet()).add(connection);
            if (userId > 0) {
                userIdsByUsername.put(key, userId);
            }
        }
    }

    private void unregister(WebSocket connection) {
        ClientSession session = sessions.remove(connection);
        if (session != null) {
            unregisterIndexes(connection, session);
        }
    }

    private void unregisterIndexes(WebSocket connection, ClientSession session) {
        if (session.userId() > 0) {
            removeConnection(connectionsByUserId, session.userId(), connection);
        }
        if (!isBlank(session.username())) {
            removeConnection(connectionsByUsername, usernameKey(session.username()), connection);
        }
    }

    private <K> void removeConnection(ConcurrentMap<K, Set<WebSocket>> index, K key, WebSocket connection) {
        Set<WebSocket> connections = index.get(key);
        if (connections == null) {
            return;
        }
        connections.remove(connection);
        if (connections.isEmpty()) {
            index.remove(key, connections);
        }
    }

    private void sendToUsers(Collection<Long> userIds, WsEnvelope envelope, Set<WebSocket> excluded) {
        if (userIds == null) {
            return;
        }
        Set<WebSocket> sent = new LinkedHashSet<>();
        for (Long userId : userIds) {
            if (userId == null || userId <= 0) {
                continue;
            }
            Set<WebSocket> connections = connectionsByUserId.get(userId);
            if (connections == null) {
                continue;
            }
            for (WebSocket connection : connections) {
                if ((excluded == null || !excluded.contains(connection)) && sent.add(connection)) {
                    send(connection, envelope);
                }
            }
        }
    }

    private void sendToUsername(String username, WsEnvelope envelope, Set<WebSocket> excluded) {
        Set<WebSocket> connections = connectionsByUsername.get(usernameKey(username));
        if (connections == null) {
            return;
        }
        for (WebSocket connection : connections) {
            if (excluded == null || !excluded.contains(connection)) {
                send(connection, envelope);
            }
        }
    }

    private void broadcastExcept(WebSocket excludedConnection, WsEnvelope envelope) {
        for (WebSocket connection : getConnections()) {
            if (connection != excludedConnection) {
                send(connection, envelope);
            }
        }
    }

    private void send(WebSocket connection, WsEnvelope envelope) {
        if (connection != null && connection.isOpen()) {
            String message = envelope.toJson();
            logSent(connection, message);
            connection.send(message);
        }
    }

    private void logReceived(WebSocket connection, String message) {
        System.out.println("实时消息接收 [" + remoteAddress(connection) + "]: " + message);
    }

    private void logSent(WebSocket connection, String message) {
        System.out.println("实时消息发送 [" + remoteAddress(connection) + "]: " + message);
    }

    private String remoteAddress(WebSocket connection) {
        return connection == null || connection.getRemoteSocketAddress() == null
                ? "unknown"
                : connection.getRemoteSocketAddress().toString();
    }

    private void sendError(WebSocket connection, WsEnvelope source, String message) {
        String payload = "{"
                + jsonField("message", isBlank(message) ? "服务器处理失败" : message) + ","
                + jsonField("eventType", source == null ? "" : source.eventType())
                + "}";
        send(connection, reply(source, EVENT_ERROR, payload));
    }

    private WsEnvelope reply(WsEnvelope source, String eventType, String payload) {
        return new WsEnvelope(eventType, payload, source == null ? null : source.traceId(), System.currentTimeMillis());
    }

    private ClientSession session(WebSocket connection) {
        return sessions.computeIfAbsent(connection, ignored -> new ClientSession());
    }

    private String usernameFor(long userId, String fallback) {
        for (Map.Entry<String, Long> entry : userIdsByUsername.entrySet()) {
            if (entry.getValue() == userId) {
                return entry.getKey();
            }
        }
        return isBlank(fallback) ? "user" + userId : fallback;
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static long nonZero(long first, long second) {
        return first > 0 ? first : second;
    }

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? normalize(second) : first;
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }

    private static String usernameKey(String username) {
        return normalize(username).trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static long parseLong(String value, long defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private static Map<String, String> parseObject(String json) {
        Map<String, String> values = new LinkedHashMap<>();
        if (json == null) {
            return values;
        }

        int index = skipWhitespace(json, 0);
        if (index >= json.length() || json.charAt(index) != '{') {
            return values;
        }
        index++;

        while (index < json.length()) {
            index = skipWhitespace(json, index);
            if (index < json.length() && json.charAt(index) == '}') {
                break;
            }

            ParsedString key = readString(json, index);
            if (key == null) {
                break;
            }
            index = skipWhitespace(json, key.nextIndex());
            if (index >= json.length() || json.charAt(index) != ':') {
                break;
            }
            index = skipWhitespace(json, index + 1);

            ParsedValue value = readValue(json, index);
            if (value == null) {
                break;
            }
            values.put(key.value(), value.value());
            index = skipWhitespace(json, value.nextIndex());
            if (index < json.length() && json.charAt(index) == ',') {
                index++;
            }
        }
        return values;
    }

    private static ParsedValue readValue(String json, int index) {
        if (index >= json.length()) {
            return null;
        }
        if (json.charAt(index) == '"') {
            ParsedString parsed = readString(json, index);
            return parsed == null ? null : new ParsedValue(parsed.value(), parsed.nextIndex());
        }
        if (json.charAt(index) == '{' || json.charAt(index) == '[') {
            return readStructuredValue(json, index);
        }
        int start = index;
        while (index < json.length() && json.charAt(index) != ',' && json.charAt(index) != '}') {
            index++;
        }
        return new ParsedValue(json.substring(start, index).trim(), index);
    }

    private static ParsedValue readStructuredValue(String json, int index) {
        int start = index;
        char open = json.charAt(index);
        char close = open == '{' ? '}' : ']';
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        while (index < json.length()) {
            char current = json.charAt(index++);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }
            if (current == '"') {
                inString = true;
            } else if (current == open) {
                depth++;
            } else if (current == close && --depth == 0) {
                return new ParsedValue(json.substring(start, index), index);
            }
        }
        return new ParsedValue(json.substring(start), json.length());
    }

    private static ParsedString readString(String json, int index) {
        if (index >= json.length() || json.charAt(index) != '"') {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        index++;
        while (index < json.length()) {
            char current = json.charAt(index++);
            if (current == '"') {
                return new ParsedString(builder.toString(), index);
            }
            if (current == '\\' && index < json.length()) {
                char escaped = json.charAt(index++);
                switch (escaped) {
                    case '"' -> builder.append('"');
                    case '\\' -> builder.append('\\');
                    case '/' -> builder.append('/');
                    case 'b' -> builder.append('\b');
                    case 'f' -> builder.append('\f');
                    case 'n' -> builder.append('\n');
                    case 'r' -> builder.append('\r');
                    case 't' -> builder.append('\t');
                    case 'u' -> {
                        if (index + 4 <= json.length()) {
                            builder.append((char) Integer.parseInt(json.substring(index, index + 4), 16));
                            index += 4;
                        }
                    }
                    default -> builder.append(escaped);
                }
            } else {
                builder.append(current);
            }
        }
        return null;
    }

    private static int skipWhitespace(String value, int index) {
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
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

    private static class ClientSession {
        private long userId;
        private String username = "";

        long userId() {
            return userId;
        }

        void setUserId(long userId) {
            this.userId = userId;
        }

        String username() {
            return username;
        }

        void setUsername(String username) {
            this.username = username == null ? "" : username;
        }
    }

    private record CallRecord(long callerId, long calleeId) {
    }

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
    }
}
