package com.hadoop.manager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hadoop.manager.entity.SysRole;
import com.hadoop.manager.entity.SysUser;
import com.hadoop.manager.mapper.SysRoleMapper;
import com.hadoop.manager.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;

    public SysUser getById(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user != null) {
            List<SysRole> roles = roleMapper.selectByUserId(id);
            user.setRoles(roles);
        }
        return user;
    }

    public SysUser getByUsername(String username) {
        return userMapper.selectByUsername(username);
    }

    public List<SysUser> listAll() {
        return userMapper.selectAllWithRoles();
    }

    @Transactional(rollbackFor = Exception.class)
    public void createUser(SysUser user) {
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        userMapper.insert(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateUser(SysUser user) {
        userMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        userMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(Long userId, String newPassword) {
        SysUser user = new SysUser();
        user.setId(userId);
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long userId, List<Long> roleIds) {
        roleMapper.deleteUserRoles(userId);
        if (roleIds != null && !roleIds.isEmpty()) {
            roleMapper.insertUserRoles(userId, roleIds);
        }
    }
}
