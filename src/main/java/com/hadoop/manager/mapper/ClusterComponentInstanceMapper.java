package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.ClusterComponentInstance;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ClusterComponentInstanceMapper extends BaseMapper<ClusterComponentInstance> {
    List<ClusterComponentInstance> selectListWithHost();
    List<ClusterComponentInstance> selectByHostId(@Param("hostId") Long hostId);
    List<ClusterComponentInstance> selectByComponentType(@Param("componentType") String componentType);
    void updateStatus(@Param("id") Long id, @Param("status") String status);
}
