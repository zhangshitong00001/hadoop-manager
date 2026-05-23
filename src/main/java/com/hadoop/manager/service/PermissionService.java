package com.hadoop.manager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.*;
import com.hadoop.manager.event.PermissionChangeEvent;
import com.hadoop.manager.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionService {

    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysTablePermissionMapper tablePermMapper;
    private final SysColumnPermissionMapper columnPermMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final ApplicationEventPublisher eventPublisher;

    // ============================================================
    // 角色管理
    // ============================================================

    @Transactional(rollbackFor = Exception.class)
    public void createRole(SysRole role) {
        roleMapper.insert(role);
    }

    public List<SysRole> listAllRoles() {
        return roleMapper.selectList(null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRolePermissions(Long roleId, List<Long> permissionIds) {
        roleMapper.deleteRolePermissions(roleId);
        if (permissionIds != null && !permissionIds.isEmpty()) {
            roleMapper.insertRolePermissions(roleId, permissionIds);
        }
        eventPublisher.publishEvent(new PermissionChangeEvent(null, roleId));
    }

    // ============================================================
    // 功能权限管理
    // ============================================================

    public List<SysPermission> listAllPermissions() {
        return permissionMapper.selectList(null);
    }

    // ============================================================
    // 表级权限管理
    // ============================================================

    @Transactional(rollbackFor = Exception.class)
    public void grantTablePermissionToRole(Long roleId, String dbName, String tableName, String permission) {
        SysTablePermission tp = new SysTablePermission();
        tp.setGrantType("ROLE");
        tp.setGrantId(roleId);
        tp.setDbName(dbName);
        tp.setTableName(tableName);
        tp.setPermission(permission);
        tablePermMapper.insert(tp);

        eventPublisher.publishEvent(new PermissionChangeEvent(null, roleId));
    }

    public List<SysTablePermission> getTablePermissions(String grantType, Long grantId) {
        return tablePermMapper.selectList(
                new LambdaQueryWrapper<SysTablePermission>()
                        .eq(SysTablePermission::getGrantType, grantType)
                        .eq(SysTablePermission::getGrantId, grantId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void configureColumnPermissions(Long tablePermId, List<ColumnPermConfig> columns) {
        columnPermMapper.delete(
                new LambdaQueryWrapper<SysColumnPermission>()
                        .eq(SysColumnPermission::getTablePermId, tablePermId));

        List<SysColumnPermission> perms = columns.stream()
                .filter(c -> c.getPermType() != null)
                .map(c -> {
                    SysColumnPermission cp = new SysColumnPermission();
                    cp.setTablePermId(tablePermId);
                    cp.setColumnName(c.getColumnName());
                    cp.setPermType(c.getPermType());
                    cp.setMaskType(c.getMaskType());
                    cp.setIsActive(1);
                    return cp;
                }).collect(Collectors.toList());

        if (!perms.isEmpty()) {
            for (SysColumnPermission cp : perms) {
                columnPermMapper.insert(cp);
            }
        }

        SysTablePermission tp = tablePermMapper.selectById(tablePermId);
        if (tp != null) {
            Long userId = "USER".equals(tp.getGrantType()) ? tp.getGrantId() : null;
            Long roleId = "ROLE".equals(tp.getGrantType()) ? tp.getGrantId() : null;
            eventPublisher.publishEvent(new PermissionChangeEvent(userId, roleId));
        }
    }

    public List<SysColumnPermission> getColumnPermissionsByTablePermId(Long tablePermId) {
        return columnPermMapper.selectList(
                new LambdaQueryWrapper<SysColumnPermission>()
                        .eq(SysColumnPermission::getTablePermId, tablePermId)
                        .eq(SysColumnPermission::getIsActive, 1));
    }

    // ============================================================
    // 权限校验
    // ============================================================

    public boolean checkTablePermission(Long userId, String dbName, String tableName, String permType) {
        List<SysTablePermission> perms = tablePermMapper.selectPermissionsByUser(userId);
        return perms.stream()
                .filter(p -> p.getDbName().equals(dbName) && p.getTableName().equals(tableName))
                .anyMatch(p -> {
                    if ("READ_WRITE".equals(p.getPermission())) return true;
                    if ("READ".equals(permType) && "READ".equals(p.getPermission())) return true;
                    if ("WRITE".equals(permType) && ("WRITE".equals(p.getPermission()) || "READ_WRITE".equals(p.getPermission()))) return true;
                    return false;
                });
    }

    public List<String> getAllowedColumns(Long userId, String dbName, String tableName) {
        return columnPermMapper.selectAllowedColumnNames(userId, dbName, tableName);
    }

    public List<String> getMaskedColumns(Long userId, String dbName, String tableName) {
        return columnPermMapper.selectList(
                new LambdaQueryWrapper<SysColumnPermission>()
                        .eq(SysColumnPermission::getIsActive, 1)
                        .isNotNull(SysColumnPermission::getMaskType))
                .stream()
                .map(SysColumnPermission::getColumnName)
                .collect(Collectors.toList());
    }

    // ============================================================
    // DTOs
    // ============================================================

    @lombok.Data
    public static class ColumnPermConfig {
        private String columnName;
        private String permType;
        private String maskType;
    }

    @lombok.Data
    public static class ColumnPermView {
        private Long id;
        private String columnName;
        private String permType;
        private String maskType;
        private Boolean isActive;
    }
}
