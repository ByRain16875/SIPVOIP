package org.pc.group;

import java.util.List;

public class CreateGroupRequest {
    private final String groupName;
    private final List<Long> memberIds;
    private final String avatarPath;

    public CreateGroupRequest() {
        this("", List.of(), "");
    }

    public CreateGroupRequest(String groupName, List<Long> memberIds) {
        this(groupName, memberIds, "");
    }

    public CreateGroupRequest(String groupName, List<Long> memberIds, String avatarPath) {
        this.groupName = groupName == null ? "" : groupName.trim();
        this.memberIds = memberIds == null ? List.of() : memberIds.stream()
                .filter(userId -> userId != null && userId > 0)
                .distinct()
                .toList();
        this.avatarPath = avatarPath == null ? "" : avatarPath;
    }

    public String groupName() {
        return groupName;
    }

    public String getGroupName() {
        return groupName;
    }

    public List<Long> memberIds() {
        return memberIds;
    }

    public List<Long> getMemberIds() {
        return memberIds;
    }

    public String avatarPath() {
        return avatarPath;
    }

    public String getAvatarPath() {
        return avatarPath;
    }

    public boolean isValid() {
        return !groupName.isBlank() && !memberIds.isEmpty();
    }
}
