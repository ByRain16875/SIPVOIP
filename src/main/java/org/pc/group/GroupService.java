package org.pc.group;

import org.common.group.GroupProtocol;
import org.common.websocket.WsEnvelope;
import org.pc.chat.Conversation;
import org.pc.chat.ConversationRepository;
import org.pc.chat.ConversationService;
import org.pc.chat.MessageRepository;
import org.pc.session.UserSession;
import org.pc.websocket.RealtimeEventListener;
import org.pc.websocket.RealtimeWebSocketClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class GroupService {
    private final RealtimeWebSocketClient realtimeClient;
    private final GroupRepository groupRepository;
    private final ConversationService conversationService;
    private final UserSession session;

    public GroupService() {
        this(new RealtimeWebSocketClient(), new GroupRepository(), null, null);
    }

    public GroupService(
            RealtimeWebSocketClient realtimeClient,
            GroupRepository groupRepository,
            ConversationService conversationService,
            UserSession session
    ) {
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
        this.groupRepository = Objects.requireNonNull(groupRepository, "groupRepository");
        this.conversationService = conversationService == null
                ? new ConversationService(new ConversationRepository(), new MessageRepository(), realtimeClient)
                : conversationService;
        this.session = session == null ? realtimeClient.session() : session;
        registerGroupEventHandlers();
    }

    public CompletableFuture<Group> createGroup(String groupName, List<Long> memberIds) {
        CreateGroupRequest request = new CreateGroupRequest(groupName, memberIds);
        if (!request.isValid()) {
            throw new IllegalArgumentException("groupName cannot be blank and memberIds cannot be empty");
        }

        long now = System.currentTimeMillis();
        String groupId = UUID.randomUUID().toString();
        List<Long> normalizedMemberIds = normalizeMemberIds(request.memberIds(), true);
        Group group = new Group(groupId, request.groupName(), "", session.userId(), normalizedMemberIds.size(), now, now);
        List<GroupMember> members = buildInitialMembers(groupId, normalizedMemberIds, now);
        groupRepository.save(group);
        groupRepository.saveMembers(groupId, members);
        Conversation conversation = conversationService.getOrCreateGroupConversation(groupId);
        conversationService.updateConversationTitle(conversation.conversationId(), group.name());
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_CREATE, GroupProtocol.createGroupPayload(group, members, request.avatarPath())));
        return CompletableFuture.completedFuture(group);
    }

    public CompletableFuture<Void> inviteMembers(String groupId, List<Long> memberIds) {
        requireText(groupId, "groupId");
        List<Long> normalizedMemberIds = normalizeMemberIds(memberIds, false);
        if (normalizedMemberIds.isEmpty()) {
            throw new IllegalArgumentException("memberIds cannot be empty");
        }

        long now = System.currentTimeMillis();
        Group group = requireGroup(groupId);
        for (Long memberId : normalizedMemberIds) {
            groupRepository.saveMember(new GroupMember(groupId, memberId, "user" + memberId, "User " + memberId, "", GroupRole.MEMBER, now));
        }
        groupRepository.save(group.withMemberCount(groupRepository.findMembers(groupId).size()));
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_MEMBER_INVITE, GroupProtocol.memberIdsPayload(groupId, normalizedMemberIds)));
        return CompletableFuture.completedFuture(null);
    }

    public CompletableFuture<Void> removeMember(String groupId, long memberId) {
        requireText(groupId, "groupId");
        if (memberId <= 0) {
            throw new IllegalArgumentException("memberId must be positive");
        }
        Group group = requireGroup(groupId);
        groupRepository.removeMember(groupId, memberId);
        groupRepository.save(group.withMemberCount(groupRepository.findMembers(groupId).size()));
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_MEMBER_REMOVE, GroupProtocol.userPayload(groupId, memberId)));
        return CompletableFuture.completedFuture(null);
    }

    public CompletableFuture<Void> quitGroup(String groupId) {
        requireText(groupId, "groupId");
        groupRepository.removeMember(groupId, session.userId());
        groupRepository.findById(groupId)
                .ifPresent(group -> groupRepository.save(group.withMemberCount(groupRepository.findMembers(groupId).size())));
        conversationService.removeConversation(GroupProtocol.groupConversationId(groupId));
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_QUIT, GroupProtocol.groupPayload(groupId)));
        return CompletableFuture.completedFuture(null);
    }

    public CompletableFuture<Void> dismissGroup(String groupId) {
        requireText(groupId, "groupId");
        groupRepository.delete(groupId);
        conversationService.removeConversation(GroupProtocol.groupConversationId(groupId));
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_DISMISS, GroupProtocol.groupPayload(groupId)));
        return CompletableFuture.completedFuture(null);
    }

    public CompletableFuture<Void> renameGroup(String groupId, String newName) {
        requireText(groupId, "groupId");
        requireText(newName, "newName");
        Group group = requireGroup(groupId).withName(newName.trim());
        groupRepository.save(group);
        conversationService.getOrCreateGroupConversation(groupId);
        conversationService.updateConversationTitle(GroupProtocol.groupConversationId(groupId), group.name());
        realtimeClient.sendEnvelope(WsEnvelope.of(GroupProtocol.GROUP_RENAME, GroupProtocol.renamePayload(groupId, group.name())));
        return CompletableFuture.completedFuture(null);
    }

    public Group getGroup(String groupId) {
        return requireGroup(groupId);
    }

    public List<GroupMember> listMembers(String groupId) {
        requireText(groupId, "groupId");
        return groupRepository.findMembers(groupId);
    }

    public List<Group> listGroups() {
        return groupRepository.findAll();
    }

    public void handleGroupEvent(WsEnvelope envelope) {
        Objects.requireNonNull(envelope, "envelope");
        Map<String, String> payload = GroupProtocol.parse(envelope.payload());
        String groupId = firstNonBlank(payload.get(GroupProtocol.FIELD_GROUP_ID), GroupProtocol.extractGroupId(payload.get(GroupProtocol.FIELD_CONVERSATION_ID)));
        if (isBlank(groupId)) {
            return;
        }

        switch (envelope.eventType()) {
            case GroupProtocol.GROUP_CREATED, GroupProtocol.GROUP_UPDATED -> saveGroupFromPayload(payload, groupId);
            case GroupProtocol.GROUP_RENAMED, GroupProtocol.GROUP_RENAME -> renameLocalGroup(groupId, payload.get(GroupProtocol.FIELD_NAME));
            case GroupProtocol.GROUP_DISMISSED, GroupProtocol.GROUP_DISMISS -> {
                groupRepository.delete(groupId);
                conversationService.removeConversation(GroupProtocol.groupConversationId(groupId));
            }
            case GroupProtocol.GROUP_MEMBER_INVITED, GroupProtocol.GROUP_MEMBER_JOINED -> addMemberFromPayload(groupId, payload);
            case GroupProtocol.GROUP_MEMBER_REMOVED, GroupProtocol.GROUP_MEMBER_LEFT, GroupProtocol.GROUP_QUIT -> removeMemberFromPayload(groupId, payload);
            default -> {
            }
        }
    }

    public GroupRepository groupRepository() {
        return groupRepository;
    }

    public ConversationService conversationService() {
        return conversationService;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    public UserSession session() {
        return session;
    }

    private void registerGroupEventHandlers() {
        registerGroupEventHandler(GroupProtocol.GROUP_CREATED);
        registerGroupEventHandler(GroupProtocol.GROUP_UPDATED);
        registerGroupEventHandler(GroupProtocol.GROUP_RENAMED);
        registerGroupEventHandler(GroupProtocol.GROUP_DISMISSED);
        registerGroupEventHandler(GroupProtocol.GROUP_MEMBER_INVITED);
        registerGroupEventHandler(GroupProtocol.GROUP_MEMBER_JOINED);
        registerGroupEventHandler(GroupProtocol.GROUP_MEMBER_REMOVED);
        registerGroupEventHandler(GroupProtocol.GROUP_MEMBER_LEFT);
    }

    private void registerGroupEventHandler(String eventType) {
        realtimeClient.eventRouter().register(eventType, new RealtimeEventListener() {
            @Override
            public String eventType() {
                return eventType;
            }

            @Override
            public void onEvent(WsEnvelope envelope) {
                handleGroupEvent(envelope);
            }
        });
    }

    private Group requireGroup(String groupId) {
        requireText(groupId, "groupId");
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("group not found: " + groupId));
    }

    private void saveGroupFromPayload(Map<String, String> payload, String groupId) {
        Group group = GroupProtocol.groupFromPayload(payload, groupId, session.userId());
        if (group == null) {
            return;
        }
        groupRepository.save(group);
        conversationService.getOrCreateGroupConversation(groupId);
        conversationService.updateConversationTitle(GroupProtocol.groupConversationId(groupId), group.name());
    }

    private void renameLocalGroup(String groupId, String name) {
        if (isBlank(name)) {
            return;
        }
        groupRepository.findById(groupId).ifPresent(group -> groupRepository.save(group.withName(name.trim())));
        conversationService.getOrCreateGroupConversation(groupId);
        conversationService.updateConversationTitle(GroupProtocol.groupConversationId(groupId), name.trim());
    }

    private void addMemberFromPayload(String groupId, Map<String, String> payload) {
        GroupMember member = GroupProtocol.memberFromPayload(payload, groupId);
        if (member == null) {
            return;
        }
        groupRepository.saveMember(member);
        groupRepository.findById(groupId)
                .ifPresent(group -> groupRepository.save(group.withMemberCount(groupRepository.findMembers(groupId).size())));
    }

    private void removeMemberFromPayload(String groupId, Map<String, String> payload) {
        long userId = parseLong(firstNonBlank(payload.get(GroupProtocol.FIELD_USER_ID), payload.get(GroupProtocol.FIELD_MEMBER_ID)), session.userId());
        if (userId <= 0) {
            return;
        }
        groupRepository.removeMember(groupId, userId);
        groupRepository.findById(groupId)
                .ifPresent(group -> groupRepository.save(group.withMemberCount(groupRepository.findMembers(groupId).size())));
    }

    private List<GroupMember> buildInitialMembers(String groupId, List<Long> memberIds, long joinedAt) {
        List<GroupMember> members = new ArrayList<>();
        for (Long memberId : memberIds) {
            GroupRole role = memberId == session.userId() ? GroupRole.OWNER : GroupRole.MEMBER;
            String username = memberId == session.userId() ? session.username() : "user" + memberId;
            String displayName = memberId == session.userId() ? session.displayName() : "User " + memberId;
            members.add(new GroupMember(groupId, memberId, username, displayName, "", role, joinedAt));
        }
        return members;
    }

    private List<Long> normalizeMemberIds(List<Long> memberIds, boolean includeCurrentUser) {
        Map<Long, Long> normalized = new LinkedHashMap<>();
        if (includeCurrentUser && session.userId() > 0) {
            normalized.put(session.userId(), session.userId());
        }
        if (memberIds != null) {
            for (Long memberId : memberIds) {
                if (memberId != null && memberId > 0) {
                    normalized.put(memberId, memberId);
                }
            }
        }
        return new ArrayList<>(normalized.values());
    }

    private static void requireText(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? (second == null ? "" : second) : first;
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
}
