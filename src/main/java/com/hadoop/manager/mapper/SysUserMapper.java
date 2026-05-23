package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.SysUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysUserMapper extends BaseMapper<SysUser> {
    List<SysUser> selectAllWithRoles();
    SysUser selectByUsername(@Param("username") String username);
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);
}
