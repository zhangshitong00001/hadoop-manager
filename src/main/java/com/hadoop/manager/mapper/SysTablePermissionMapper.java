package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.SysTablePermission;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysTablePermissionMapper extends BaseMapper<SysTablePermission> {
    List<SysTablePermission> selectPermissionsByUser(@Param("userId") Long userId);
}
