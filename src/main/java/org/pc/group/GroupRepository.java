package org.pc.group;

import org.pc.storage.GroupDao;
import org.pc.storage.GroupMemberDao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class GroupRepository {
    private final GroupDao groupDao;
    private final GroupMemberDao groupMemberDao;
    private final Map<String, Group> groups;
    private final Map<String, Map<Long, GroupMember>> members;

    public GroupRepository() {
        this(null, null);
    }

    public GroupRepository(GroupDao groupDao, GroupMemberDao groupMemberDao) {
        this.groupDao = groupDao;
        this.groupMemberDao = groupMemberDao;
        this.groups = new LinkedHashMap<>();
        this.members = new LinkedHashMap<>();
    }

    public void save(Group group) {
        Objects.requireNonNull(group, "group");
        requireText(group.groupId(), "groupId");
        if (groupDao != null) {
            groupDao.upsert(group);
            return;
        }
        groups.put(group.groupId(), group);
    }

    public Optional<Group> findById(String groupId) {
        requireText(groupId, "groupId");
        if (groupDao != null) {
            return groupDao.findById(groupId);
        }
        return Optional.ofNullable(groups.get(groupId));
    }

    public List<Group> findAll() {
        if (groupDao != null) {
            return groupDao.findAll();
        }
        return groups.values().stream()
                .sorted(Comparator.comparingLong(Group::updatedAt).reversed()
                        .thenComparing(Group::name))
                .toList();
    }

    public void delete(String groupId) {
        requireText(groupId, "groupId");
        if (groupDao != null) {
            groupDao.delete(groupId);
        } else {
            groups.remove(groupId);
        }
        if (groupMemberDao != null) {
            groupMemberDao.deleteByGroupId(groupId);
        } else {
            members.remove(groupId);
        }
    }

    public void saveMembers(String groupId, List<GroupMember> members) {
        requireText(groupId, "groupId");
        Objects.requireNonNull(members, "members");
        if (groupMemberDao != null) {
            groupMemberDao.replaceMembers(groupId, members);
            return;
        }
        Map<Long, GroupMember> groupMembers = this.members.computeIfAbsent(groupId, ignored -> new LinkedHashMap<>());
        groupMembers.clear();
        for (GroupMember member : members) {
            if (member != null && member.userId() > 0) {
                groupMembers.put(member.userId(), member);
            }
        }
    }

    public void saveMember(GroupMember member) {
        Objects.requireNonNull(member, "member");
        requireText(member.groupId(), "groupId");
        if (groupMemberDao != null) {
            groupMemberDao.upsert(member);
            return;
        }
        members.computeIfAbsent(member.groupId(), ignored -> new LinkedHashMap<>()).put(member.userId(), member);
    }

    public List<GroupMember> findMembers(String groupId) {
        requireText(groupId, "groupId");
        if (groupMemberDao != null) {
            return groupMemberDao.findByGroupId(groupId);
        }
        return new ArrayList<>(members.getOrDefault(groupId, Map.of()).values());
    }

    public void removeMember(String groupId, long userId) {
        requireText(groupId, "groupId");
        if (groupMemberDao != null) {
            groupMemberDao.delete(groupId, userId);
            return;
        }
        Map<Long, GroupMember> groupMembers = members.get(groupId);
        if (groupMembers != null) {
            groupMembers.remove(userId);
        }
    }

    public GroupDao groupDao() {
        return groupDao;
    }

    public GroupMemberDao groupMemberDao() {
        return groupMemberDao;
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }
}
