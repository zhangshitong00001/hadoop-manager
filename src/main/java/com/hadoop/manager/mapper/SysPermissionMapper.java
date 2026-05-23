package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.SysPermission;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysPermissionMapper extends BaseMapper<SysPermission> {
    List<SysPermission> selectByRoleId(@Param("roleId") Long roleId);
}
