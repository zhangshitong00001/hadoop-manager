package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.SysColumnPermission;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysColumnPermissionMapper extends BaseMapper<SysColumnPermission> {
    List<String> selectAllowedColumnNames(@Param("userId") Long userId,
                                          @Param("dbName") String dbName,
                                          @Param("tableName") String tableName);
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);
}
