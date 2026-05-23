package com.hadoop.manager.controller;

import com.hadoop.manager.entity.SysUser;
import com.hadoop.manager.entity.SysRole;
import com.hadoop.manager.entity.SysTablePermission;
import com.hadoop.manager.entity.SysColumnPermission;
import com.hadoop.manager.event.PermissionChangeEvent;
import com.hadoop.manager.mapper.*;
import com.hadoop.manager.service.UserService;
import com.hadoop.manager.util.ApiResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysTablePermissionMapper tablePermMapper;
    private final SysColumnPermissionMapper columnPermMapper;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    @GetMapping
    public ApiResponse<List<SysUser>> list() {
        return ApiResponse.success(userMapper.selectAllWithRoles());
    }

    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public ApiResponse<SysUser> create(@RequestBody CreateUserRequest req) {
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setRealName(req.getRealName());
        user.setEmail(req.getEmail());
        user.setPhone(req.getPhone());
        user.setStatus(1);
        userMapper.insert(user);
        return ApiResponse.success(user);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        userMapper.deleteById(id);
        return ApiResponse.success(null);
    }

    @PostMapping("/{userId}/roles")
    @Transactional(rollbackFor = Exception.class)
    public ApiResponse<Void> assignRoles(@PathVariable Long userId, @RequestBody AssignRoleRequest req) {
        roleMapper.deleteUserRoles(userId);
        if (req.getRoleIds() != null && !req.getRoleIds().isEmpty()) {
            roleMapper.insertUserRoles(userId, req.getRoleIds());
        }
        eventPublisher.publishEvent(new PermissionChangeEvent(userId, null));
        return ApiResponse.success(null);
    }

    @PostMapping("/{userId}/table-permissions")
    @Transactional(rollbackFor = Exception.class)
    public ApiResponse<Void> grantTablePermission(@PathVariable Long userId, @RequestBody GrantTablePermRequest req) {
        SysTablePermission tp = new SysTablePermission();
        tp.setGrantType("USER");
        tp.setGrantId(userId);
        tp.setDbName(req.getDbName());
        tp.setTableName(req.getTableName());
        tp.setPermission(req.getPermission());
        tablePermMapper.insert(tp);

        if (req.getColumns() != null) {
            List<SysColumnPermission> cols = req.getColumns().stream()
                    .filter(c -> c.getPermType() != null)
                    .map(c -> {
                        SysColumnPermission cp = new SysColumnPermission();
                        cp.setTablePermId(tp.getId());
                        cp.setColumnName(c.getColumnName());
                        cp.setPermType(c.getPermType());
                        cp.setMaskType(c.getMaskType());
                        cp.setIsActive(1);
                        return cp;
                    }).collect(Collectors.toList());
            if (!cols.isEmpty()) {
                cols.forEach(columnPermMapper::insert);
            }
        }
        eventPublisher.publishEvent(new PermissionChangeEvent(userId, null));
        return ApiResponse.success(null);
    }

    @GetMapping("/{userId}/table-permissions")
    public ApiResponse<List<SysTablePermission>> listTablePerms(@PathVariable Long userId) {
        return ApiResponse.success(tablePermMapper.selectPermissionsByUser(userId));
    }

    @Data public static class CreateUserRequest { private String username; private String password; private String realName; private String email; private String phone; }
    @Data public static class AssignRoleRequest { private List<Long> roleIds; }
    @Data public static class GrantTablePermRequest { private String dbName; private String tableName; private String permission; private List<ColumnConfig> columns; }
    @Data public static class ColumnConfig { private String columnName; private String permType; private String maskType; }
}
