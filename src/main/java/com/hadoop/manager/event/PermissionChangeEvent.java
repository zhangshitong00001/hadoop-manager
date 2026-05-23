package com.hadoop.manager.event;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PermissionChangeEvent {

    private Long userId;
    private Long roleId;
    private String changeType;

    public PermissionChangeEvent(Long userId, Long roleId) {
        this.userId = userId;
        this.roleId = roleId;
        this.changeType = "GRANT";
    }
}
