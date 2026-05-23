package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.ClusterHost;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ClusterHostMapper extends BaseMapper<ClusterHost> {
    List<ClusterHost> selectByStatus(@Param("status") String status);
    List<ClusterHost> selectAllOnline();
    void updateStatus(@Param("id") Long id, @Param("status") String status);
    List<ClusterHost> selectAllWithComponents();
}
